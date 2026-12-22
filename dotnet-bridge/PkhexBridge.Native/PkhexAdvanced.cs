using System.Buffers;
using System.Diagnostics;
using System.Text;
using System.Text.Json;
using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

/// <summary>
/// Advanced-mode requests: creation form options, legality reports, building and legalising creatures.
/// PKHeX.Core has no auto-legaliser, so both build and legalize start from real encounter templates.
/// </summary>
public static partial class PkhexLogic
{
    /// <summary>Language of the legality explanations; every other name is Spanish, the app's own key for translating it.</summary>
    private static volatile string Language = "es";
    private const long BuildBudgetMs = 1000;
    private const long LegalizeBudgetMs = 3000;

    private sealed record Draft(
        ushort Species,
        byte Form,
        string Nickname,
        byte Level,
        int Nature,
        int Ability,
        int HeldItem,
        ushort[] Moves,
        int[] Ivs,
        int[] Evs,
        bool Shiny);

    /// <summary>Returns ASCII JSON for the request, or null when it is impossible or malformed.</summary>
    public static string? Advanced(byte[]? data, string? requestJson)
    {
        try
        {
            if (string.IsNullOrWhiteSpace(requestJson) || !TryOpenSave(data, out SaveFile? sav))
                return null;

            using var doc = JsonDocument.Parse(requestJson);
            var request = doc.RootElement;
            if (request.ValueKind != JsonValueKind.Object || !request.TryGetProperty("op", out var op) || op.ValueKind != JsonValueKind.String)
                return null;

            Language = request.TryGetProperty("language", out var lang) && lang.ValueKind == JsonValueKind.String
                && GameLanguage.IsLanguageValid(lang.GetString()) ? lang.GetString()! : "es";
            ParseSettings.InitFromSaveFileData(sav);
            // The word filters are console features; DS and GBA games never had them.
            ParseSettings.Settings.WordFilter.CheckWordFilter = sav.Generation >= 6;
            try
            {
                return op.GetString() switch
                {
                    "options" => Options(sav),
                    "species" => SpeciesInfo(sav, ReadInt(request, "species", 0)),
                    "check" => Check(sav, ReadInt(request, "box", int.MinValue), ReadInt(request, "slot", int.MinValue)),
                    "checkBox" => CheckBox(sav, ReadInt(request, "box", int.MinValue)),
                    "draftOf" => DraftOfSlot(sav, ReadInt(request, "box", int.MinValue), ReadInt(request, "slot", int.MinValue)),
                    "modify" => ReadDraft(sav, request) is { } edited
                        ? Modify(sav, ReadInt(request, "box", int.MinValue), ReadInt(request, "slot", int.MinValue), edited)
                        : null,
                    "build" => ReadDraft(sav, request) is { } draft ? Build(sav, draft) : null,
                    "legalize" => ReadDraft(sav, request) is { } draft ? Legalize(sav, draft) : null,
                    _ => null,
                };
            }
            finally
            {
                ParseSettings.ClearActiveTrainer();
            }
        }
        catch (Exception)
        {
            return null;
        }
    }

    private static string WriteObject(Action<Utf8JsonWriter> body)
    {
        var buffer = new ArrayBufferWriter<byte>(4096);
        using (var w = new Utf8JsonWriter(buffer, AsciiJsonOptions))
        {
            w.WriteStartObject();
            body(w);
            w.WriteEndObject();
        }
        return Encoding.ASCII.GetString(buffer.WrittenSpan);
    }

    private static int ReadInt(JsonElement parent, string name, int fallback) =>
        parent.TryGetProperty(name, out var p) && p.ValueKind == JsonValueKind.Number && p.TryGetInt32(out int v) ? v : fallback;

    private static int[] ReadInts(JsonElement parent, string name)
    {
        if (!parent.TryGetProperty(name, out var p) || p.ValueKind != JsonValueKind.Array)
            return [];
        var list = new List<int>();
        foreach (var item in p.EnumerateArray())
        {
            if (item.ValueKind == JsonValueKind.Number && item.TryGetInt32(out int v))
                list.Add(v);
        }
        return [.. list];
    }

    private static Draft? ReadDraft(SaveFile sav, JsonElement request)
    {
        if (!request.TryGetProperty("draft", out var d) || d.ValueKind != JsonValueKind.Object)
            return null;

        int species = ReadInt(d, "species", 0);
        if (species <= 0 || species > sav.MaxSpeciesID || !sav.Personal.IsSpeciesInGame((ushort)species))
            return null;
        int form = ReadInt(d, "form", 0);
        if (form < 0 || form > byte.MaxValue || (form != 0 && !sav.Personal.IsPresentInGame((ushort)species, (byte)form)))
            return null;

        string nickname = d.TryGetProperty("nickname", out var n) && n.ValueKind == JsonValueKind.String
            ? n.GetString() ?? string.Empty
            : string.Empty;
        return MakeDraft(
            sav, species, form, nickname,
            ReadInt(d, "level", 50),
            ReadInt(d, "nature", 0),
            ReadInt(d, "ability", 0),
            ReadInt(d, "heldItem", 0),
            ReadInts(d, "moves"),
            ReadInts(d, "ivs"),
            ReadInts(d, "evs"),
            d.TryGetProperty("shiny", out var s) && s.ValueKind == JsonValueKind.True);
    }

