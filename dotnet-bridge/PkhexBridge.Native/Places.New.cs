using System.Collections.Generic;
using System.IO;
using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

internal static partial class Places
{
    private const uint SvCurrentLocationId = 0x19FC5B7B;
    private const uint SvCurrentFieldId = 0xF17EB014;

    private sealed class NewData
    {
        public readonly List<(string Prefix, string Kind)> Kinds = [];
        public readonly Dictionary<string, int[]> ZoneTables = [];
        public readonly Dictionary<ulong, (string Kind, string Name)> SwshHashes = [];
        public readonly List<(string Game, string Prefix, string Kind, string Name)> Areas = [];
        public readonly Dictionary<string, string> Regions = [];
    }

    private static NewData? _newData;

    private static NewData LoadNewData()
    {
        if (_newData is { } cached)
            return cached;
        var data = new NewData();
        try
        {
            using var stream = typeof(Places).Assembly.GetManifestResourceStream("places_new.txt");
            if (stream is not null)
            {
                using var reader = new StreamReader(stream);
                while (reader.ReadLine() is { } line)
                    ParseNewLine(data, line);
            }
        }
        catch (Exception)
        {
        }
        _newData = data;
        return data;
    }

    private static void ParseNewLine(NewData data, string line)
    {
        if (line.Length == 0 || line[0] == '#')
            return;
        var f = line.Split('|');
        switch (f[0])
        {
            case "kind" when f.Length == 3:
                data.Kinds.Add((f[1], f[2]));
                break;
            case "zones" when f.Length == 3:
                data.ZoneTables[f[1]] = Array.ConvertAll(f[2].Split(','), int.Parse);
                break;
            case "hash" when f.Length == 5 && f[1] == "SWSH"
                && ulong.TryParse(f[2], System.Globalization.NumberStyles.HexNumber, null, out var hash):
                data.SwshHashes[hash] = (f[3], f[4]);
                break;
            case "code" when f.Length == 5 && f[1] == "SWSH":
                AddGalarCode(data, f[2], (f[3], f[4]));
                break;
            case "area" when f.Length == 5:
                data.Areas.Add((f[1], f[2], f[3], f[4]));
                break;
            case "region" when f.Length == 3:
                data.Regions[f[1]] = f[2];
                break;
        }
    }

    private static void AddGalarCode(NewData data, string code, (string Kind, string Name) place)
    {
        data.SwshHashes[GalarHash("z_" + code)] = place;
        data.SwshHashes[GalarHash("a_" + code)] = place;
        // Postwick only has houses inside; elsewhere an interior can be anything, so it keeps the zone's scenery.
        var inside = code == "t0101" ? ("HOUSE", place.Name) : place;
        for (var building = 1; building <= 20; building++)
        {
            for (var room = 1; room <= 12; room++)
                data.SwshHashes[GalarHash($"a_{code}_i{building:00}{room:00}")] = inside;
        }
    }

    /// <summary>FNV-1a 64 with the offset basis the game uses.</summary>
    private static ulong GalarHash(string name)
    {
        var hash = 0xCBF29CE484222645;
        foreach (var c in name)
            hash = (hash ^ c) * 0x100000001B3;
        return hash;
    }

    private static Place? FindNew(SaveFile sav)
    {
        var data = LoadNewData();
        return sav switch
        {
            SAV6XY => Region(data, "XY"),
            SAV6AO or SAV6AODemo => Region(data, "ORAS"),
            SAV7 s7 => FindAlola(data, s7),
            SAV7b => Region(data, "LGPE"),
            SAV8SWSH sw => FindGalar(data, sw),
            SAV8BS bs => FindBdsp(data, bs),
            SAV8LA la => FindLegendsArceus(data, la),
            SAV9SV sv => FindScarletViolet(data, sv),
            SAV9ZA => Region(data, "ZA"),
            _ => null,
        };
    }

    private static Place? Region(NewData data, string game) =>
        data.Regions.TryGetValue(game, out var name) ? new Place(name, "UNKNOWN") : null;

    private static Place? FindAlola(NewData data, SAV7 sav)
    {
        // Zone table read from Ultra Sun; Sun/Moon number their zones differently.
        if (sav is SAV7USUM && data.ZoneTables.TryGetValue("USUM", out var table))
        {
            var zone = sav.Situation.M;
            var names = GameInfo.GetStrings("es").GetLocationNames(7, sav.Version);
            if ((uint)zone < (uint)table.Length && NamedLocation(data, table[zone], names) is { } place)
                return place;
        }
        return Region(data, "SM");
    }

