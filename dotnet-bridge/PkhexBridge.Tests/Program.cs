using System.Diagnostics;
using System.Text.Json;
using PKHeX.Core;
using SaveDex.PkhexBridge.Native;

var root = FindRepoRoot();
var saves = args.Length != 0 ? args : DefaultSaves(root);
var tests = new Harness();

tests.Junk();
tests.Dex();
foreach (var path in saves)
    tests.File(path);
tests.CrossGeneration(saves);

Console.WriteLine($"\n{tests.Passed} checks passed, {tests.Failed} failed.");
return tests.Failed == 0 ? 0 : 1;

static string FindRepoRoot()
{
    for (var dir = new DirectoryInfo(Directory.GetCurrentDirectory()); dir is not null; dir = dir.Parent)
    {
        if (System.IO.File.Exists(Path.Combine(dir.FullName, "settings.gradle.kts")))
            return dir.FullName;
    }
    return Directory.GetCurrentDirectory();
}

static string[] DefaultSaves(string root)
{
    var dir = Path.Combine(root, ".claude", "swarm", "saves");
    var list = new List<string>();
    if (Directory.Exists(dir))
        list.AddRange(Directory.GetFiles(dir).Order());
    var black2 = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
        "Desktop", "Todo", "Vida", "Juegos", "Emuladores", "Desmume chetao", "Battery", "Pokémon Negro 2.sav");
    if (System.IO.File.Exists(black2))
        list.Add(black2);
    return [.. list];
}

internal sealed record Slot(int Box, int Index)
{
    public string Json => $"{{\"box\":{Box},\"slot\":{Index}}}";
}

internal sealed class Harness
{
    public int Passed { get; private set; }
    public int Failed { get; private set; }

    private void Check(bool ok, string what, string detail = "")
    {
        if (ok) Passed++;
        else Failed++;
        Console.WriteLine($"  [{(ok ? "ok" : "FAIL")}] {what}{(detail.Length != 0 ? ": " + detail : "")}");
    }

    private static string Move(Slot from, Slot to) => $"{{\"op\":\"move\",\"from\":{from.Json},\"to\":{to.Json}}}";
    private static string Clear(Slot slot) => $"{{\"op\":\"clear\",\"slot\":{slot.Json}}}";
    private static string Put(string pkm, string format, Slot to) => $"{{\"op\":\"put\",\"pkm\":\"{pkm}\",\"format\":\"{format}\",\"to\":{to.Json}}}";

    private static (bool Ok, string Code, string Message, byte[] Save) Edit(byte[] data, params string[] ops)
    {
        string json = PkhexLogic.Edit(data, "[" + string.Join(",", ops) + "]");
        RequireAscii(json);
        using var doc = JsonDocument.Parse(json);
        var root = doc.RootElement;
        return root.GetProperty("ok").GetBoolean()
            ? (true, "", "", Convert.FromBase64String(root.GetProperty("save").GetString()!))
            : (false, root.GetProperty("error").GetString()!, root.GetProperty("message").GetString()!, []);
    }

    private static void RequireAscii(string? json)
    {
        if (json is not null && json.Any(c => c > 0x7F))
            throw new InvalidOperationException("Non ASCII output");
    }

    private static JsonDocument Inspect(byte[] data)
    {
        var json = PkhexLogic.Inspect(data) ?? throw new InvalidOperationException("inspect returned null");
        RequireAscii(json);
        return JsonDocument.Parse(json);
    }

    private static JsonDocument? Export(byte[] data, Slot slot)
    {
        var json = PkhexLogic.ExportPokemon(data, slot.Box, slot.Index);
        RequireAscii(json);
        return json is null ? null : JsonDocument.Parse(json);
    }

    private static (string Pkm, string Format) Creature(byte[] data, Slot slot)
    {
        using var doc = Export(data, slot) ?? throw new InvalidOperationException($"nothing to export at {slot}");
        return (doc.RootElement.GetProperty("pkm").GetString()!, doc.RootElement.GetProperty("format").GetString()!);
    }

