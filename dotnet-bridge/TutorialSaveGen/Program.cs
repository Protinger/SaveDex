using System.IO.Compression;
using System.Reflection;
using System.Text.Json;
using PKHeX.Core;
using SaveDex.PkhexBridge.Native;

// Builds the tutorial's example saves from empty buffers: one Platinum and one HeartGold, both Gen 4 so that any
// creature can travel in either direction. Every creature goes through the app's own "legalize" so it shows as legal.
string outDir = args[0];
Directory.CreateDirectory(outDir);

var platinum = Magic(new SAV4Pt(new byte[0x80000]) { Language = (int)LanguageID.Spanish });
Fill(platinum, "Dex", 7, 24, 3, 65,
    party: [(392, 42), (398, 38), (405, 39), (448, 40)],
    box: [(393, 12), (25, 18), (133, 20), (403, 14), (417, 16), (427, 17), (443, 22), (447, 25)],
    shiny: 25);
platinum.Badges = 0b00011111;
Save(platinum, "platino.sav", 0xCF2C);

var heartGold = Magic(new SAV4HGSS(new byte[0x80000]) { Language = (int)LanguageID.Spanish });
heartGold.Version = GameVersion.HG;
Fill(heartGold, "Dex", 12, 5, 47, 76,
    party: [(157, 40), (181, 37), (130, 38)],
    box: [(161, 10), (194, 12), (179, 13), (163, 9), (175, 15)],
    shiny: 0);
heartGold.Badges = 0b00000111;
Save(heartGold, "heartgold.sav", 0xF700);

static T Magic<T>(T sav) where T : SAV4
{
    var flags = BindingFlags.NonPublic | BindingFlags.Public | BindingFlags.Instance;
    typeof(SAV4).GetMethod("SetMagics", flags)!.Invoke(sav, [0x20060623u]);
    return sav;
}

static void Fill(SAV4 sav, string trainer, int hours, int minutes, int seconds, int map, (int Species, int Level)[] party,
    (int Species, int Level)[] box, int shiny)
{
    sav.OT = trainer;
    // A pair the game's own generator can produce.
    var id = SecondMersenneTwister(0x0C0A0400u + (uint)map);
    sav.TID16 = (ushort)id;
    sav.SID16 = (ushort)(id >> 16);
    sav.Money = 24500;
    sav.PlayedHours = hours;
    sav.PlayedMinutes = minutes;
    sav.PlayedSeconds = seconds;
    sav.M = map;
    for (int i = 0; i < sav.BoxCount; i++)
        if (sav is IBoxDetailName names) names.SetBoxName(i, $"Caja {i + 1}");
    // The logic reads the save from bytes, so it needs a recognisable one first.
    var bytes = Bytes(sav, sav is SAV4Pt ? 0xCF2C : 0xF700);
    for (int i = 0; i < party.Length; i++)
        sav.SetPartySlotAtIndex(Make(sav, bytes, party[i].Species, party[i].Level, false), i);
    for (int i = 0; i < box.Length; i++)
        sav.SetBoxSlotAtIndex(Make(sav, bytes, box[i].Species, box[i].Level, box[i].Species == shiny), 0, i);
    foreach (var (species, _) in party.Concat(box))
    {
        sav.SetSeen((ushort)species, true);
        sav.SetCaught((ushort)species, true);
    }
}

/// The second output of MT19937, which is what Gen 4 draws a new trainer's ids from.
static uint SecondMersenneTwister(uint seed)
{
    var mt = new uint[624];
    mt[0] = seed;
    for (uint i = 1; i < 624; i++) mt[i] = 1812433253u * (mt[i - 1] ^ (mt[i - 1] >> 30)) + i;
    var mixed = (mt[1] & 0x80000000u) | (mt[2] & 0x7FFFFFFFu);
    var y = mt[398] ^ (mixed >> 1) ^ ((mixed & 1) != 0 ? 0x9908B0DFu : 0u);
    y ^= y >> 11;
    y ^= (y << 7) & 0x9D2C5680u;
    y ^= (y << 15) & 0xEFC60000u;
    return y ^ (y >> 18);
}

static PKM Make(SAV4 sav, byte[] bytes, int species, int level, bool shiny)
{
    var request = JsonSerializer.Serialize(new
    {
        op = "legalize",
        draft = new
        {
            species, level, shiny, nature = 3, ivs = new[] { 20, 14, 25, 9, 17, 28 }, evs = new int[6], moves = Array.Empty<int>(),
        },
    });
    var result = PkhexLogic.Advanced(bytes, request) ?? throw new Exception($"No legal #{species}");
    var pkm = JsonDocument.Parse(result).RootElement.GetProperty("pkm").GetString()!;
    var pk = EntityFormat.GetFromBytes(Convert.FromBase64String(pkm), sav.Context) ?? throw new Exception($"Bad #{species}");
    // As if it had been in a few battles.
    pk.EXP += 11;
    pk.EV_HP = 2;
    pk.EV_ATK = 6;
    pk.EV_SPE = 5;
    pk.ResetPartyStats();
    pk.RefreshChecksum();
    return pk;
}

static byte[] Bytes(SAV4 sav, int storageStart)
{
    var data = sav.Write().ToArray();
    // Empty buffers have no block footers; the detector needs the revision and size in them.
    foreach (var half in new[] { 0, 0x40000 })
    {
        int general = Find(data, half, half) + 8;
        int storage = Find(data, half, general) + 8;
        Put(data, general - 0x10, 1);
        Put(data, general - 0xC, (uint)(general - half));
        Put(data, storage - 0x10, 1);
        Put(data, storage - 0xC, (uint)(storage - half - storageStart));
    }
    return data;

    static void Put(byte[] d, int at, uint value) => BitConverter.GetBytes(value).CopyTo(d, at);
    static int Find(byte[] d, int half, int from)
    {
        for (int i = from; i < half + 0x40000 - 4; i++)
            if (d[i] == 0x23 && d[i + 1] == 6 && d[i + 2] == 6 && d[i + 3] == 0x20) return i;
        throw new Exception("No footer");
    }
}

void Save(SAV4 sav, string name, int storageStart)
{
    var data = Bytes(sav, storageStart);
    // Opened and written once more by PKHeX so that every checksum is the final one.
    if (!SaveUtil.TryGetSaveFile(data, out var opened)) throw new Exception($"{name} not recognised");
    data = opened.Write().ToArray();
    using var file = File.Create(Path.Combine(outDir, name + ".gzip"));
    using (var gz = new GZipStream(file, CompressionLevel.SmallestSize)) gz.Write(data);
    var json = PkhexLogic.Inspect(data) ?? throw new Exception($"{name} not inspected");
    var root = JsonDocument.Parse(json).RootElement;
    Console.WriteLine($"{name}: {opened.GetType().Name} {opened.Version} party={opened.PartyCount} place={root.GetProperty("place")}");
    Console.WriteLine(PkhexLogic.Advanced(data, """{"op":"checkBox","box":-1}"""));
    Console.WriteLine(PkhexLogic.Advanced(data, """{"op":"check","box":0,"slot":0}"""));
    Console.WriteLine(PkhexLogic.Advanced(data, """{"op":"checkBox","box":0}"""));
}
