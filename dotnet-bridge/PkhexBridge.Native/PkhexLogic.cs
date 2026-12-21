using System.Buffers;
using System.Text;
using System.Text.Encodings.Web;
using System.Text.Json;
using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

/// <summary>
/// Pure PKHeX.Core save inspection, export, and all-or-nothing editing logic.
/// No JNI dependencies so it can be unit-tested directly on desktop .NET.
/// All JSON output is pure ASCII (non-ASCII escaped as \uXXXX) and built with
/// Utf8JsonWriter / JsonDocument (no reflection, NativeAOT-safe).
/// </summary>
public static partial class PkhexLogic
{
    public const int MaxSaveSizeBytes = 32 * 1024 * 1024;
    public const int PartyBoxIndex = -1;
    public const int MaxPartySize = 6;

    // Error codes matching com.savedex.core.domain.EditResult.Failure.
    public const string ErrUnrecognised = "UNRECOGNISED";
    public const string ErrEmptySource = "EMPTY_SOURCE";
    public const string ErrOccupied = "OCCUPIED";
    public const string ErrOutOfRange = "OUT_OF_RANGE";
    public const string ErrLastInParty = "LAST_IN_PARTY";
    public const string ErrIncompatible = "INCOMPATIBLE";
    public const string ErrUnsupported = "UNSUPPORTED";
    public const string ErrIo = "IO";
    public const string ErrVerifyFailed = "VERIFY_FAILED";
    public const string ErrInternal = "INTERNAL";

    // PKHeX calls Trace.Fail on odd data, and the default listener would kill the Android process.
    private static readonly bool TraceSilenced = SilenceTrace();

    private static readonly GameStrings Spanish = LoadSpanish();

    private static readonly JsonWriterOptions AsciiJsonOptions = new()
    {
        Encoder = JavaScriptEncoder.Default,
        Indented = false,
    };

    private static bool SilenceTrace()
    {
        System.Diagnostics.Trace.Listeners.Clear();
        return true;
    }

    private static GameStrings LoadSpanish()
    {
        var es = GameInfo.GetStrings("es");
        GameInfo.Strings = es;
        return es;
    }

    /// <summary>
    /// Inspects a save buffer and returns pure ASCII JSON matching SaveContents,
    /// or null if the input is not a recognised save.
    /// </summary>
    public static string? Inspect(byte[]? data)
    {
        try
        {
            return InspectCore(data);
        }
        catch (Exception)
        {
            return null;
        }
    }

    private static string? InspectCore(byte[]? data)
    {
        if (!TryOpenSave(data, out SaveFile? sav))
            return null;

        var buffer = new ArrayBufferWriter<byte>(16 * 1024);
        using (var w = new Utf8JsonWriter(buffer, AsciiJsonOptions))
        {
            w.WriteStartObject();
            w.WriteString("gameCode", sav.Version.ToString());
            w.WriteString("gameName", SafeVersionName(sav.Version));
            w.WriteNumber("generation", sav.Generation);
            w.WriteString("format", GetFormatCode(sav.BlankPKM));
            w.WriteString("trainerName", sav.OT ?? string.Empty);
            w.WriteString("trainerId", FormatTrainerId(sav.TrainerIDDisplayFormat, sav.DisplayTID, sav.DisplaySID));
            w.WriteString("playTime", NormalizePlayTime(sav.PlayTimeString));
            w.WriteNumber("money", sav.Money);
            w.WriteNumber("seenCount", sav.HasPokeDex ? sav.SeenCount : 0);
            w.WriteNumber("caughtCount", sav.HasPokeDex ? sav.CaughtCount : 0);
            w.WriteString("dex", DexFlags(sav));

            var card = TrainerCard.Read(sav);
            w.WriteNumber("trainerGender", card.Gender);
            w.WriteStartArray("badges");
            foreach (bool badge in card.Badges)
                w.WriteBooleanValue(badge);
            w.WriteEndArray();
            if (card.Stars is { } stars && card.MaxStars is { } maxStars)
            {
                w.WriteNumber("stars", stars);
                w.WriteNumber("maxStars", maxStars);
            }
            else
            {
                w.WriteNull("stars");
                w.WriteNull("maxStars");
            }
            if (Places.Find(sav) is { } place)
            {
                w.WriteStartObject("place");
                w.WriteString("name", place.Name);
                w.WriteString("kind", place.Kind);
                w.WriteEndObject();
            }
            else
            {
                w.WriteNull("place");
            }

            w.WritePropertyName("party");
            w.WriteStartArray();
            if (sav.HasParty)
            {
                int partyCount = Math.Clamp(sav.PartyCount, 0, MaxPartySize);
                for (int i = 0; i < partyCount; i++)
                {
                    var pk = sav.GetPartySlotAtIndex(i);
                    if (pk.Species == 0)
                        continue;
                    WritePokemonInfo(w, pk, sav);
                }
            }
            w.WriteEndArray();

            w.WritePropertyName("boxes");
            w.WriteStartArray();
            if (sav.HasBox)
            {
                var boxNameReader = sav as IBoxDetailNameRead;
                int boxCount = sav.BoxCount;
                int slotCount = sav.BoxSlotCount;
                for (int box = 0; box < boxCount; box++)
                {
                    w.WriteStartObject();
                    w.WriteNumber("index", box);
                    string boxName = boxNameReader?.GetBoxName(box) ?? $"Caja {box + 1}";
                    w.WriteString("name", boxName);
                    w.WritePropertyName("slots");
                    w.WriteStartArray();
                    for (int slot = 0; slot < slotCount; slot++)
                    {
                        var pk = sav.GetBoxSlotAtIndex(box, slot);
                        if (pk.Species == 0)
                            w.WriteNullValue();
                        else
                            WritePokemonInfo(w, pk, sav);
                    }
                    w.WriteEndArray();
                    w.WriteEndObject();
                }
            }
            w.WriteEndArray();

            w.WriteEndObject();
        }

        return Encoding.ASCII.GetString(buffer.WrittenSpan);
    }