    private static string Contents(byte[] data)
    {
        using var doc = Inspect(data);
        var r = doc.RootElement;
        return r.GetProperty("party").GetRawText() + r.GetProperty("boxes").GetRawText();
    }

    private static (List<Slot> Full, List<Slot> Empty, int Party) Layout(byte[] data)
    {
        using var doc = Inspect(data);
        var full = new List<Slot>();
        var empty = new List<Slot>();
        SaveUtil.TryGetSaveFile((byte[])data.Clone(), out var sav);
        foreach (var box in doc.RootElement.GetProperty("boxes").EnumerateArray())
        {
            int b = box.GetProperty("index").GetInt32();
            int s = 0;
            foreach (var slot in box.GetProperty("slots").EnumerateArray())
            {
                if (!sav!.IsBoxSlotOverwriteProtected(b, s))
                    (slot.ValueKind == JsonValueKind.Null ? empty : full).Add(new Slot(b, s));
                s++;
            }
        }
        return (full, empty, doc.RootElement.GetProperty("party").GetArrayLength());
    }

    /// <summary>The Pokédex flags, on blank saves built in memory (no user data involved).</summary>
    public void Dex()
    {
        Console.WriteLine("\n== pokedex flags");
        foreach (var version in new[] { GameVersion.RD, GameVersion.C, GameVersion.Pt, GameVersion.B2, GameVersion.US, GameVersion.SW, GameVersion.SL })
        {
            try
            {
                var blank = BlankSaveFile.Get(version, "SaveDex", LanguageID.English);
                int max = blank.MaxSpeciesID;
                string none = PkhexLogic.DexFlags(blank);
                Check(none.Length == max && none.All(c => c == '0'), $"{version} blank dex is {max} zeros", $"{none.Length}");
                if (!blank.HasPokeDex)
                {
                    Console.WriteLine($"  [--] {version}: no Pokédex");
                    continue;
                }

                ushort seenOnly = 4, caught = 7;
                blank.SetSeen(seenOnly, true);
                blank.SetCaught(caught, true);
                if (!blank.GetSeen(seenOnly) || !blank.GetCaught(caught))
                {
                    Console.WriteLine($"  [--] {version}: PKHeX cannot set flags on a blank save, skipped");
                    continue;
                }
                var before = blank.Write().ToArray();
                string dex = PkhexLogic.DexFlags(blank);
                Check(dex.Length == max, $"{version} dex has one character per species", $"{dex.Length} of {max}");
                Check(dex[seenOnly - 1] == '1', $"{version} seen-only species is 1");
                Check(dex[caught - 1] == '2', $"{version} caught species is 2");
                bool consistent = Enumerable.Range(1, max).All(n => dex[n - 1] == (blank.GetCaught((ushort)n) ? '2' : blank.GetSeen((ushort)n) ? '1' : '0'));
                Check(consistent, $"{version} every character matches PKHeX's own flags");
                Check(blank.Write().ToArray().AsSpan().SequenceEqual(before), $"{version} reading the dex leaves the save untouched");
            }
            catch (Exception ex)
            {
                Check(false, $"{version} dex", ex.ToString());
            }
        }

        // End to end through inspect: any blank that reopens must report the field, all zeros.
        foreach (var version in new[] { GameVersion.RD, GameVersion.B2 })
        {
            try
            {
                var blank = BlankSaveFile.Get(version, "SaveDex", LanguageID.English);
                if (blank is SAV1 sav1)
                    sav1.BoxesInitialized = true;
                byte[] bytes = blank.Write().ToArray();
                if (PkhexLogic.Inspect(bytes) is not { } json)
                {
                    Console.WriteLine($"  [--] {version}: blank save is not re-detected, skipped");
                    continue;
                }
                using var doc = JsonDocument.Parse(json);
                string dex = doc.RootElement.GetProperty("dex").GetString()!;
                Check(dex.Length == blank.MaxSpeciesID, $"{version} inspect reports dex", $"{dex.Length}");
            }
            catch (Exception ex)
            {
                Check(false, $"{version} inspect dex", ex.Message);
            }
        }
    }