    /// <summary>Clamps raw values to what the save's game can hold, so a draft and the draft of a creature compare fairly.</summary>
    private static Draft MakeDraft(
        SaveFile sav, int species, int form, string nickname, int level, int nature, int ability, int item,
        IEnumerable<int> rawMoves, int[] rawIvs, int[] rawEvs, bool shiny)
    {
        var ivs = new int[6];
        var evs = new int[6];
        for (int i = 0; i < 6; i++)
        {
            ivs[i] = Math.Clamp(i < rawIvs.Length ? rawIvs[i] : 31, 0, sav.MaxIV);
            evs[i] = Math.Clamp(i < rawEvs.Length ? rawEvs[i] : 0, 0, sav.MaxEV);
        }

        ushort[] moves = rawMoves
            .Where(m => m > 0 && m <= sav.MaxMoveID)
            .Select(m => (ushort)m)
            .Distinct()
            .Take(4)
            .ToArray();

        return new Draft(
            (ushort)species,
            (byte)form,
            nickname.Trim(),
            (byte)Math.Clamp(level, 1, 100),
            Math.Clamp(nature, 0, 24),
            ability,
            item > 0 && item <= sav.MaxItemID ? item : 0,
            moves,
            ivs,
            evs,
            shiny);
    }

    // Options

    private static string Options(SaveFile sav)
    {
        var items = Spanish.GetItemStrings(sav.Context, sav.Version);
        var blank = sav.BlankPKM;
        return WriteObject(w =>
        {
            w.WriteStartArray("species");
            for (int id = 1; id <= sav.MaxSpeciesID; id++)
            {
                if (sav.Personal.IsSpeciesInGame((ushort)id))
                    WriteNamed(w, id, SafeLookup(Spanish.Species, id, string.Empty));
            }
            w.WriteEndArray();

            w.WriteStartArray("natures");
            if (sav.Generation >= 3)
            {
                for (int id = 0; id < 25; id++)
                    WriteNamed(w, id, SafeLookup(Spanish.Natures, id, string.Empty));
            }
            w.WriteEndArray();

            w.WriteStartArray("items");
            WriteNamed(w, 0, "Ninguno");
            foreach (ushort id in sav.HeldItems)
            {
                if (id == 0 || id > sav.MaxItemID)
                    continue;
                string name = SafeLookup(items, id, string.Empty, Spanish.Item);
                if (IsRealName(name))
                    WriteNamed(w, id, name);
            }
            w.WriteEndArray();

            w.WriteStartArray("moves");
            for (int id = 1; id <= sav.MaxMoveID; id++)
            {
                string name = SafeLookup(Spanish.Move, id, string.Empty);
                if (IsRealName(name) && !MoveInfo.IsDummiedMove(blank, (ushort)id))
                    WriteNamed(w, id, name);
            }
            w.WriteEndArray();

            w.WriteNumber("maxIv", sav.MaxIV);
            w.WriteNumber("maxEv", sav.MaxEV);
            w.WriteNumber("maxEvTotal", sav.Generation <= 2 ? sav.MaxEV * 6 : 510);
        });
    }

    private static bool IsRealName(string name) => name.Length != 0 && name != "???" && !name.StartsWith('(') && name != "---";

    private static void WriteNamed(Utf8JsonWriter w, int id, string name)
    {
        w.WriteStartObject();
        w.WriteNumber("id", id);
        w.WriteString("name", name);
        w.WriteEndObject();
    }

    private static string? SpeciesInfo(SaveFile sav, int species)
    {
        if (species <= 0 || species > sav.MaxSpeciesID || !sav.Personal.IsSpeciesInGame((ushort)species))
            return null;

        string[] names = FormConverter.GetFormList((ushort)species, Spanish.Types, Spanish.forms, GameInfo.GenderSymbolUnicode, sav.Context);
        int count = 1;
        for (int i = 1; i < names.Length && i <= byte.MaxValue; i++)
        {
            if (sav.Personal.IsPresentInGame((ushort)species, (byte)i) && !FormInfo.IsBattleOnlyForm((ushort)species, (byte)i, sav.Generation))
                count = i + 1;
        }

        var abilities = new List<int>();
        if (sav.Generation >= 3)
        {
            for (int form = 0; form < count; form++)
            {
                if (form != 0 && !sav.Personal.IsPresentInGame((ushort)species, (byte)form))
                    continue;
                var pi = sav.Personal.GetFormEntry((ushort)species, (byte)form);
                for (int i = 0; i < pi.AbilityCount; i++)
                {
                    int ability = pi.GetAbilityAtIndex(i);
                    if (ability > 0 && ability <= sav.MaxAbilityID && !abilities.Contains(ability))
                        abilities.Add(ability);
                }
            }
        }

        return WriteObject(w =>
        {
            w.WriteStartArray("abilities");
            foreach (int ability in abilities)
                WriteNamed(w, ability, SafeLookup(Spanish.Ability, ability, $"#{ability}"));
            w.WriteEndArray();

            w.WriteStartArray("forms");
            for (int i = 0; i < count; i++)
            {
                string name = i < names.Length ? names[i] : string.Empty;
                if (name.Length == 0)
                    name = i == 0 ? "Normal" : $"Forma {i}";
                w.WriteStringValue(name);
            }
            w.WriteEndArray();
        });
    }

    // Legality

    private static string? Check(SaveFile sav, int box, int slot)
    {
        if (!TryReadExistingSlot(sav, box, slot, out PKM? pk))
            return null;
        var la = Analyse(sav, pk, SourceOf(box));
        return WriteObject(w => WriteReport(w, la));
    }

    private static StorageSlotType SourceOf(int box) => box == PartyBoxIndex ? StorageSlotType.Party : StorageSlotType.Box;