    /// <summary>
    /// The Pokédex of a save as one character per national species, 1..MaxSpeciesID:
    /// '0' unknown, '1' seen, '2' caught. Games without a Pokédex give all zeros.
    /// Read only: nothing here changes the save.
    /// </summary>
    public static string DexFlags(SaveFile sav)
    {
        int max = Math.Max(0, (int)sav.MaxSpeciesID);
        var flags = new char[max];
        for (int i = 0; i < max; i++)
            flags[i] = '0';
        if (!sav.HasPokeDex)
            return new string(flags);

        for (ushort species = 1; species <= max; species++)
        {
            try
            {
                if (sav.GetCaught(species))
                    flags[species - 1] = '2';
                else if (sav.GetSeen(species))
                    flags[species - 1] = '1';
            }
            catch (Exception)
            {
                // A species this game cannot index stays unknown.
            }
        }
        return new string(flags);
    }

    /// <summary>
    /// Exports a single creature from the given slot as pure ASCII JSON:
    /// {"pkm":"&lt;base64&gt;","format":"PK5","info":{PokemonInfo}}.
    /// Returns null if the save is unrecognised, the slot is out of range, or empty.
    /// </summary>
    public static string? ExportPokemon(byte[]? data, int box, int slot)
    {
        try
        {
            if (!TryOpenSave(data, out SaveFile? sav))
                return null;

            if (!TryReadExistingSlot(sav, box, slot, out PKM? pk))
                return null;

            var buffer = new ArrayBufferWriter<byte>(2048);
            using (var w = new Utf8JsonWriter(buffer, AsciiJsonOptions))
            {
                w.WriteStartObject();
                WriteExported(w, pk, sav);
                w.WriteEndObject();
            }

            return Encoding.ASCII.GetString(buffer.WrittenSpan);
        }
        catch (Exception)
        {
            return null;
        }
    }

    private static void WriteExported(Utf8JsonWriter w, PKM pk, SaveFile sav)
    {
        w.WriteString("pkm", System.Convert.ToBase64String(ToStoredBytes(pk)));
        w.WriteString("format", GetFormatCode(pk));
        w.WritePropertyName("info");
        WritePokemonInfo(w, pk, sav);
    }

    // Game Boy formats keep names outside the body, so they travel as a single-entry list.
    private static byte[] ToStoredBytes(PKM pk)
    {
        if (pk is PK1 pk1)
            return PokeList1.WrapSingle(pk1);
        if (pk is PK2 pk2)
            return PokeList2.WrapSingle(pk2);

        byte[] stored = new byte[pk.SIZE_STORED];
        pk.WriteDecryptedDataStored(stored);
        return stored;
    }

    /// <summary>
    /// Applies every edit op in order (all-or-nothing) on a copy of <paramref name="data"/>.
    /// Always returns pure ASCII JSON:
    /// {"ok":true,"save":"&lt;base64&gt;"} or {"ok":false,"error":"CODE","message":"..."}.
    /// </summary>
    public static string Edit(byte[]? data, string? opsJson)
    {
        try
        {
            return EditCore(data, opsJson);
        }
        catch (Exception)
        {
            return ErrorJson(ErrInternal, "Error inesperado al editar el guardado.");
        }
    }