    private static Place? FindGalar(NewData data, SAV8SWSH sav)
    {
        if (data.SwshHashes.TryGetValue(sav.Coordinates.M, out var zone)
            && ResolveName(zone.Name, GameInfo.GetStrings("es").GetLocationNames(8, sav.Version)) is { } name)
            return new Place(name, zone.Kind);
        return Region(data, "SWSH");
    }

    private static Place? FindBdsp(NewData data, SAV8BS sav)
    {
        var place = NamedLocation(data, sav.ZoneID, GameInfo.GetStrings("es").GetLocationNames(8, sav.Version));
        return place ?? Region(data, "BDSP");
    }

    private static Place? FindLegendsArceus(NewData data, SAV8LA sav)
    {
        var map = sav.Coordinates.M;
        foreach (var (game, prefix, kind, nameRef) in data.Areas)
        {
            if (game != "PLA" || !map.StartsWith(prefix, StringComparison.Ordinal))
                continue;
            if (map.Length != prefix.Length && map[prefix.Length] != '_')
                continue;
            var name = ResolveName(nameRef, GameInfo.GetStrings("es").GetLocationNames(8, sav.Version));
            if (name is not null)
                return new Place(name, kind);
        }
        return Region(data, "PLA");
    }

    private static Place? FindScarletViolet(NewData data, SAV9SV sav)
    {
        var list = GameInfo.GetStrings("es").GetLocationNames(9, sav.Version);
        if (TryReadSvValue(sav, SvCurrentLocationId, out var id) && NamedLocation(data, id, list) is { } place)
            return place;
        if (TryReadSvValue(sav, SvCurrentFieldId, out var field))
        {
            var name = field switch { 0 => "Paldea", 1 => "Noroteo", 2 => "Academia Arándano", _ => null };
            if (name is not null)
                return new Place(name, "UNKNOWN");
        }
        return Region(data, "SV");
    }

    private static bool TryReadSvValue(SAV9SV sav, uint key, out int value)
    {
        value = 0;
        if (!sav.Accessor.TryGetBlock(key, out var block))
            return false;
        var data = block.Data;
        long number;
        switch (data.Length)
        {
            case 1: number = data[0]; break;
            case 2: number = System.Buffers.Binary.BinaryPrimitives.ReadUInt16LittleEndian(data); break;
            case 4: number = System.Buffers.Binary.BinaryPrimitives.ReadUInt32LittleEndian(data); break;
            case 8: number = (long)System.Buffers.Binary.BinaryPrimitives.ReadUInt64LittleEndian(data); break;
            default: return false;
        }
        if (number < 0 || number > int.MaxValue)
            return false;
        value = (int)number;
        return true;
    }

    /// <summary>Place for a PKHeX met location id: Spanish name without numeric part suffix, kind from the prefix rules.</summary>
    private static Place? NamedLocation(NewData data, int id, ReadOnlySpan<string> names)
    {
        if ((uint)id >= (uint)names.Length)
            return null;
        var name = CleanName(names[id]);
        if (name.Length == 0 || name[0] == '－' || name.StartsWith("Lugar ", StringComparison.OrdinalIgnoreCase))
            return null;
        return new Place(name, KindOf(data, name));
    }

    private static string? ResolveName(string reference, ReadOnlySpan<string> names)
    {
        if (reference.Length == 0 || reference[0] != '@')
            return reference;
        if (!int.TryParse(reference.AsSpan(1), out var id) || (uint)id >= (uint)names.Length)
            return null;
        var name = CleanName(names[id]);
        return name.Length == 0 ? null : name;
    }

    /// <summary>Trims the " (2)" / " (02)" suffix PKHeX adds to tell apart zones of the same place.</summary>
    private static string CleanName(string raw)
    {
        var name = raw.Trim();
        var open = name.LastIndexOf(" (", StringComparison.Ordinal);
        if (open >= 0 && name.EndsWith(')') && name.AsSpan(open + 2, name.Length - open - 3).IndexOfAnyExceptInRange('0', '9') < 0
            && name.Length - open - 3 > 0)
            name = name[..open].TrimEnd();
        else if (name.StartsWith('(') && name.EndsWith(')'))
            name = string.Empty;
        return name.Length == 0 ? name : char.ToUpperInvariant(name[0]) + name[1..];
    }

    private static string KindOf(NewData data, string name)
    {
        foreach (var (prefix, kind) in data.Kinds)
        {
            if (name.StartsWith(prefix, StringComparison.OrdinalIgnoreCase))
                return kind;
        }
        return "UNKNOWN";
    }
}