    private static string? CheckBox(SaveFile sav, int box)
    {
        int count = box == PartyBoxIndex ? (sav.HasParty ? Math.Clamp(sav.PartyCount, 0, MaxPartySize) : 0)
            : sav.HasBox && box >= 0 && box < sav.BoxCount ? sav.BoxSlotCount : -1;
        if (count < 0)
            return null;

        return WriteObject(w =>
        {
            for (int slot = 0; slot < count; slot++)
            {
                if (!TryReadExistingSlot(sav, box, slot, out PKM? pk))
                    continue;
                w.WriteString(slot.ToString(System.Globalization.CultureInfo.InvariantCulture), Verdict(Analyse(sav, pk, SourceOf(box)), out _));
            }
        });
    }

    private static LegalityAnalysis Analyse(SaveFile sav, PKM pk, StorageSlotType source = StorageSlotType.None) =>
        pk.GetType() == sav.PKMType
            ? new LegalityAnalysis(pk, sav.Personal, source)
            : new LegalityAnalysis(pk, source);

    private const string RegionExplanation =
        "El emulador guarda una región de consola distinta de la del país de origen de este Pokémon. " +
        "Una consola real no lo hace, pero no indica que el Pokémon esté manipulado.";

    // The 3DS console region and the country of origin, which emulators can pair in ways no console does.
    private static bool IsRegionResult(CheckResult result) =>
        result.Identifier == CheckIdentifier.Geography
        && result.Result is LegalityCheckResultCode.GeoHardwareInvalid or LegalityCheckResultCode.GeoHardwareRange;

    /// <summary>ILLEGAL, SUSPICIOUS or LEGAL. <paramref name="regionOnly"/> is set when emulator region data was the only invalid finding.</summary>
    private static string Verdict(LegalityAnalysis la, out bool regionOnly)
    {
        regionOnly = false;
        bool fishy = false;
        bool region = false;
        bool otherInvalid = !la.Parsed;
        if (la.Parsed)
        {
            foreach (var result in la.Results)
            {
                if (result.Judgement == Severity.Fishy)
                    fishy = true;
                else if (result.Judgement != Severity.Invalid)
                    continue;
                else if (IsRegionResult(result))
                    region = true;
                else
                    otherInvalid = true;
            }
            foreach (var move in la.Info.Moves)
                otherInvalid |= !move.Valid;
            foreach (var move in la.Info.Relearn)
                otherInvalid |= !move.Valid;
        }

        if (otherInvalid || (!la.Valid && !region))
            return "ILLEGAL";
        if (region)
        {
            regionOnly = true;
            return "SUSPICIOUS";
        }
        return fishy ? "SUSPICIOUS" : "LEGAL";
    }

    private static void WriteReport(Utf8JsonWriter w, LegalityAnalysis la)
    {
        string verdict = Verdict(la, out bool regionOnly);
        var context = LegalityLocalizationContext.Create(la, Language);
        var invalid = new List<string>();
        var fishy = new List<string>();

        if (!la.Parsed)
        {
            invalid.Add(context.Settings.Lines.AnalysisUnavailable);
        }
        else
        {
            if (regionOnly)
                fishy.Add(RegionExplanation);
            else if (!la.Valid)
            {
                LegalityFormatting.AddMoves(context, la.Info.Moves, invalid, la.Info.Entity.Context, state: false);
                if (la.Info.Entity.Format >= 6)
                    LegalityFormatting.AddRelearn(context, la.Info.Relearn, invalid, state: false);
            }
            foreach (var result in la.Results)
            {
                if (result.Judgement == Severity.Invalid && !(regionOnly && IsRegionResult(result)))
                    invalid.Add(context.Humanize(result));
                else if (result.Judgement == Severity.Fishy)
                    fishy.Add(context.Humanize(result));
            }
        }

        w.WriteString("verdict", verdict);
        w.WriteStartArray("issues");
        foreach (string line in invalid.Concat(fishy).Distinct())
            w.WriteStringValue(line);
        w.WriteEndArray();
    }

    private static string DraftResult(SaveFile sav, PKM pk, StorageSlotType source = StorageSlotType.Box)
    {
        var la = Analyse(sav, pk, source);
        return WriteObject(w =>
        {
            WriteExported(w, pk, sav);
            w.WriteStartObject("report");
            WriteReport(w, la);
            w.WriteEndObject();
        });
    }

    // Encounter search

    private static GameVersion[] SearchVersions(SaveFile sav, PKM template)
    {
        // The save's own game first, then its generation, then older games that can transfer into it.
        return GameUtil.GetVersionsWithinRange(template, template.Context)
            .OrderBy(v => v == sav.Version ? 0 : 1)
            .ThenBy(v => Math.Abs(sav.Generation - GameUtil.get_Generation(v)))
            .ToArray();
    }

    private static IEnumerable<IEncounterable> Encounters(SaveFile sav, Draft draft, ushort[] moves)
    {
        var template = sav.BlankPKM;
        template.Species = draft.Species;
        template.Form = draft.Form;
        template.Gender = template.GetSaneGender();
        var versions = SearchVersions(sav, template);
        return EncounterMovesetGenerator.GenerateEncounters(template, sav, moves, versions);
    }