    private static string EditCore(byte[]? data, string? opsJson)
    {
        if (data is null || data.Length == 0 || data.Length > MaxSaveSizeBytes)
            return ErrorJson(ErrUnrecognised, "El archivo no es un guardado reconocido.");

        int originalLength = data.Length;
        if (!TryOpenSave(data, out SaveFile? sav))
            return ErrorJson(ErrUnrecognised, "El archivo no es un guardado reconocido.");

        if (string.IsNullOrWhiteSpace(opsJson))
            return ErrorJson(ErrInternal, "La lista de cambios está vacía.");

        JsonDocument doc;
        try
        {
            doc = JsonDocument.Parse(opsJson);
        }
        catch (JsonException ex)
        {
            return ErrorJson(ErrInternal, $"Lista de cambios no válida: {ex.Message}");
        }

        using (doc)
        {
            if (doc.RootElement.ValueKind != JsonValueKind.Array)
                return ErrorJson(ErrInternal, "La lista de cambios no es válida.");

            int opIndex = 0;
            foreach (var elem in doc.RootElement.EnumerateArray())
            {
                if (elem.ValueKind != JsonValueKind.Object)
                    return ErrorJson(ErrInternal, $"El cambio {opIndex} no es válido.");

                if (!elem.TryGetProperty("op", out var opProp) || opProp.ValueKind != JsonValueKind.String)
                    return ErrorJson(ErrInternal, $"El cambio {opIndex} no indica la operación.");

                string op = opProp.GetString() ?? string.Empty;
                var error = op switch
                {
                    "move" => ApplyMove(sav, elem),
                    "clear" => ApplyClear(sav, elem),
                    "put" => ApplyPut(sav, elem),
                    "replace" => ApplyReplace(sav, elem),
                    "renameBox" => ApplyRenameBox(sav, elem),
                    _ => (Code: ErrUnsupported, Message: $"Operación no admitida: {op}."),
                };

                if (error.Code is not null)
                    return ErrorJson(error.Code, error.Message);

                opIndex++;
            }
        }

        byte[] output;
        try
        {
            output = sav.Write().ToArray();
        }
        catch (Exception ex)
        {
            return ErrorJson(ErrInternal, $"No se pudo generar el guardado: {ex.Message}");
        }

        if (output.Length != originalLength)
            return ErrorJson(ErrVerifyFailed, "El guardado generado no tiene el tamaño original.");

        if (!SaveUtil.TryGetSaveFile((byte[])output.Clone(), out SaveFile? reopened) || reopened is null || reopened.GetType() != sav.GetType())
            return ErrorJson(ErrVerifyFailed, "El guardado generado no se puede volver a leer.");

        var buffer = new ArrayBufferWriter<byte>(((output.Length + 2) / 3) * 4 + 64);
        using (var w = new Utf8JsonWriter(buffer, AsciiJsonOptions))
        {
            w.WriteStartObject();
            w.WriteBoolean("ok", true);
            w.WriteString("save", System.Convert.ToBase64String(output));
            w.WriteEndObject();
        }

        return Encoding.ASCII.GetString(buffer.WrittenSpan);
    }