    public void Junk()
    {
        Console.WriteLine("== junk input");
        var random = new byte[524288];
        new Random(1).NextBytes(random);
        var watch = Stopwatch.StartNew();
        Check(PkhexLogic.Inspect(null) is null, "inspect(null) is null");
        Check(PkhexLogic.Inspect([]) is null, "inspect(empty) is null");
        Check(PkhexLogic.Inspect([1, 2, 3]) is null, "inspect(3 bytes) is null");
        Check(PkhexLogic.Inspect(random) is null, "inspect(random 512 KB) is null");
        Check(PkhexLogic.Inspect(new byte[524288]) is null, "inspect(zeros 512 KB) is null");
        Check(PkhexLogic.ExportPokemon(random, 0, 0) is null, "export(random) is null");
        Check(Edit(random).Code == "UNRECOGNISED", "edit(random) is UNRECOGNISED");
        Check(PkhexLogic.Advanced(random, "{\"op\":\"options\"}") is null, "advanced(random) is null");
        Check(watch.ElapsedMilliseconds < 2000, "junk rejected fast", $"{watch.ElapsedMilliseconds} ms");
    }

    public void File(string path)
    {
        var name = Path.GetFileName(path);
        var data = System.IO.File.ReadAllBytes(path);
        Console.WriteLine($"\n== {name} ({data.Length} bytes)");
        try
        {
            if (data.Length == 0)
            {
                Check(PkhexLogic.Inspect(data) is null, "empty file inspects as null");
                Check(Edit(data).Code == "UNRECOGNISED", "empty file cannot be edited");
                return;
            }
            var original = (byte[])data.Clone();
            Summary(data);
            Editing(data);
            Advanced(data);
            Check(data.AsSpan().SequenceEqual(original), "input buffer untouched");
        }
        catch (Exception ex)
        {
            Check(false, "unexpected exception", ex.ToString());
        }
    }

    private void Summary(byte[] data)
    {
        var watch = Stopwatch.StartNew();
        using var doc = Inspect(data);
        var r = doc.RootElement;
        var party = r.GetProperty("party");
        var boxes = r.GetProperty("boxes");
        int stored = boxes.EnumerateArray().Sum(b => b.GetProperty("slots").EnumerateArray().Count(s => s.ValueKind != JsonValueKind.Null));
        string S(string key) => r.GetProperty(key).ToString();
        Console.WriteLine($"  {S("gameCode")} \"{S("gameName")}\" gen {S("generation")} {S("format")} trainer {S("trainerName")} id {S("trainerId")} time {S("playTime")} money {S("money")} dex {S("seenCount")}/{S("caughtCount")}");
        Console.WriteLine($"  party {party.GetArrayLength()}, {boxes.GetArrayLength()} boxes of {boxes[0].GetProperty("slots").GetArrayLength()}, {stored} stored ({watch.ElapsedMilliseconds} ms)");
        foreach (var p in party.EnumerateArray().Take(2))
            Console.WriteLine("    " + Describe(p));
        var firstStored = boxes.EnumerateArray().SelectMany(b => b.GetProperty("slots").EnumerateArray()).FirstOrDefault(s => s.ValueKind != JsonValueKind.Null);
        if (firstStored.ValueKind == JsonValueKind.Object)
            Console.WriteLine("    box: " + Describe(firstStored));
        if (party.GetArrayLength() == 0)
            Console.WriteLine("  [--] this save has no party yet");
    }

    private static string Describe(JsonElement p)
    {
        string L(string key) => string.Join("/", p.GetProperty(key).EnumerateArray().Select(x => x.ToString()));
        string S(string key) => p.GetProperty(key).ToString();
        return $"{S("speciesName")} \"{S("nickname")}\" L{S("level")} [{L("types")}] {S("nature")} {S("ability")} item={S("heldItem")} OT {S("originalTrainer")} moves {L("moves")} stats {L("stats")} met {S("metLocation")} L{S("metLevel")}";
    }