    private static EncounterCriteria Criteria(SaveFile sav, Draft draft, int variant)
    {
        var criteria = EncounterCriteria.Unrestricted;
        if (variant >= 3)
            return criteria;

        criteria = criteria with { Shiny = draft.Shiny ? Shiny.Always : Shiny.Never };
        if (sav.Generation >= 3 && variant <= 1)
            criteria = criteria with { Nature = (Nature)draft.Nature };
        if (variant == 0 && sav.Generation >= 3)
        {
            criteria = criteria with
            {
                IV_HP = (sbyte)draft.Ivs[0],
                IV_ATK = (sbyte)draft.Ivs[1],
                IV_DEF = (sbyte)draft.Ivs[2],
                IV_SPA = (sbyte)draft.Ivs[3],
                IV_SPD = (sbyte)draft.Ivs[4],
                IV_SPE = (sbyte)draft.Ivs[5],
            };
        }
        return criteria;
    }

    /// <summary>Generates the encounter and brings it to the save's format, evolved into the drafted species.</summary>
    private static PKM? Generate(SaveFile sav, Draft draft, IEncounterable encounter, EncounterCriteria criteria)
    {
        RecentTrainerCache.SetRecentTrainer(sav);
        PKM pk = encounter.ConvertToPKM(sav, criteria);
        if (pk.IsEgg)
            pk.ForceHatchPKM(sav);

        if (pk.GetType() != sav.PKMType)
        {
            PKM? converted = Convert(sav, pk);
            if (converted is null)
                return null;
            pk = converted;
        }
        FixConsoleRegion(pk);

        if (pk.Species != draft.Species || pk.Form != draft.Form)
        {
            int abilityIndex = pk.AbilityNumber >> 1;
            pk.Species = draft.Species;
            pk.Form = draft.Form;
            var pi = pk.PersonalInfo;
            if (pi.Genderless)
                pk.Gender = 2;
            else if (pi.OnlyFemale)
                pk.Gender = 1;
            else if (pi.OnlyMale)
                pk.Gender = 0;
            if (pk.Format >= 3 && abilityIndex < pi.AbilityCount)
                pk.RefreshAbility(abilityIndex);
            if (!pk.IsNicknamed)
                pk.ClearNickname();
        }

        sav.AdaptToSaveFile(pk, isParty: false, EntityImportOption.Enable);
        Finish(pk);
        return pk;
    }

    private static void Finish(PKM pk)
    {
        pk.HealPP();
        pk.ResetPartyStats();
        pk.RefreshChecksum();
    }

    private static PKM? Accept(SaveFile sav, PKM pk, Action<PKM> change)
    {
        PKM copy = pk.Clone();
        change(copy);
        Finish(copy);
        return Analyse(sav, copy).Valid ? copy : null;
    }

    private static void SetMoveList(PKM pk, ushort[] moves)
    {
        pk.Move1_PPUps = pk.Move2_PPUps = pk.Move3_PPUps = pk.Move4_PPUps = 0;
        pk.Move1 = moves.Length > 0 ? moves[0] : (ushort)0;
        pk.Move2 = moves.Length > 1 ? moves[1] : (ushort)0;
        pk.Move3 = moves.Length > 2 ? moves[2] : (ushort)0;
        pk.Move4 = moves.Length > 3 ? moves[3] : (ushort)0;
        if (pk is ITechRecord record)
            record.SetRecordFlags(moves);
    }

    private static ushort[] CurrentMoves(PKM pk) =>
        new[] { pk.Move1, pk.Move2, pk.Move3, pk.Move4 }.Where(m => m != 0).ToArray();

    private static ushort[] LevelUpMoves(SaveFile sav, PKM pk)
    {
        Span<ushort> moves = stackalloc ushort[4];
        GameData.GetLearnSource(sav.Version).SetEncounterMoves(pk.Species, pk.Form, pk.CurrentLevel, moves);
        return moves.ToArray().Where(m => m != 0).ToArray();
    }

    private static void SetIvList(PKM pk, int[] ivs)
    {
        pk.IV_HP = ivs[0];
        pk.IV_ATK = ivs[1];
        pk.IV_DEF = ivs[2];
        pk.IV_SPA = ivs[3];
        pk.IV_SPD = ivs[4];
        pk.IV_SPE = ivs[5];
    }

    private static void SetEvList(PKM pk, int[] evs)
    {
        pk.EV_HP = evs[0];
        pk.EV_ATK = evs[1];
        pk.EV_DEF = evs[2];
        pk.EV_SPA = evs[3];
        pk.EV_SPD = evs[4];
        pk.EV_SPE = evs[5];
    }

    private static int[] IvList(PKM pk) => [pk.IV_HP, pk.IV_ATK, pk.IV_DEF, pk.IV_SPA, pk.IV_SPD, pk.IV_SPE];

    private static int[] EvList(PKM pk) => [pk.EV_HP, pk.EV_ATK, pk.EV_DEF, pk.EV_SPA, pk.EV_SPD, pk.EV_SPE];

    private static bool WantsNickname(PKM pk, Draft draft) =>
        draft.Nickname.Length != 0 && !string.Equals(draft.Nickname, SafeLookup(Spanish.Species, draft.Species, string.Empty), StringComparison.OrdinalIgnoreCase)
            && !string.Equals(draft.Nickname, SpeciesName.GetSpeciesNameGeneration(draft.Species, pk.Language, pk.Format), StringComparison.OrdinalIgnoreCase);

    private static int AbilityIndexOf(PKM pk, int ability)
    {
        var pi = pk.PersonalInfo;
        for (int i = 0; i < pi.AbilityCount; i++)
        {
            if (pi.GetAbilityAtIndex(i) == ability)
                return i;
        }
        return -1;
    }