    private static (string? Code, string Message) ApplyMove(SaveFile sav, JsonElement elem)
    {
        if (!TryParseSlotRef(elem, "from", out int fromBox, out int fromSlot))
            return (ErrInternal, "Hueco de origen no válido.");
        if (!TryParseSlotRef(elem, "to", out int toBox, out int toSlot))
            return (ErrInternal, "Hueco de destino no válido.");

        var fromCheck = ValidateSlotAccess(sav, fromBox, fromSlot, isSource: true);
        if (fromCheck.Code is not null)
            return fromCheck;

        var toCheck = ValidateSlotAccess(sav, toBox, toSlot, isSource: false);
        if (toCheck.Code is not null)
            return toCheck;
        if (fromBox == PartyBoxIndex && sav is SAV7b)
            return (ErrUnsupported, "El equipo de este juego no se puede modificar.");

        if (fromBox == toBox && fromSlot == toSlot)
        {
            var same = ReadSlotOrNull(sav, fromBox, fromSlot);
            return same is null
                ? (ErrEmptySource, "El hueco de origen está vacío.")
                : (null, string.Empty);
        }

        var src = ReadSlotOrNull(sav, fromBox, fromSlot);
        if (src is null)
            return (ErrEmptySource, "El hueco de origen está vacío.");

        bool fromParty = fromBox == PartyBoxIndex;
        bool toParty = toBox == PartyBoxIndex;

        if (fromParty && toParty)
        {
            // Keep party strictly contiguous: both slots must be within [0, PartyCount).
            if (toSlot >= sav.PartyCount)
                return (ErrOutOfRange, "Ese hueco del equipo no existe todavía.");

            var dst = sav.GetPartySlotAtIndex(toSlot);
            var srcClone = src.Clone();
            var dstClone = dst.Clone();
            sav.SetPartySlotAtIndex(srcClone, toSlot, EntityImportSettings.None);
            sav.SetPartySlotAtIndex(dstClone, fromSlot, EntityImportSettings.None);
            return (null, string.Empty);
        }

        if (!fromParty && !toParty)
        {
            var dst = ReadSlotOrNull(sav, toBox, toSlot);
            var srcClone = src.Clone();
            if (dst is null)
            {
                sav.SetBoxSlotAtIndex(srcClone, toBox, toSlot, EntityImportSettings.None);
                sav.SetBoxSlotAtIndex(sav.BlankPKM, fromBox, fromSlot, EntityImportSettings.None);
            }
            else
            {
                var dstClone = dst.Clone();
                sav.SetBoxSlotAtIndex(srcClone, toBox, toSlot, EntityImportSettings.None);
                sav.SetBoxSlotAtIndex(dstClone, fromBox, fromSlot, EntityImportSettings.None);
            }
            return (null, string.Empty);
        }

        if (!fromParty && toParty)
        {
            int partyCount = sav.PartyCount;
            if (toSlot > partyCount)
                return (ErrOutOfRange, "El equipo no puede tener huecos vacíos.");

            var srcForParty = src.Clone();
            srcForParty.ResetPartyStats();

            if (toSlot == partyCount)
            {
                // Append to party and clear box slot.
                sav.SetPartySlotAtIndex(srcForParty, toSlot, EntityImportSettings.None);
                sav.SetBoxSlotAtIndex(sav.BlankPKM, fromBox, fromSlot, EntityImportSettings.None);
            }
            else
            {
                // Swap box slot with existing party member.
                if (src.IsEgg && sav.IsPartyAllEggs(except: toSlot))
                    return (ErrLastInParty, "El equipo no puede quedarse sin ningún Pokémon que no sea un huevo.");

                var dst = sav.GetPartySlotAtIndex(toSlot).Clone();
                sav.SetBoxSlotAtIndex(dst, fromBox, fromSlot, EntityImportSettings.None);
                sav.SetPartySlotAtIndex(srcForParty, toSlot, EntityImportSettings.None);
            }
            return (null, string.Empty);
        }

        // fromParty && !toParty
        {
            var dst = ReadSlotOrNull(sav, toBox, toSlot);
            var srcClone = src.Clone();
            if (dst is null)
            {
                if (sav.IsPartyAllEggs(except: fromSlot))
                    return (ErrLastInParty, "El equipo no puede quedarse sin ningún Pokémon que no sea un huevo.");

                sav.SetBoxSlotAtIndex(srcClone, toBox, toSlot, EntityImportSettings.None);
                sav.DeletePartySlot(fromSlot);
            }
            else
            {
                if (dst.IsEgg && sav.IsPartyAllEggs(except: fromSlot))
                    return (ErrLastInParty, "El equipo no puede quedarse sin ningún Pokémon que no sea un huevo.");

                var dstForParty = dst.Clone();
                dstForParty.ResetPartyStats();
                sav.SetBoxSlotAtIndex(srcClone, toBox, toSlot, EntityImportSettings.None);
                sav.SetPartySlotAtIndex(dstForParty, fromSlot, EntityImportSettings.None);
            }
            return (null, string.Empty);
        }
    }

    private static (string? Code, string Message) ApplyClear(SaveFile sav, JsonElement elem)
    {
        if (!TryParseSlotRef(elem, "slot", out int box, out int slot))
            return (ErrInternal, "Hueco no válido.");

        var check = ValidateSlotAccess(sav, box, slot, isSource: true);
        if (check.Code is not null)
            return check;
        if (box == PartyBoxIndex && sav is SAV7b)
            return (ErrUnsupported, "El equipo de este juego no se puede modificar.");

        var existing = ReadSlotOrNull(sav, box, slot);
        if (existing is null)
            return (ErrEmptySource, "El hueco ya está vacío.");

        if (box == PartyBoxIndex)
        {
            if (sav.IsPartyAllEggs(except: slot))
                return (ErrLastInParty, "El equipo no puede quedarse sin ningún Pokémon que no sea un huevo.");

            sav.DeletePartySlot(slot);
        }
        else
        {
            sav.SetBoxSlotAtIndex(sav.BlankPKM, box, slot, EntityImportSettings.None);
        }

        return (null, string.Empty);
    }