    private void Editing(byte[] data)
    {
        SaveUtil.TryGetSaveFile((byte[])data.Clone(), out var sav);
        var (full, empty, party) = Layout(data);
        var content = Contents(data);

        var same = Edit(data);
        var differing = same.Ok && same.Save.Length == data.Length ? Enumerable.Range(0, data.Length).Where(i => data[i] != same.Save[i]).ToList() : null;
        // HeartGold/SoulSilver saves get their "box changed" flags (storage block) raised on every write.
        bool onlyExpected = differing is not null && (sav is SAV4HGSS ? differing.All(i => (i & 0x3FFFF) >= 0xF700) : differing.Count == 0);
        Check(onlyExpected && Contents(same.Save) == content, "no-op edit keeps length, contents and bytes", $"{differing?.Count} bytes differ{(differing?.Count > 0 ? ": " + string.Join(" ", differing.Select(i => i.ToString("X5"))) : "")}");

        // A box creature to work with: an existing one, or one seeded into the first box.
        var work = data;
        if (full.Count == 0)
        {
            work = Seed(data, empty[0]);
            (full, empty, party) = Layout(work);
            content = Contents(work);
        }

        var source = full[0];
        var target = empty[0];
        var creature = Creature(work, source);
        using (var exported = Export(work, source)!)
            Check(exported.RootElement.GetProperty("info").GetProperty("species").GetInt32() > 0, "export", $"{creature.Format}, {Convert.FromBase64String(creature.Pkm).Length} bytes, {exported.RootElement.GetProperty("info").GetProperty("speciesName")}");

        var moved = Edit(work, Move(source, target));
        Check(moved.Ok && moved.Save.Length == data.Length, "move box -> empty", moved.Message);
        Check(moved.Ok && Creature(moved.Save, target) == creature && Export(moved.Save, source) is null, "moved creature bytes identical");
        var back = Edit(moved.Save, Move(target, source));
        Check(back.Ok && Contents(back.Save) == content, "move + inverse restores contents", back.Message);
        Check(Reopens(moved.Save, sav!) && Reopens(back.Save, sav!), "checksums valid after edit");
        Check(Trailer(data, moved.Save), "footer and trailing bytes survive");

        var cleared = Edit(work, Clear(source));
        var restored = cleared.Ok ? Edit(cleared.Save, Put(creature.Pkm, creature.Format, source)) : cleared;
        Check(cleared.Ok && restored.Ok && Creature(restored.Save, source) == creature && Contents(restored.Save) == content, "clear + put gives identical creature", restored.Message);

        if (full.Count > 1)
        {
            var a = Creature(work, full[0]);
            var b = Creature(work, full[1]);
            var swapped = Edit(work, Move(full[0], full[1]));
            Check(swapped.Ok && Creature(swapped.Save, full[0]) == b && Creature(swapped.Save, full[1]) == a, "move onto occupied swaps", swapped.Message);
        }

        Check(Edit(work, Put(creature.Pkm, creature.Format, source)).Code == "OCCUPIED", "put onto occupied is OCCUPIED");
        if (party > 0)
            Check(Edit(work, Put(creature.Pkm, creature.Format, new Slot(-1, 0))).Code == "OCCUPIED", "put onto occupied party slot is OCCUPIED");
        Check(Edit(work, Clear(target)).Code == "EMPTY_SOURCE", "clear empty is EMPTY_SOURCE");
        Check(Edit(work, Move(target, source)).Code == "EMPTY_SOURCE", "move empty is EMPTY_SOURCE");
        Check(Edit(work, Clear(new Slot(999, 0))).Code == "OUT_OF_RANGE", "box 999 is OUT_OF_RANGE");
        Check(Edit(work, Move(source, new Slot(0, 999))).Code == "OUT_OF_RANGE", "slot 999 is OUT_OF_RANGE");
        Check(Edit(work, Clear(new Slot(-1, 6))).Code == "OUT_OF_RANGE", "party slot 6 is OUT_OF_RANGE");
        if (party < 5)
            Check(Edit(work, Move(source, new Slot(-1, party + 1))).Code == "OUT_OF_RANGE", "a party gap is OUT_OF_RANGE");
        Check(Edit(work, Put(Convert.ToBase64String(new byte[10]), creature.Format, target)).Code == "INCOMPATIBLE", "junk creature is INCOMPATIBLE");
        var noise = new byte[Convert.FromBase64String(creature.Pkm).Length];
        new Random(2).NextBytes(noise);
        Check(!Edit(work, Put(Convert.ToBase64String(noise), creature.Format, target)).Ok, "random creature bytes refused");
        Check(PkhexLogic.Edit(work, "nonsense").Contains("\"ok\":false"), "junk ops JSON refused");
        Check(PkhexLogic.Edit(work, "[{\"op\":\"move\",\"from\":{\"box\":\"a\",\"slot\":0},\"to\":{}}]").Contains("\"ok\":false"), "wrong JSON types refused");
        var atomic = Edit(work, Move(source, target), Clear(new Slot(999, 0)));
        Check(!atomic.Ok && atomic.Save.Length == 0, "failing batch writes nothing");

        // Party rules.
        var current = work;
        for (int i = party - 1; i > 0; i--)
        {
            var spare = Layout(current).Empty[0];
            var step = Edit(current, Move(new Slot(-1, i), spare));
            if (!step.Ok)
            {
                Check(step.Code == "LAST_IN_PARTY", "party member left behind is an egg-only case", step.Code);
                break;
            }
            current = step.Save;
        }
        var alone = Layout(current);
        if (alone.Party == 1)
        {
            Check(Edit(current, Clear(new Slot(-1, 0))).Code == "LAST_IN_PARTY", "clearing the last member is LAST_IN_PARTY");
            Check(Edit(current, Move(new Slot(-1, 0), alone.Empty[0])).Code == "LAST_IN_PARTY", "boxing the last member is LAST_IN_PARTY");
        }
        Check(Reopens(current, sav!), "party emptied to one member still reopens");
        var joined = Edit(current, Move(Layout(current).Full[0], new Slot(-1, alone.Party)));
        if (joined.Ok)
        {
            using var doc = Inspect(joined.Save);
            var members = doc.RootElement.GetProperty("party");
            var stats = members[members.GetArrayLength() - 1].GetProperty("stats").EnumerateArray().Select(x => x.GetInt32()).ToArray();
            SaveUtil.TryGetSaveFile((byte[])joined.Save.Clone(), out var reopened);
            var member = reopened!.GetPartySlotAtIndex(alone.Party);
            Check(members.GetArrayLength() == alone.Party + 1 && member.PartyStatsPresent && member.Stat_Level == member.CurrentLevel && stats.All(v => v > 0),
                "boxed creature joins the party with recomputed stats", string.Join("/", stats));
        }
        else
        {
            Check(false, "box -> party", joined.Message);
        }

        var renamed = PkhexLogic.Edit(work, "[{\"op\":\"renameBox\",\"box\":0,\"name\":\"Canci\\u00f3n\"}]");
        using (var doc = JsonDocument.Parse(renamed))
        {
            if (doc.RootElement.GetProperty("ok").GetBoolean())
            {
                using var after = Inspect(Convert.FromBase64String(doc.RootElement.GetProperty("save").GetString()!));
                var boxName = after.RootElement.GetProperty("boxes")[0].GetProperty("name").GetString();
                Check(boxName!.StartsWith("Canci"), "rename box", boxName);
            }
            else
            {
                Console.WriteLine($"  [--] rename box: {doc.RootElement.GetProperty("error")}");
            }
        }
    }