    // Build: exactly the drafted values, on top of the closest real encounter so that legality means something.

    private static string Build(SaveFile sav, Draft draft)
    {
        PKM? pk = null;
        var clock = Stopwatch.StartNew();
        foreach (var moves in draft.Moves.Length != 0 ? new[] { draft.Moves, [] } : [[]])
        {
            foreach (var encounter in Encounters(sav, draft, moves))
            {
                try
                {
                    pk = Generate(sav, draft, encounter, Criteria(sav, draft, 0));
                }
                catch (Exception)
                {
                    pk = null;
                }
                if (pk is not null || clock.ElapsedMilliseconds > BuildBudgetMs)
                    break;
            }
            if (pk is not null || clock.ElapsedMilliseconds > BuildBudgetMs)
                break;
        }

        pk ??= BlankFor(sav, draft);
        ApplyExactly(sav, pk, draft);
        return DraftResult(sav, pk);
    }

    private static PKM BlankFor(SaveFile sav, Draft draft)
    {
        PKM pk = sav.BlankPKM;
        EntityTemplates.TemplateFields(pk, sav);
        pk.Species = draft.Species;
        pk.Form = draft.Form;
        pk.Version = sav.Version;
        pk.PID = Util.Rand32();
        if (pk.Format >= 6)
            pk.EncryptionConstant = Util.Rand32();
        pk.Gender = pk.GetSaneGender();
        pk.ClearNickname();
        FixConsoleRegion(pk);
        pk.MetLevel = draft.Level;
        if (pk.Format >= 3)
            pk.RefreshAbility(0);
        return pk;
    }

    private static void ApplyExactly(SaveFile sav, PKM pk, Draft draft)
    {
        pk.CurrentLevel = draft.Level;
        if (pk.MetLevel > draft.Level)
            pk.MetLevel = draft.Level;

        if (pk.Format >= 3)
        {
            var nature = (Nature)draft.Nature;
            if (pk.Nature != nature)
            {
                if (pk.Format <= 4)
                    pk.SetPIDNature(nature);
                else
                    pk.Nature = nature;
            }
            if (pk.Format >= 8)
                pk.StatAlignment = nature;

            if (draft.Ability > 0 && pk.Ability != draft.Ability)
            {
                int index = AbilityIndexOf(pk, draft.Ability);
                if (index >= 0)
                    pk.SetAbilityIndex(index);
                else
                    pk.Ability = draft.Ability;
            }
        }

        if (pk.Format >= 2)
            pk.HeldItem = draft.HeldItem;
        if (draft.Moves.Length != 0)
            SetMoveList(pk, draft.Moves);

        if (pk.IsShiny != draft.Shiny)
            pk.SetIsShiny(draft.Shiny);
        SetIvList(pk, draft.Ivs);
        SetEvList(pk, draft.Evs);
        if (IsAboveMetLevel(pk))
            pk.EXP++;

        if (WantsNickname(pk, draft))
            pk.SetNickname(draft.Nickname.Length > pk.MaxStringLengthNickname ? draft.Nickname[..pk.MaxStringLengthNickname] : draft.Nickname);
        else
            pk.ClearNickname();

        Finish(pk);
    }

    // Modify: the creature as it is, with only the drafted differences applied.

    private static Draft DraftOfPokemon(SaveFile sav, PKM pk) => MakeDraft(
        sav, pk.Species, pk.Form, pk.IsNicknamed ? pk.Nickname ?? string.Empty : string.Empty, pk.CurrentLevel,
        pk.Format >= 3 ? (int)pk.Nature : 0,
        pk.Format >= 3 ? pk.Ability : 0,
        pk.Format >= 2 ? pk.HeldItem : 0,
        CurrentMoves(pk).Select(m => (int)m), IvList(pk), EvList(pk), pk.IsShiny);

    private static string? DraftOfSlot(SaveFile sav, int box, int slot)
    {
        if (!TryReadExistingSlot(sav, box, slot, out PKM? pk))
            return null;
        var draft = DraftOfPokemon(sav, pk);
        return WriteObject(w =>
        {
            w.WriteNumber("species", draft.Species);
            w.WriteNumber("form", draft.Form);
            w.WriteString("nickname", draft.Nickname);
            w.WriteNumber("level", draft.Level);
            w.WriteNumber("nature", draft.Nature);
            w.WriteNumber("ability", draft.Ability);
            w.WriteNumber("heldItem", draft.HeldItem);
            w.WriteStartArray("moves");
            foreach (ushort move in draft.Moves)
                w.WriteNumberValue(move);
            w.WriteEndArray();
            w.WriteStartArray("ivs");
            foreach (int iv in draft.Ivs)
                w.WriteNumberValue(iv);
            w.WriteEndArray();
            w.WriteStartArray("evs");
            foreach (int ev in draft.Evs)
                w.WriteNumberValue(ev);
            w.WriteEndArray();
            w.WriteBoolean("shiny", draft.Shiny);
        });
    }