    private static (string? Code, string Message) ApplyPut(SaveFile sav, JsonElement elem)
    {
        if (!TryParseSlotRef(elem, "to", out int toBox, out int toSlot))
            return (ErrInternal, "Hueco de destino no válido.");

        if (!elem.TryGetProperty("pkm", out var pkmProp) || pkmProp.ValueKind != JsonValueKind.String)
            return (ErrInternal, "Faltan los datos de la criatura.");

        if (!elem.TryGetProperty("format", out var fmtProp) || fmtProp.ValueKind != JsonValueKind.String)
            return (ErrInternal, "Falta el formato de la criatura.");

        var check = ValidateSlotAccess(sav, toBox, toSlot, isSource: false);
        if (check.Code is not null)
            return check;

        bool toParty = toBox == PartyBoxIndex;
        if (toParty)
        {
            if (toSlot < sav.PartyCount)
                return (ErrOccupied, "Ese hueco del equipo está ocupado.");
            if (toSlot > sav.PartyCount)
                return (ErrOutOfRange, "El equipo no puede tener huecos vacíos.");
        }
        else if (ReadSlotOrNull(sav, toBox, toSlot) is not null)
        {
            return (ErrOccupied, "El hueco de destino está ocupado.");
        }

        byte[] pkmBytes;
        try
        {
            pkmBytes = System.Convert.FromBase64String(pkmProp.GetString() ?? string.Empty);
        }
        catch (FormatException)
        {
            return (ErrInternal, "Los datos de la criatura están dañados.");
        }

        PKM? pk = ReadCreature(pkmBytes, fmtProp.GetString());
        if (pk is null || pk.Species == 0 || pk.Species > pk.MaxSpeciesID || !pk.ChecksumValid)
            return (ErrIncompatible, "Los datos de la criatura no se pueden leer.");

        bool gameBoyLanguageMismatch = sav.Generation <= 2 && pk.Format <= 2 && pk.Japanese != (sav.Language == (int)LanguageID.Japanese);
        if (gameBoyLanguageMismatch)
            return (ErrIncompatible, "No se puede pasar entre una edición japonesa y una internacional.");

        PKM toWrite = pk;
        bool isConversion = pk.GetType() != sav.PKMType;
        if (isConversion)
        {
            if (pk.IsEgg)
                return (ErrIncompatible, "Un huevo no se puede pasar a un juego de otro formato.");

            PKM? converted = Convert(sav, pk);
            if (converted is null)
                return (ErrIncompatible, $"No hay forma oficial de pasar un {GetFormatCode(pk)} a este juego ({GetFormatCode(sav.BlankPKM)}).");
            toWrite = converted;
        }

        if (toWrite.Species == 0 || toWrite.Species > sav.MaxSpeciesID || !sav.Personal.IsPresentInGame(toWrite.Species, toWrite.Form))
            return (ErrIncompatible, "Esa especie o forma no existe en el juego de destino.");

        // What a real transfer or trade would record about the handling trainer. The original trainer never changes.
        if (toWrite.Format >= 6 && !toWrite.IsEgg && toWrite is IHandlerUpdate handler
            && (isConversion || (!handler.BelongsTo(sav) && string.IsNullOrEmpty(toWrite.HandlingTrainerName))))
        {
            handler.UpdateHandler(sav);
            toWrite.RefreshChecksum();
        }

        var registerInPokedex = new EntityImportSettings(EntityImportOption.Disable, EntityImportOption.Enable, EntityImportOption.Disable);
        if (toParty)
        {
            var partyCopy = toWrite.Clone();
            partyCopy.ResetPartyStats();
            sav.SetPartySlotAtIndex(partyCopy, toSlot, registerInPokedex);
        }
        else
        {
            sav.SetBoxSlotAtIndex(toWrite, toBox, toSlot, registerInPokedex);
        }

        return (null, string.Empty);
    }

    private static (string? Code, string Message) ApplyReplace(SaveFile sav, JsonElement elem)
    {
        if (!TryParseSlotRef(elem, "at", out int box, out int slot))
            return (ErrInternal, "Hueco no válido.");
        if (!elem.TryGetProperty("pkm", out var pkmProp) || pkmProp.ValueKind != JsonValueKind.String)
            return (ErrInternal, "Faltan los datos de la criatura.");
        if (!elem.TryGetProperty("format", out var fmtProp) || fmtProp.ValueKind != JsonValueKind.String)
            return (ErrInternal, "Falta el formato de la criatura.");

        var check = ValidateSlotAccess(sav, box, slot, isSource: false);
        if (check.Code is not null)
            return check;

        var existing = ReadSlotOrNull(sav, box, slot);
        if (existing is null)
            return (ErrEmptySource, "El hueco está vacío; no hay nada que sustituir.");

        byte[] pkmBytes;
        try
        {
            pkmBytes = System.Convert.FromBase64String(pkmProp.GetString() ?? string.Empty);
        }
        catch (FormatException)
        {
            return (ErrInternal, "Los datos de la criatura están dañados.");
        }

        PKM? pk = ReadCreature(pkmBytes, fmtProp.GetString());
        if (pk is null || pk.GetType() != sav.PKMType)
            return (ErrIncompatible, "La criatura no es del formato de este guardado.");
        if (pk.Species == 0 || pk.Species > sav.MaxSpeciesID || !pk.ChecksumValid
            || !sav.Personal.IsPresentInGame(pk.Species, pk.Form))
            return (ErrIncompatible, "Esa especie o forma no existe en este juego.");

        var registerInPokedex = new EntityImportSettings(EntityImportOption.Disable, EntityImportOption.Enable, EntityImportOption.Disable);
        if (box == PartyBoxIndex)
        {
            if (pk.IsEgg && sav.IsPartyAllEggs(except: slot))
                return (ErrLastInParty, "El equipo no puede quedarse sin ningún Pokémon que no sea un huevo.");

            var partyCopy = pk.Clone();
            partyCopy.ResetPartyStats();
            if (existing.PartyStatsPresent && partyCopy.PartyStatsPresent)
            {
                partyCopy.Stat_HPCurrent = Math.Min(existing.Stat_HPCurrent, partyCopy.Stat_HPMax);
                partyCopy.Status_Condition = existing.Status_Condition;
            }
            sav.SetPartySlotAtIndex(partyCopy, slot, registerInPokedex);
        }
        else
        {
            sav.SetBoxSlotAtIndex(pk, box, slot, registerInPokedex);
        }

        return (null, string.Empty);
    }