    private static bool Reopens(byte[] save, SaveFile like) =>
        PkhexLogic.TryOpenSave(save, out var sav) && sav.GetType() == like.GetType() && sav.ChecksumsValid;

    /// <summary>A copy of the first party member, or a legal creature when there is none, in an empty box slot.</summary>
    private byte[] Seed(byte[] data, Slot slot)
    {
        var (_, _, party) = Layout(data);
        string pkm, format;
        if (party > 0)
        {
            (pkm, format) = Creature(data, new Slot(-1, 0));
        }
        else
        {
            using var made = JsonDocument.Parse(PkhexLogic.Advanced(data, "{\"op\":\"legalize\",\"draft\":{\"species\":25,\"level\":20}}")!);
            pkm = made.RootElement.GetProperty("pkm").GetString()!;
            format = made.RootElement.GetProperty("format").GetString()!;
        }
        var put = Edit(data, Put(pkm, format, slot));
        Check(put.Ok, party > 0 ? "seed a box from the party" : "seed a box with a created creature", put.Message);
        return put.Save;
    }

    private static bool Trailer(byte[] before, byte[] after)
    {
        int extra = before.Length switch { 131088 => 16, 524410 => 122, _ => 0 };
        return before.Length == after.Length && before.AsSpan(before.Length - extra).SequenceEqual(after.AsSpan(after.Length - extra));
    }