    private static string? Modify(SaveFile sav, int box, int slot, Draft draft)
    {
        if (!TryReadExistingSlot(sav, box, slot, out PKM? original))
            return null;

        var source = SourceOf(box);
        var before = DraftOfPokemon(sav, original);
        PKM pk = original.Clone();
        bool statsChanged = false;
        bool changed = false;

        bool speciesChanged = draft.Species != before.Species || draft.Form != before.Form;
        bool levelChanged = draft.Level != before.Level;
        bool natureChanged = pk.Format >= 3 && draft.Nature != before.Nature;
        bool abilityChanged = pk.Format >= 3 && draft.Ability > 0 && draft.Ability != before.Ability;
        bool shinyChanged = draft.Shiny != before.Shiny;
        bool ivsChanged = !draft.Ivs.SequenceEqual(before.Ivs);
        bool evsChanged = !draft.Evs.SequenceEqual(before.Evs);
        bool movesChanged = !draft.Moves.SequenceEqual(before.Moves);
        bool itemChanged = pk.Format >= 2 && draft.HeldItem != before.HeldItem;
        bool nicknameChanged = !string.Equals(draft.Nickname, before.Nickname, StringComparison.Ordinal);

        byte oldGender = pk.Gender;
        int abilityIndex = pk.Format >= 3 ? pk.AbilityNumber >> 1 : 0;
        int oldLevel = pk.CurrentLevel;
        bool wasNicknamed = pk.IsNicknamed;

        if (speciesChanged)
        {
            pk.Species = draft.Species;
            pk.Form = draft.Form;
            var pi = pk.PersonalInfo;
            byte gender = pi.Genderless ? (byte)2 : pi.OnlyFemale ? (byte)1 : pi.OnlyMale ? (byte)0 : oldGender < 2 ? oldGender : pk.GetSaneGender();
            if (pk.Format >= 4)
                pk.Gender = gender;
            if (pk.Format >= 3 && abilityIndex < pi.AbilityCount)
                pk.RefreshAbility(abilityIndex);
            // The experience table belongs to the species; keep the level the creature had.
            if (!levelChanged && pk.CurrentLevel != oldLevel)
                pk.CurrentLevel = (byte)oldLevel;
            if (!wasNicknamed)
                pk.ClearNickname();
            statsChanged = changed = true;
        }

        if (levelChanged)
        {
            pk.CurrentLevel = draft.Level;
            // Exactly the level's threshold is what an editor leaves behind; PKHeX flags it as suspicious.
            if (IsAboveMetLevel(pk))
                pk.EXP++;
            statsChanged = changed = true;
        }

        if (ivsChanged)
        {
            SetIvList(pk, draft.Ivs);
            statsChanged = changed = true;
        }
        if (evsChanged)
        {
            SetEvList(pk, draft.Evs);
            statsChanged = changed = true;
        }

        if (movesChanged)
        {
            ApplyMoves(pk, draft.Moves);
            changed = true;
        }
        if (itemChanged)
        {
            pk.HeldItem = draft.HeldItem;
            changed = true;
        }

        if (nicknameChanged)
        {
            if (WantsNickname(pk, draft))
                pk.SetNickname(draft.Nickname.Length > pk.MaxStringLengthNickname ? draft.Nickname[..pk.MaxStringLengthNickname] : draft.Nickname);
            else
                pk.ClearNickname();
            changed = true;
        }

        if (natureChanged || abilityChanged || shinyChanged || speciesChanged)
        {
            ApplyPersonality(pk, draft, before, oldGender, natureChanged, abilityChanged, shinyChanged, speciesChanged);
            statsChanged |= natureChanged;
            changed = true;
        }

        if (changed)
        {
            if (statsChanged && pk.PartyStatsPresent)
            {
                int hp = pk.Stat_HPCurrent;
                pk.ResetPartyStats();
                pk.Stat_HPCurrent = Math.Min(hp, pk.Stat_HPMax);
            }
            pk.RefreshChecksum();
        }
        else
        {
            pk = original;
        }

        return DraftResult(sav, pk, source);
    }

    /// <summary>Changes only the moves that differ by position; the rest keep their PP and PP Ups.</summary>
    private static void ApplyMoves(PKM pk, ushort[] moves)
    {
        for (int i = 0; i < 4; i++)
        {
            ushort move = i < moves.Length ? moves[i] : (ushort)0;
            if (MoveAt(pk, i) == move)
                continue;
            pk.SetMove(i, move);
            switch (i)
            {
                case 0: pk.Move1_PPUps = 0; break;
                case 1: pk.Move2_PPUps = 0; break;
                case 2: pk.Move3_PPUps = 0; break;
                default: pk.Move4_PPUps = 0; break;
            }
            pk.HealPPIndex(i);
        }
        if (pk is ITechRecord record)
            record.SetRecordFlags(moves);
    }

    private static ushort MoveAt(PKM pk, int index) => index switch { 0 => pk.Move1, 1 => pk.Move2, 2 => pk.Move3, _ => pk.Move4 };