    /// <summary>Official conversion into the save's format, or null when there is no transfer route.</summary>
    private static PKM? Convert(SaveFile sav, PKM pk)
    {
        // The converter stamps the receiving console and handling trainer from this cache.
        RecentTrainerCache.SetRecentTrainer(sav);
        PKM? converted = EntityConverter.ConvertToType(pk, sav.PKMType, out EntityConverterResult result);
        if (converted is null || result != EntityConverterResult.Success)
            return null;
        FixConsoleRegion(converted);
        converted.RefreshChecksum();
        return converted;
    }

    // Emulators often pair a console region with a country outside it, which no real 3DS can record.
    private static void FixConsoleRegion(PKM pk)
    {
        if (pk is not IRegionOrigin origin || Locale3DS.IsConsoleRegionCountryValid(origin.ConsoleRegion, origin.Country))
            return;
        for (byte region = 0; region <= 6; region++)
        {
            if (!Locale3DS.IsConsoleRegionCountryValid(region, origin.Country))
                continue;
            origin.ConsoleRegion = region;
            return;
        }
    }

    private static PKM? ReadCreature(byte[] data, string? format)
    {
        string code = (format ?? string.Empty).Trim().TrimStart('.').ToUpperInvariant();
        if (code == "PK1")
            return data.Length is 59 or 69 ? PokeList1.ReadFromSingle(data) : null;
        if (code == "PK2")
            return data.Length is 63 or 73 ? PokeList2.ReadFromSingle(data) : null;

        int[] lengths = code switch
        {
            "SK2" => [60],
            "PK3" => [80, 100],
            "CK3" => [312],
            "XK3" => [196],
            "PK4" or "PK5" => [136, 220, 236],
            "BK4" => [136, 236],
            "RK4" => [164],
            "PK6" or "PK7" => [232, 260],
            "PB7" => [260],
            "PK8" or "PB8" or "PK9" or "PA9" => [328, 344],
            "PA8" => [360, 376],
            _ => [],
        };
        if (Array.IndexOf(lengths, data.Length) < 0)
            return null;

        byte[] copy = (byte[])data.Clone();
        return code switch
        {
            "SK2" => new SK2(copy),
            "PK3" => new PK3(copy),
            "CK3" => new CK3(copy),
            "XK3" => new XK3(copy),
            "PK4" => new PK4(copy),
            "BK4" => new BK4(copy),
            "RK4" => new RK4(copy),
            "PK5" => new PK5(copy),
            "PK6" => new PK6(copy),
            "PK7" => new PK7(copy),
            "PB7" => new PB7(copy),
            "PK8" => new PK8(copy),
            "PB8" => new PB8(copy),
            "PK9" => new PK9(copy),
            "PA9" => new PA9(copy),
            "PA8" => new PA8(copy),
            _ => null,
        };
    }

    private static (string? Code, string Message) ApplyRenameBox(SaveFile sav, JsonElement elem)
    {
        if (!sav.HasBox || sav is not IBoxDetailName boxNames)
            return (ErrUnsupported, "Este juego no permite renombrar cajas.");

        if (!elem.TryGetProperty("box", out var boxProp) || boxProp.ValueKind != JsonValueKind.Number || !boxProp.TryGetInt32(out int box))
            return (ErrInternal, "Número de caja no válido.");

        if (!elem.TryGetProperty("name", out var nameProp) || nameProp.ValueKind != JsonValueKind.String)
            return (ErrInternal, "Nombre de caja no válido.");

        if (box < 0 || box >= sav.BoxCount)
            return (ErrOutOfRange, $"La caja {box + 1} no existe.");

        string name = nameProp.GetString() ?? string.Empty;
        boxNames.SetBoxName(box, name);
        return (null, string.Empty);
    }

    private static (string? Code, string Message) ValidateSlotAccess(SaveFile sav, int box, int slot, bool isSource)
    {
        if (box == PartyBoxIndex)
        {
            if (!sav.HasParty)
                return (ErrUnsupported, "Este guardado no tiene equipo.");
            // Let's Go keeps the party as pointers into the box list; editing it would corrupt those pointers.
            if (!isSource && sav is SAV7b)
                return (ErrUnsupported, "El equipo de este juego no se puede modificar.");
            if (slot < 0 || slot >= MaxPartySize)
                return (ErrOutOfRange, "Ese hueco del equipo no existe.");
            return (null, string.Empty);
        }

        if (!sav.HasBox)
            return (ErrUnsupported, "Este guardado no tiene cajas.");
        if (box < 0 || box >= sav.BoxCount || slot < 0 || slot >= sav.BoxSlotCount)
            return (ErrOutOfRange, "Ese hueco no existe.");
        if (sav.IsBoxSlotLocked(box, slot) || sav.IsBoxSlotOverwriteProtected(box, slot)
            || (sav is SAV7b && sav.GetBoxSlotFlags(box, slot) != StorageSlotSource.None))
            return (ErrUnsupported, "Ese hueco está bloqueado por el juego.");

        return (null, string.Empty);
    }