    private void Advanced(byte[] data)
    {
        using (var doc = Inspect(data))
            Console.WriteLine($"  -- advanced ({doc.RootElement.GetProperty("gameCode")})");
        var (full, empty, party) = Layout(data);

        var watch = Stopwatch.StartNew();
        var optionsJson = PkhexLogic.Advanced(data, "{\"op\":\"options\"}");
        RequireAscii(optionsJson);
        using var options = JsonDocument.Parse(optionsJson!);
        var o = options.RootElement;
        Check(o.GetProperty("species").GetArrayLength() > 100 && o.GetProperty("moves").GetArrayLength() > 100, "options",
            $"{o.GetProperty("species").GetArrayLength()} species, {o.GetProperty("natures").GetArrayLength()} natures, {o.GetProperty("items").GetArrayLength()} items, {o.GetProperty("moves").GetArrayLength()} moves, iv {o.GetProperty("maxIv")} ev {o.GetProperty("maxEv")}/{o.GetProperty("maxEvTotal")} ({watch.ElapsedMilliseconds} ms)");

        var species = PkhexLogic.Advanced(data, "{\"op\":\"species\",\"species\":133}");
        RequireAscii(species);
        Check(species is not null, "species options (133)", species ?? "");

        var verdicts = new Dictionary<string, int>();
        var slots = Enumerable.Range(0, party).Select(i => new Slot(-1, i)).Concat(full.Take(60)).ToList();
        watch.Restart();
        string example = "";
        foreach (var slot in slots)
        {
            var json = PkhexLogic.Advanced(data, $"{{\"op\":\"check\",\"box\":{slot.Box},\"slot\":{slot.Index}}}");
            RequireAscii(json);
            if (json is null)
            {
                verdicts["null"] = verdicts.GetValueOrDefault("null") + 1;
                continue;
            }
            using var report = JsonDocument.Parse(json);
            var verdict = report.RootElement.GetProperty("verdict").GetString()!;
            verdicts[verdict] = verdicts.GetValueOrDefault(verdict) + 1;
            if (verdict != "LEGAL" && example.Length == 0)
                example = string.Join(" | ", report.RootElement.GetProperty("issues").EnumerateArray().Select(x => x.GetString()).Take(3));
        }
        Check(!verdicts.ContainsKey("null"), $"check {slots.Count} existing creatures", $"{string.Join(", ", verdicts.Select(v => $"{v.Key}={v.Value}"))} ({watch.ElapsedMilliseconds} ms) {example}");
        Check(PkhexLogic.Advanced(data, $"{{\"op\":\"check\",\"box\":{empty[0].Box},\"slot\":{empty[0].Index}}}") is null, "check of an empty slot is null");

        SaveUtil.TryGetSaveFile((byte[])data.Clone(), out var sav);
        int[] wanted = sav!.Generation == 3 ? [25, 133, 130, 94, 282] : [25, 133, 130, 94, 448];
        foreach (int id in wanted)
        {
            string draft = $"{{\"species\":{id},\"level\":50,\"nature\":3,\"moves\":[],\"ivs\":[31,31,31,31,31,31],\"evs\":[0,0,0,0,0,0],\"shiny\":false}}";
            Creation(data, sav, empty[0], id, "build", draft, legalExpected: false);
            Creation(data, sav, empty[0], id, "legalize", draft, legalExpected: true);
        }

        // A demanding draft: shiny, nickname, specific moves, item and EVs.
        string fancy = "{\"species\":25,\"level\":60,\"nature\":13,\"nickname\":\"Chispa\",\"heldItem\":" + FirstItem(o) + ",\"moves\":[85,98,86,45],\"ivs\":[31,0,31,31,31,31],\"evs\":[0,0,4,252,0,252],\"shiny\":true}";
        Creation(data, sav, empty[0], 25, "legalize", fancy, legalExpected: true);

        Check(PkhexLogic.Advanced(data, "{\"op\":\"build\",\"draft\":{\"species\":99999}}") is null, "impossible species is null");
        Check(PkhexLogic.Advanced(data, "{\"op\":\"nope\"}") is null && PkhexLogic.Advanced(data, "[1]") is null && PkhexLogic.Advanced(data, "{{") is null, "junk requests are null");
    }