    /// <summary>
    /// Nature, ability, shininess and gender in the games that tie them to the PID (generations 3 to 5) or keep them apart.
    /// Whatever the draft did not touch is kept, so a nature change does not lose a shiny or flip the gender.
    /// </summary>
    private static void ApplyPersonality(
        PKM pk, Draft draft, Draft before, byte oldGender,
        bool natureChanged, bool abilityChanged, bool shinyChanged, bool speciesChanged)
    {
        var nature = natureChanged ? (Nature)draft.Nature : (Nature)before.Nature;
        bool shiny = shinyChanged ? draft.Shiny : before.Shiny;
        int abilityIndex = abilityChanged ? AbilityIndexOf(pk, draft.Ability) : -1;
        bool pidBound = pk.Format >= 3 && pk.Generation is >= 3 and <= 5;

        if (natureChanged)
        {
            if (pk.Format >= 3 && !pidBound)
                pk.Nature = nature;
            if (pk.Format >= 8)
                pk.StatAlignment = nature;
        }

        if (pidBound)
        {
            byte gender = oldGender;
            var pi = pk.PersonalInfo;
            if (pi.Genderless)
                gender = 2;
            else if (pi.OnlyFemale)
                gender = 1;
            else if (pi.OnlyMale)
                gender = 0;
            else if (gender > 1)
                gender = pk.GetSaneGender();

            bool genderBroken = speciesChanged && !PersonalInfo.IsSingleGender(pi.Gender) && EntityGender.GetFromPID(pk.Species, pk.PID) != gender;
            bool natureBroken = natureChanged && pk.Generation is 3 or 4 && pk.PID % 25 != (uint)nature;
            if (natureBroken || genderBroken || shinyChanged || abilityIndex is 0 or 1)
                RerollPid(pk, nature, gender, shiny, abilityIndex);
            if (pk.Format >= 4 && pk.Gender != gender)
                pk.Gender = gender;
            if (natureChanged && pk.Format >= 4 && pk.Nature != nature)
                pk.Nature = nature;
        }
        else if (shinyChanged && pk.IsShiny != shiny && pk.Format >= 2)
        {
            pk.SetIsShiny(shiny);
        }

        if (abilityChanged)
        {
            if (abilityIndex >= 0)
                pk.SetAbilityIndex(abilityIndex);
            else
                pk.Ability = draft.Ability;
        }
    }

    // GetRandomPID keeps the ability bit of the PID it is given, so the wanted bit goes in first.
    private static void RerollPid(PKM pk, Nature nature, byte gender, bool shiny, int abilityIndex)
    {
        uint old = pk.PID;
        if (abilityIndex is 0 or 1)
        {
            old = pk.Generation is 3 or 4
                ? (old & ~1u) | (uint)abilityIndex
                : (old & ~0x10000u) | ((uint)abilityIndex << 16);
        }

        var rnd = Util.Rand;
        for (int attempt = 0; attempt < 100_000; attempt++)
        {
            pk.PID = EntityPID.GetRandomPID(rnd, pk.Species, gender, pk.Version, nature, pk.Form, old);
            if (pk.IsShiny == shiny)
                break;
        }
        if (pk.Format >= 6)
            pk.EncryptionConstant = pk.PID;
    }

    // Legalize: keep only what stays legal; never return anything the analysis rejects.

    private static string? Legalize(SaveFile sav, Draft draft)
    {
        var clock = Stopwatch.StartNew();
        PKM? best = null;
        int bestScore = -1;
        int tried = 0;

        foreach (var moves in draft.Moves.Length != 0 ? new[] { draft.Moves, [] } : [[]])
        {
            foreach (var encounter in Encounters(sav, draft, moves))
            {
                if (clock.ElapsedMilliseconds > LegalizeBudgetMs)
                    break;
                tried++;
                for (int variant = 0; variant <= 3 && clock.ElapsedMilliseconds <= LegalizeBudgetMs; variant++)
                {
                    PKM? candidate;
                    try
                    {
                        candidate = Legalized(sav, draft, encounter, Criteria(sav, draft, variant));
                    }
                    catch (Exception)
                    {
                        continue;
                    }
                    if (candidate is null)
                        continue;

                    int score = Score(candidate, draft);
                    if (score > bestScore)
                    {
                        best = candidate;
                        bestScore = score;
                    }
                    break;
                }

                // A perfect match ends the search; a good one is not worth scanning hundreds of encounters.
                if (bestScore == MaxScore || (best is not null && (tried >= 24 || clock.ElapsedMilliseconds > LegalizeBudgetMs / 2)))
                    break;
            }
            if (bestScore == MaxScore || (best is not null && draft.Moves.Length != 0 && Score(best, draft) >= MaxScore - 4))
                break;
        }

        return best is null ? null : DraftResult(sav, best);
    }

    private const int MaxScore = 40;

    private static int Score(PKM pk, Draft draft)
    {
        int score = 0;
        if (pk.IsShiny == draft.Shiny)
            score += 8;
        score += draft.Moves.Length == 0 ? 12 : 12 * CurrentMoves(pk).Intersect(draft.Moves).Count() / draft.Moves.Length;
        if (pk.Format < 3 || pk.Nature == (Nature)draft.Nature)
            score += 4;
        if (pk.Format < 3 || draft.Ability <= 0 || pk.Ability == draft.Ability)
            score += 3;
        if (pk.CurrentLevel == draft.Level)
            score += 3;
        var ivs = IvList(pk);
        score += Enumerable.Range(0, 6).Count(i => ivs[i] == draft.Ivs[i]);
        if (EvList(pk).SequenceEqual(draft.Evs))
            score += 2;
        if (pk.Format < 2 || pk.HeldItem == draft.HeldItem)
            score += 1;
        if (!WantsNickname(pk, draft) || pk.Nickname == draft.Nickname)
            score += 1;
        return score;
    }