    internal static bool TryOpenSave(byte[]? data, out SaveFile sav)
    {
        sav = null!;
        if (data is null || data.Length == 0 || data.Length > MaxSaveSizeBytes)
            return false;

        byte[] copy = (byte[])data.Clone();
        if (!SaveUtil.TryGetSaveFile(copy, out SaveFile? parsed) || parsed is null)
            return false;

        // PKHeX 26.8.26 writes the game code over the saved clock while loading a HeartGold/SoulSilver save.
        if (parsed is SAV4HGSS)
            data.CopyTo(copy, 0);

        sav = parsed;
        return true;
    }

    private static bool TryReadExistingSlot(SaveFile sav, int box, int slot, out PKM pk)
    {
        pk = null!;
        if (ValidateSlotAccess(sav, box, slot, isSource: true).Code is not null)
            return false;

        var existing = ReadSlotOrNull(sav, box, slot);
        if (existing is null)
            return false;

        pk = existing;
        return true;
    }

    private static PKM? ReadSlotOrNull(SaveFile sav, int box, int slot)
    {
        if (box == PartyBoxIndex)
        {
            if (slot < 0 || slot >= sav.PartyCount)
                return null;
            var pk = sav.GetPartySlotAtIndex(slot);
            return pk.Species == 0 ? null : pk;
        }
        else
        {
            var pk = sav.GetBoxSlotAtIndex(box, slot);
            return pk.Species == 0 ? null : pk;
        }
    }

    private static bool TryParseSlotRef(JsonElement parent, string propName, out int box, out int slot)
    {
        box = 0;
        slot = 0;
        if (!parent.TryGetProperty(propName, out var obj) || obj.ValueKind != JsonValueKind.Object)
            return false;
        if (!obj.TryGetProperty("box", out var boxProp) || boxProp.ValueKind != JsonValueKind.Number || !boxProp.TryGetInt32(out box))
            return false;
        if (!obj.TryGetProperty("slot", out var slotProp) || slotProp.ValueKind != JsonValueKind.Number || !slotProp.TryGetInt32(out slot))
            return false;
        return true;
    }