    private static int FirstItem(JsonElement options) =>
        options.GetProperty("items").GetArrayLength() > 1 ? options.GetProperty("items")[1].GetProperty("id").GetInt32() : 0;

    private void Creation(byte[] data, SaveFile sav, Slot slot, int species, string op, string draft, bool legalExpected)
    {
        var watch = Stopwatch.StartNew();
        var json = PkhexLogic.Advanced(data, $"{{\"op\":\"{op}\",\"draft\":{draft}}}");
        long elapsed = watch.ElapsedMilliseconds;
        RequireAscii(json);
        if (json is null)
        {
            Check(false, $"{op} {species}", $"null ({elapsed} ms)");
            return;
        }
        using var doc = JsonDocument.Parse(json);
        var r = doc.RootElement;
        var info = r.GetProperty("info");
        var verdict = r.GetProperty("report").GetProperty("verdict").GetString();
        var issues = string.Join(" | ", r.GetProperty("report").GetProperty("issues").EnumerateArray().Select(x => x.GetString()).Take(3));
        string S(string key) => info.GetProperty(key).ToString();
        string detail = $"{S("speciesName")} L{S("level")}{(info.GetProperty("shiny").GetBoolean() ? " shiny" : "")} {S("nature")} iv {string.Join("/", info.GetProperty("ivs").EnumerateArray())} moves {string.Join("/", info.GetProperty("moves").EnumerateArray())} -> {verdict} ({elapsed} ms) {issues}";

        // The result must survive being written into the save and keep its verdict there.
        var put = Edit(data, Put(r.GetProperty("pkm").GetString()!, r.GetProperty("format").GetString()!, slot));
        string after = "not written: " + put.Message;
        if (put.Ok)
        {
            var check = PkhexLogic.Advanced(put.Save, $"{{\"op\":\"check\",\"box\":{slot.Box},\"slot\":{slot.Index}}}");
            using var report = JsonDocument.Parse(check!);
            after = report.RootElement.GetProperty("verdict").GetString()!;
        }

        bool ok = info.GetProperty("species").GetInt32() == species && put.Ok && elapsed < 6000
            && (!legalExpected || (verdict != "ILLEGAL" && after != "ILLEGAL"));
        Check(ok, $"{op} {species}", detail + (after == verdict ? "" : $" [after put: {after}]"));
    }

