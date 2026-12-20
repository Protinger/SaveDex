using System.Globalization;
using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

internal static partial class Places
{
    private static string? _oldText;

    private static string? KindName(char c) => c switch
    {
        'T' => "TOWN", 'C' => "CITY", 'R' => "ROUTE", 'F' => "FOREST", 'V' => "CAVE", 'M' => "MOUNTAIN", 'S' => "SNOW",
        'D' => "DESERT", 'B' => "BEACH", 'E' => "SEA", 'U' => "UNDERWATER", 'L' => "LAKE", 'W' => "SWAMP", 'N' => "RUINS",
        'O' => "VOLCANO", 'P' => "POKEMON_CENTER", 'H' => "SHOP", 'G' => "GYM", 'Q' => "LEAGUE", 'A' => "HOUSE", 'Y' => "LAB",
        'X' => "TOWER", 'I' => "FACILITY", 'Z' => "SHIP", 'J' => "LEGENDARY", _ => null,
    };

    private static string? OldText()
    {
        if (_oldText is { } cached)
            return cached;
        using var stream = typeof(Places).Assembly.GetManifestResourceStream("places_old.txt");
        if (stream is null)
            return null;
        using var reader = new StreamReader(stream);
        return _oldText = reader.ReadToEnd();
    }

    /// <summary>Finds "id,loc,kind" in the [section] of the data file.</summary>
    private static bool LookupOld(string section, int id, out int loc, out char kind)
    {
        loc = 0;
        kind = '?';
        var text = OldText();
        if (text is null)
            return false;
        var span = text.AsSpan();
        var header = $"[{section}]";
        var start = text.IndexOf(header, StringComparison.Ordinal);
        if (start < 0)
            return false;
        span = span[(start + header.Length)..];
        var key = id.ToString(CultureInfo.InvariantCulture);
        foreach (var range in span.Split('\n'))
        {
            var line = span[range].Trim();
            if (line.Length == 0)
                continue;
            if (line[0] == '[')
                break;
            var c1 = line.IndexOf(',');
            if (c1 <= 0 || !line[..c1].SequenceEqual(key))
                continue;
            var rest = line[(c1 + 1)..];
            var c2 = rest.IndexOf(',');
            if (c2 <= 0 || rest.Length != c2 + 2 || !int.TryParse(rest[..c2], NumberStyles.None, CultureInfo.InvariantCulture, out loc))
                return false;
            kind = rest[c2 + 1];
            return true;
        }
        return false;
    }

    private static string CleanLocation(string name, bool preferLast)
    {
        var slash = name.IndexOf(" / ", StringComparison.Ordinal);
        if (slash >= 0)
            name = preferLast ? name[(slash + 3)..] : name[..slash];
        var paren = name.IndexOf(" (", StringComparison.Ordinal);
        if (paren > 0)
            name = name[..paren];
        return name.Trim();
    }

    private static Place? ComposeOld(string section, int id, byte generation, GameVersion version, bool preferLast = false)
    {
        if (!LookupOld(section, id, out var loc, out var kindCode))
            return null;
        var kind = KindName(kindCode);
        if (kind is null)
            return null;
        var set = GameInfo.GetStrings("es").GetLocations(generation, version);
        if (set is null)
            return null;
        var name = CleanLocation(set.GetLocationName(loc), preferLast);
        if (name.Length == 0)
            return null;
        name = kindCode switch
        {
            'P' => "Centro Pokémon · " + name,
            'H' => "Tienda · " + name,
            'G' => "Gimnasio · " + name,
            _ => name,
        };
        return new Place(name, kind);
    }

    private static Place? FindOld(SaveFile sav)
    {
        switch (sav)
        {
            case SAV1 { Japanese: false } s1:
                return ComposeOld("G1", s1.Data[0x260A], 3, GameVersion.FR);
            case SAV2 { Japanese: false, Korean: false } s2 when s2.Version == GameVersion.C:
                return ComposeOld("C", (s2.Data[0x2843] << 8) | s2.Data[0x2844], 2, GameVersion.C);
            case SAV3 s3:
            {
                var large = s3.Large;
                var id = (large[4] << 8) | large[5];
                return s3 switch
                {
                    SAV3E => ComposeOld("E", id, 3, GameVersion.E, preferLast: true),
                    SAV3FRLG => ComposeOld("FRLG", id, 3, GameVersion.FR),
                    SAV3RS => ComposeOld("RS", id, 3, GameVersion.R),
                    _ => null,
                };
            }
            case SAV4 s4:
                return s4 switch
                {
                    SAV4Pt => ComposeOld("PT", s4.M, 4, GameVersion.Pt),
                    SAV4DP => ComposeOld("DP", s4.M, 4, GameVersion.D),
                    SAV4HGSS => ComposeOld("HGSS", s4.M, 4, GameVersion.HG),
                    _ => null,
                };
            case SAV5 s5:
                return ComposeOld(s5 is SAV5B2W2 ? "B2W2" : "BW", s5.PlayerPosition.M, 5, s5.Version);
            default:
                return null;
        }
    }
}