    private static void WritePokemonInfo(Utf8JsonWriter w, PKM pk, SaveFile sav)
    {
        var items = Spanish.GetItemStrings(pk.Context, sav.Version);
        string speciesName = SafeLookup(Spanish.Species, pk.Species, $"#{pk.Species}");
        string nickname = string.IsNullOrEmpty(pk.Nickname) ? speciesName : pk.Nickname;

        var pi = pk.PersonalInfo;
        string type1 = SafeLookup(Spanish.Types, pi.Type1, string.Empty);
        string type2 = pi.Type2 != pi.Type1 ? SafeLookup(Spanish.Types, pi.Type2, string.Empty) : string.Empty;

        // Natures and abilities do not exist before the third generation.
        string nature = pk.Format >= 3 ? SafeLookup(Spanish.Natures, (int)pk.Nature, string.Empty) : string.Empty;
        string ability = pk.Ability > 0 ? SafeLookup(Spanish.Ability, pk.Ability, string.Empty) : string.Empty;
        string heldItem = pk.HeldItem > 0 ? SafeLookup(items, pk.HeldItem, string.Empty, Spanish.Item) : string.Empty;

        string metLocation = string.Empty;
        if (pk.IsEgg && pk.EggLocation != 0)
            metLocation = Spanish.GetLocationName(true, pk.EggLocation, pk.Format, pk.Generation, pk.Version) ?? string.Empty;
        else if (pk.MetLocation != 0)
            metLocation = Spanish.GetLocationName(false, pk.MetLocation, pk.Format, pk.Generation, pk.Version) ?? string.Empty;

        w.WriteStartObject();
        w.WriteNumber("species", pk.Species);
        w.WriteNumber("form", pk.Form);
        w.WriteString("speciesName", speciesName);
        w.WriteString("nickname", nickname);
        w.WriteNumber("level", pk.CurrentLevel);
        w.WriteBoolean("shiny", pk.IsShiny);
        w.WriteBoolean("egg", pk.IsEgg);
        w.WriteNumber("gender", pk.Gender);

        w.WritePropertyName("types");
        w.WriteStartArray();
        if (!string.IsNullOrEmpty(type1)) w.WriteStringValue(type1);
        if (!string.IsNullOrEmpty(type2)) w.WriteStringValue(type2);
        w.WriteEndArray();

        w.WriteString("nature", nature);
        w.WriteString("ability", ability);
        w.WriteString("heldItem", heldItem);
        w.WriteString("originalTrainer", pk.OriginalTrainerName ?? string.Empty);
        w.WriteString("trainerId", FormatTrainerId(pk.TrainerIDDisplayFormat, pk.DisplayTID, pk.DisplaySID));

        w.WritePropertyName("moves");
        w.WriteStartArray();
        WriteMoveIfPresent(w, pk.Move1);
        WriteMoveIfPresent(w, pk.Move2);
        WriteMoveIfPresent(w, pk.Move3);
        WriteMoveIfPresent(w, pk.Move4);
        w.WriteEndArray();

        // PKHeX order is [HP, ATK, DEF, SPE, SPA, SPD].
        // Domain contract (Pokemon.kt) order is [HP, ATK, DEF, SPA, SPD, SPE].
        w.WritePropertyName("stats");
        w.WriteStartArray();
        if (pk.PartyStatsPresent)
        {
            w.WriteNumberValue(pk.Stat_HPMax);
            w.WriteNumberValue(pk.Stat_ATK);
            w.WriteNumberValue(pk.Stat_DEF);
            w.WriteNumberValue(pk.Stat_SPA);
            w.WriteNumberValue(pk.Stat_SPD);
            w.WriteNumberValue(pk.Stat_SPE);
        }
        else
        {
            var s = pk.GetStats(pi);
            w.WriteNumberValue(s[0]);
            w.WriteNumberValue(s[1]);
            w.WriteNumberValue(s[2]);
            w.WriteNumberValue(s[4]);
            w.WriteNumberValue(s[5]);
            w.WriteNumberValue(s[3]);
        }
        w.WriteEndArray();

        Span<int> ivs = stackalloc int[6];
        pk.GetIVs(ivs);
        w.WritePropertyName("ivs");
        w.WriteStartArray();
        w.WriteNumberValue(ivs[0]);
        w.WriteNumberValue(ivs[1]);
        w.WriteNumberValue(ivs[2]);
        w.WriteNumberValue(ivs[4]);
        w.WriteNumberValue(ivs[5]);
        w.WriteNumberValue(ivs[3]);
        w.WriteEndArray();

        Span<int> evs = stackalloc int[6];
        pk.GetEVs(evs);
        w.WritePropertyName("evs");
        w.WriteStartArray();
        w.WriteNumberValue(evs[0]);
        w.WriteNumberValue(evs[1]);
        w.WriteNumberValue(evs[2]);
        w.WriteNumberValue(evs[4]);
        w.WriteNumberValue(evs[5]);
        w.WriteNumberValue(evs[3]);
        w.WriteEndArray();

        w.WriteNumber("friendship", pk.CurrentFriendship);
        w.WriteString("metLocation", metLocation);
        w.WriteNumber("metLevel", pk.MetLevel);
        w.WriteEndObject();
    }

    private static void WriteMoveIfPresent(Utf8JsonWriter w, ushort moveId)
    {
        if (moveId == 0)
            return;
        string name = SafeLookup(Spanish.Move, moveId, $"#{moveId}");
        if (!string.IsNullOrEmpty(name))
            w.WriteStringValue(name);
    }

    private static string SafeLookup(IReadOnlyList<string> table, int index, string fallback, IReadOnlyList<string>? general = null)
    {
        string? name = (uint)index < (uint)table.Count ? table[index] : null;
        if (string.IsNullOrWhiteSpace(name) && general is not null && (uint)index < (uint)general.Count)
            name = general[index];
        return string.IsNullOrWhiteSpace(name) ? fallback : name;
    }

    private static string SafeVersionName(GameVersion version)
    {
        try
        {
            string name = GameInfo.GetVersionName(version);
            return string.IsNullOrEmpty(name) ? version.ToString() : name;
        }
        catch
        {
            return version.ToString();
        }
    }

    private static string GetFormatCode(PKM pk)
    {
        string ext = pk.Extension.TrimStart('.');
        return string.IsNullOrEmpty(ext) ? $"PK{pk.Format}" : ext.ToUpperInvariant();
    }

    private static string FormatTrainerId(TrainerIDFormat format, uint displayTid, uint displaySid) =>
        format switch
        {
            TrainerIDFormat.SixDigit => displayTid.ToString("D6"),
            TrainerIDFormat.SixteenBit or TrainerIDFormat.SixteenBitSingle => displayTid.ToString("D5"),
            _ => displayTid.ToString(),
        };

    private static string NormalizePlayTime(string? playTime)
    {
        if (string.IsNullOrEmpty(playTime))
            return "0:00";
        return playTime.Replace('\u02D0', ':');
    }

    private static string ErrorJson(string code, string message)
    {
        var buffer = new ArrayBufferWriter<byte>(256);
        using (var w = new Utf8JsonWriter(buffer, AsciiJsonOptions))
        {
            w.WriteStartObject();
            w.WriteBoolean("ok", false);
            w.WriteString("error", code);
            w.WriteString("message", message);
            w.WriteEndObject();
        }
        return Encoding.ASCII.GetString(buffer.WrittenSpan);
    }
}