    public void CrossGeneration(string[] paths)
    {
        Console.WriteLine("\n== cross-generation put");
        var opened = paths.Where(p => new FileInfo(p).Length > 0)
            .Select(p => (Name: Path.GetFileName(p), Data: System.IO.File.ReadAllBytes(p)))
            .Select(x => (x.Name, x.Data, Sav: SaveUtil.TryGetSaveFile((byte[])x.Data.Clone(), out var s) ? s : null))
            .Where(x => x.Sav is not null)
            .ToList();

        // A save without creatures still has to work as a source.
        for (int i = 0; i < opened.Count; i++)
        {
            var (full, empty, party) = Layout(opened[i].Data);
            if (full.Count == 0 && party == 0)
                opened[i] = (opened[i].Name, Seed(opened[i].Data, empty[0]), opened[i].Sav);
        }

        foreach (var from in opened.GroupBy(x => x.Sav!.Generation).Select(g => g.First()).OrderBy(x => x.Sav!.Generation))
        {
            var (full, _, party) = Layout(from.Data);
            var sources = Enumerable.Range(0, party).Select(i => new Slot(-1, i)).Concat(full.Take(40)).ToList();
            foreach (var to in opened.GroupBy(x => x.Sav!.Generation).Select(g => g.First()).OrderBy(x => x.Sav!.Generation))
            {
                if (from.Name == to.Name)
                    continue;
                var (_, empty, _) = Layout(to.Data);
                var codes = new Dictionary<string, int>();
                string sample = "";
                var verdicts = new Dictionary<string, int>();
                int eggs = 0;
                foreach (var slot in sources)
                {
                    using var exported = Export(from.Data, slot)!;
                    var info = exported.RootElement.GetProperty("info");
                    if (info.GetProperty("egg").GetBoolean())
                    {
                        eggs++;
                        continue;
                    }
                    var put = Edit(to.Data, Put(exported.RootElement.GetProperty("pkm").GetString()!, exported.RootElement.GetProperty("format").GetString()!, empty[0]));
                    codes[put.Ok ? "ok" : put.Code] = codes.GetValueOrDefault(put.Ok ? "ok" : put.Code) + 1;
                    if (put.Ok)
                    {
                        using var report = JsonDocument.Parse(PkhexLogic.Advanced(put.Save, $"{{\"op\":\"check\",\"box\":{empty[0].Box},\"slot\":{empty[0].Index}}}")!);
                        var verdict = report.RootElement.GetProperty("verdict").GetString()!;
                        verdicts[verdict] = verdicts.GetValueOrDefault(verdict) + 1;
                    }
                    if (put.Ok && sample.Length == 0)
                    {
                        using var landed = Export(put.Save, empty[0])!;
                        var after = landed.RootElement.GetProperty("info");
                        if (after.GetProperty("originalTrainer").GetString() != info.GetProperty("originalTrainer").GetString())
                            Check(false, "original trainer preserved", $"{info.GetProperty("originalTrainer")} -> {after.GetProperty("originalTrainer")}");
                        sample = $"{info.GetProperty("speciesName")} -> {landed.RootElement.GetProperty("format")}, OT {after.GetProperty("originalTrainer")}";
                    }
                }

                bool backwards = to.Sav!.Generation < from.Sav!.Generation;
                bool good = backwards ? !codes.ContainsKey("ok") && !codes.ContainsKey("INTERNAL") : !codes.ContainsKey("INTERNAL") && !codes.ContainsKey("VERIFY_FAILED");
                Check(good, $"gen {from.Sav.Generation} -> gen {to.Sav.Generation} ({from.Name} -> {to.Name})",
                    $"{string.Join(", ", codes.Select(c => $"{c.Key}={c.Value}"))}{(eggs != 0 ? $", {eggs} eggs skipped" : "")} {sample} {string.Join(" ", verdicts.Select(v => $"{v.Key}:{v.Value}"))}");
            }
        }
    }
}
