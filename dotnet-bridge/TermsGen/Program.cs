using System.Text;
using PKHeX.Core;

// One line per term: category letter, Spanish name, translated name. Terms spelt the same in both are left out.
var output = Directory.CreateDirectory(args[0]).FullName;
var es = GameInfo.GetStrings("es");
var languages = new (string File, string Pkhex)[]
{
    ("en", "en"), ("fr", "fr"), ("de", "de"), ("it", "it"), ("ja", "ja"), ("ko", "ko"), ("zh", "zh-Hans"),
};
EntityContext[] contexts =
[
    EntityContext.Gen1, EntityContext.Gen2, EntityContext.Gen3, EntityContext.Gen4, EntityContext.Gen5, EntityContext.Gen6,
    EntityContext.Gen7, EntityContext.Gen8, EntityContext.Gen9, EntityContext.Gen7b, EntityContext.Gen8a, EntityContext.Gen8b,
    EntityContext.Gen9a,
];

foreach (var (file, pkhex) in languages)
{
    var lang = GameInfo.GetStrings(pkhex);
    var lines = new List<string>();

    void Category(char letter, IEnumerable<(string Es, string To)> pairs)
    {
        // The same Spanish word can name two things: the most frequent pairing wins, the first one on a tie.
        var votes = new Dictionary<string, Dictionary<string, int>>(StringComparer.Ordinal);
        foreach (var (from, to) in pairs)
        {
            if (string.IsNullOrWhiteSpace(from) || string.IsNullOrWhiteSpace(to) || from.Contains('\t') || to.Contains('\t'))
                continue;
            if (!votes.TryGetValue(from, out var options))
                votes[from] = options = new(StringComparer.Ordinal);
            options[to] = options.GetValueOrDefault(to) + 1;
        }
        foreach (var (from, options) in votes)
        {
            var best = options.MaxBy(o => o.Value).Key;
            if (best != from)
                lines.Add($"{letter}\t{from}\t{best}");
        }
    }

    Category('s', Zip(es.Species, lang.Species));
    Category('m', Zip(es.Move, lang.Move));
    Category('a', Zip(es.Ability, lang.Ability));
    Category('n', Zip(es.Natures, lang.Natures));
    Category('t', Zip(es.Types, lang.Types));
    Category('i', Zip(es.Item, lang.Item).Concat(contexts.SelectMany(c =>
        Zip(es.GetItemStrings(c), lang.GetItemStrings(c)))));
    Category('f', contexts.SelectMany(c => Enumerable.Range(1, es.Species.Count - 1).SelectMany(s => Zip(
        FormConverter.GetFormList((ushort)s, es.Types, es.forms, GameInfo.GenderSymbolUnicode, c),
        FormConverter.GetFormList((ushort)s, lang.Types, lang.forms, GameInfo.GenderSymbolUnicode, c)))));
    Category('g', Enum.GetValues<GameVersion>().Distinct().Select(v => (Version(es, v), Version(lang, v))));
    Category('l', Locations(lang));

    File.WriteAllText(Path.Combine(output, $"terms-{file}.tsv"), string.Join('\n', lines) + "\n", new UTF8Encoding(false));
    Console.WriteLine($"{file}: {lines.Count}");
}

static IEnumerable<(string, string)> Zip(IReadOnlyList<string> from, IReadOnlyList<string> to)
{
    for (int i = 0; i < Math.Min(from.Count, to.Count); i++)
        yield return (from[i], to[i]);
}

static string Version(GameStrings strings, GameVersion version)
{
    var list = strings.gamelist;
    return (uint)version < (uint)list.Length ? list[(int)version] : string.Empty;
}

// The raw name, as a creature's met location shows it, and the shortened ones the bridge makes for the place of a save.
IEnumerable<(string, string)> Locations(GameStrings lang)
{
    var sets = new (byte Generation, GameVersion Version)[]
    {
        (2, GameVersion.C), (3, GameVersion.E), (3, GameVersion.FR), (3, GameVersion.R), (3, GameVersion.CXD), (4, GameVersion.Pt),
        (4, GameVersion.HG), (5, GameVersion.B), (5, GameVersion.B2), (6, GameVersion.X), (6, GameVersion.OR), (7, GameVersion.SN),
        (7, GameVersion.US), (7, GameVersion.GP), (8, GameVersion.SW), (8, GameVersion.PLA), (8, GameVersion.BD), (9, GameVersion.SL),
        (9, GameVersion.ZA),
    };
    foreach (var (generation, version) in sets)
    {
        var from = es.GetLocations(generation, version);
        var to = lang.GetLocations(generation, version);
        if (from is null || to is null)
            continue;
        for (int id = 1; id <= ushort.MaxValue; id++)
        {
            var a = from.GetLocationName((ushort)id);
            var b = to.GetLocationName((ushort)id);
            if (string.IsNullOrWhiteSpace(a) || string.IsNullOrWhiteSpace(b))
                continue;
            yield return (a, b);
            var (halvesA, halvesB) = (Halves(a), Halves(b));
            for (int h = 0; h < Math.Min(halvesA.Length, halvesB.Length); h++)
                yield return (halvesA[h], halvesB[h]);
        }
    }
}

static string[] Halves(string name) => [.. name.Split(" / ").Select(part =>
{
    var paren = part.IndexOf(" (", StringComparison.Ordinal);
    var text = (paren > 0 ? part[..paren] : part).Trim();
    return text.Length == 0 ? text : char.ToUpperInvariant(text[0]) + text[1..];
})];