    private static PKM? Legalized(SaveFile sav, Draft draft, IEncounterable encounter, EncounterCriteria criteria)
    {
        PKM? generated = Generate(sav, draft, encounter, criteria);
        if (generated is null)
            return null;

        PKM? pk = MakeBase(sav, draft, generated);
        if (pk is null)
            return null;

        if (pk.Format >= 3 && pk.Nature != (Nature)draft.Nature)
        {
            pk = Accept(sav, pk, c =>
            {
                if (c.Format <= 4)
                    c.SetPIDNature((Nature)draft.Nature);
                else
                    c.Nature = (Nature)draft.Nature;
                if (c.Format >= 8)
                    c.StatAlignment = (Nature)draft.Nature;
            }) ?? pk;
        }

        if (pk.Format >= 3 && draft.Ability > 0 && pk.Ability != draft.Ability && AbilityIndexOf(pk, draft.Ability) is var index && index >= 0)
            pk = Accept(sav, pk, c => c.SetAbilityIndex(index)) ?? pk;

        if (draft.Moves.Length != 0)
        {
            var all = Accept(sav, pk, c => SetMoveList(c, draft.Moves));
            if (all is not null)
            {
                pk = all;
            }
            else
            {
                var kept = new List<ushort>();
                foreach (ushort move in draft.Moves)
                {
                    ushort[] attempt = kept.Append(move).ToArray();
                    ushort[] filled = attempt.Concat(CurrentMoves(pk).Except(attempt)).Take(4).ToArray();
                    var next = Accept(sav, pk, c => SetMoveList(c, filled));
                    if (next is not null)
                    {
                        kept.Add(move);
                        pk = next;
                    }
                }
            }
        }

        if (pk.Format >= 2 && pk.HeldItem != draft.HeldItem)
            pk = Accept(sav, pk, c => c.HeldItem = draft.HeldItem) ?? pk;

        if (!EvList(pk).SequenceEqual(draft.Evs) && (sav.Generation <= 2 || draft.Evs.Sum() <= 510))
            pk = Accept(sav, pk, c => SetEvList(c, draft.Evs)) ?? pk;

        if (!IvList(pk).SequenceEqual(draft.Ivs))
        {
            var all = Accept(sav, pk, c => SetIvList(c, draft.Ivs));
            if (all is not null)
            {
                pk = all;
            }
            else
            {
                for (int i = 0; i < 6; i++)
                {
                    int[] ivs = IvList(pk);
                    if (ivs[i] == draft.Ivs[i])
                        continue;
                    ivs[i] = draft.Ivs[i];
                    var next = Accept(sav, pk, c => SetIvList(c, ivs));
                    if (next is not null)
                        pk = next;
                }
            }
        }

        if (pk.IsShiny != draft.Shiny)
            pk = Accept(sav, pk, c => c.SetIsShiny(draft.Shiny)) ?? pk;

        if (WantsNickname(pk, draft))
            pk = Accept(sav, pk, c => c.SetNickname(draft.Nickname.Length > c.MaxStringLengthNickname ? draft.Nickname[..c.MaxStringLengthNickname] : draft.Nickname)) ?? pk;

        // A trained creature has some experience past the level threshold and at least one EV; PKHeX flags it otherwise.
        if (IsAboveMetLevel(pk))
        {
            pk = Accept(sav, pk, c => c.EXP++) ?? pk;
            if (sav.Generation >= 3 && EvList(pk).All(v => v == 0))
                pk = Accept(sav, pk, c => c.EV_SPE = 1) ?? pk;
        }

        // Sword/Shield expects the original trainer to remember something; this memory takes no argument.
        if (pk is PK8 { OriginalTrainerMemory: 0 })
        {
            pk = Accept(sav, pk, c =>
            {
                var memory = (PK8)c;
                memory.OriginalTrainerMemory = 8;
                memory.OriginalTrainerMemoryFeeling = 2;
                memory.OriginalTrainerMemoryIntensity = 2;
            }) ?? pk;
        }

        return pk;
    }

    private static bool IsAboveMetLevel(PKM pk) => pk.CurrentLevel < 100 && pk.CurrentLevel > pk.MetLevel;

    /// <summary>First valid version of the generated creature: at the drafted level if possible, with sensible moves.</summary>
    private static PKM? MakeBase(SaveFile sav, Draft draft, PKM generated)
    {
        int level = Math.Max(draft.Level, generated.CurrentLevel);
        var levels = level == generated.CurrentLevel ? new[] { level } : [level, generated.CurrentLevel];
        bool evolved = generated.Format >= 6 && string.IsNullOrEmpty(generated.HandlingTrainerName);

        foreach (int target in levels)
        {
            // Levelling up once is what level-up evolutions require.
            void Raise(PKM c) => c.CurrentLevel = (byte)target;

            var candidates = new List<Action<PKM>>
            {
                c => { Raise(c); SetMoveList(c, LevelUpMoves(sav, c)); },
                Raise,
            };
            if (target < 100)
                candidates.Add(c => { c.CurrentLevel = (byte)(target + 1); });

            foreach (var change in candidates)
            {
                if (Accept(sav, generated, change) is { } ok)
                    return ok;

                // Trade evolutions need a record of having been traded away and back.
                if (evolved && Accept(sav, generated, c => { change(c); MarkTraded(sav, c); }) is { } traded)
                    return traded;
            }
        }
        return null;
    }

    private static void MarkTraded(SaveFile sav, PKM pk)
    {
        pk.HandlingTrainerName = "SaveDex";
        pk.HandlingTrainerGender = 0;
        pk.HandlingTrainerFriendship = 70;
        pk.CurrentHandler = 0;
        if (pk is IHandlerLanguage handler)
            handler.HandlingTrainerLanguage = (byte)sav.Language;
        if (pk is IMemoryHT memory && pk.Context is EntityContext.Gen6 or EntityContext.Gen8)
        {
            // "Met and traveled with its trainer" memory, the neutral one PKHeX accepts for any trade.
            memory.HandlingTrainerMemory = 4;
            memory.HandlingTrainerMemoryFeeling = 5;
            memory.HandlingTrainerMemoryIntensity = 4;
            memory.HandlingTrainerMemoryVariable = 1;
        }
    }
}
