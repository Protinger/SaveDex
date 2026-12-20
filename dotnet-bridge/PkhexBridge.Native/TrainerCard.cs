using System.Buffers.Binary;
using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

/// <summary>Gender: 0 male, 1 female, -1 no choice in that game. Badges in game order. Stars null when the card has none.</summary>
internal readonly record struct TrainerCard(int Gender, bool[] Badges, int? Stars, int? MaxStars)
{
    /// <summary>Never throws; an unreadable field takes its empty value. Never mutates the save.</summary>
    public static TrainerCard Read(SaveFile sav)
    {
        var gender = -1;
        bool[] badges = [];
        int? stars = null;
        int? maxStars = null;
        try { gender = ReadGender(sav); } catch (Exception) { gender = -1; }
        try { badges = ReadBadges(sav); } catch (Exception) { badges = []; }
        try
        {
            var s = ReadStars(sav);
            if (s is { } v)
            {
                stars = v.Stars;
                maxStars = v.Max;
            }
        }
        catch (Exception)
        {
            stars = null;
            maxStars = null;
        }
        return new TrainerCard(gender, badges, stars, maxStars);
    }

    private static int ReadGender(SaveFile sav)
    {
        // RBY have no gender; Gold/Silver neither (the SAV2 getter returns 0 for them).
        if (sav is SAV1 || sav is SAV_STADIUM)
            return -1;
        if (sav is SAV2 s2)
            return s2.Version == GameVersion.C && s2.Gender is 0 or 1 ? s2.Gender : -1;
        if (sav.Generation < 3)
            return -1;
        return sav.Gender is 0 or 1 ? sav.Gender : -1;
    }

    /// <summary>Bit i of the mask is badge i (gym order in every classic game).</summary>
    private static bool[] FromMask(int mask, int count, int shift = 0)
    {
        var r = new bool[count];
        for (int i = 0; i < count; i++)
            r[i] = ((mask >> (shift + i)) & 1) != 0;
        return r;
    }

    private static bool[] ReadBadges(SaveFile sav)
    {
        switch (sav)
        {
            case SAV1 s1:
                return FromMask(s1.Badges, 8);
            case SAV2 s2:
                // Low byte Johto (Zephyr..Rising), high byte Kanto (Boulder..Earth).
                return FromMask(s2.Badges, 16);
            case SAV3 s3:
                return FromMask(s3.Badges, 8);
            case SAV4HGSS hg:
                // johtoBadges at +0x1A, kantoBadges at +0x1F in the profile (pret/pokeheartgold PlayerProfile).
                return [.. FromMask(hg.Badges, 8), .. FromMask(hg.Badges16, 8)];
            case SAV4 s4:
                return FromMask(s4.Badges, 8);
            case SAV5 s5:
                return FromMask(s5.Misc.Badges, 8);
            case SAV6 s6:
                return FromMask(s6.Badges, 8);
            case SAV7 s7:
                // No badges; the trainer passport stamps (Stamp7 order) take their place.
                return FromMask((int)s7.Misc.Stamps, 15);
            case SAV7b gg:
                // System flags 12..19 (FSYS_GYM_CLEAR_*): Brock, Misty, Surge, Erika, Koga, Sabrina, Blaine, Giovanni.
                return Flags(8, i => gg.EventWork.GetFlag(EventVarType.System, 12 + i));
            case SAV8SWSH sw:
                return FromMask(sw.Badges, 8);
            case SAV8BS bs:
                // System flags 124..131 are the badge ids in gym order (Roark..Volkner).
                return Flags(8, i => bs.FlagWork.GetSystemFlag(124 + i));
            default:
                // PLA, ZA: no badges. SV: the WEVT_*_CLEAR blocks are not exposed by PKHeX and no save was available to
                // check their type and meaning, so they are not read.
                return [];
        }
    }

    private static bool[] Flags(int count, Func<int, bool> get)
    {
        var r = new bool[count];
        for (int i = 0; i < count; i++)
            r[i] = get(i);
        return r;
    }

    private readonly record struct StarInfo(int Stars, int Max);

    /*
     * Trainer-card stars. Only the games whose card really has them and whose rule can be read from the save:
     *   Ruby/Sapphire  (pret/pokeruby trainer_card.c): Hall of Fame, all 200 Hoenn species caught,
     *                  best Battle Tower streak > 49, 5 museum paintings.
     *   Emerald        (pret/pokeemerald CountPlayerTrainerStars): Hall of Fame, all Hoenn caught, 5 museum paintings,
     *                  all 14 Frontier symbols.
     *   FireRed/LeafGreen (pret/pokefirered TrainerCard_GenerateCardForLinkPlayer): Hall of Fame, Kanto dex without Mew,
     *                  all species without Mew/Lugia/Ho-Oh/Celebi/Jirachi/Deoxys, 200 berries picked and 200 jumps.
     * DPPt (pret/pokediamond GetTrainerCardLevel, pret/pokeplatinum TrainerCase_CalculateTrainerCardLevel), 5 points:
     *                  game cleared (flag 2404), National Dex complete (all but 11 mythicals), any Battle Tower record
     *                  streak >= 100, any contest master flag (2408-2412), Underground platinum base flag
     *                  (50+ captured flags).
     * HGSS (pret/pokeheartgold asm/unk_02068FC8.s sub_020691E8), 5 points: game cleared (2404), National Dex complete
     *                  (all but 9 mythicals), any Frontier Tower record streak >= 100, flag 241 (Pokeathlon records),
     *                  flag 388 (shiny crown).
     * Gen 5 to 9: no verified star rule, null.
     */
    private static StarInfo? ReadStars(SaveFile sav)
    {
        switch (sav)
        {
            case SAV3RS rs:
            {
                var n = 0;
                if (HofEntered(rs)) n++;
                if (HoennComplete(rs)) n++;
                if (rs.SmallBuffer.Length >= 0x574 && BinaryPrimitives.ReadUInt16LittleEndian(rs.Small[0x572..]) > 49) n++;
                if (Paintings(rs) >= 5) n++;
                return new StarInfo(n, 4);
            }
            case SAV3E e:
            {
                var n = 0;
                if (e.GetRecord((int)RecID3Emerald.ENTERED_HOF) != 0) n++;
                if (HoennComplete(e)) n++;
                if (Paintings(e) >= 5) n++;
                if (AllFrontierSymbols(e)) n++;
                return new StarInfo(n, 4);
            }
            case SAV3FRLG fr:
            {
                var n = 0;
                if (HofEntered(fr)) n++;
                if (AllKantoWithoutMew(fr)) n++;
                if (AllSpeciesForCard(fr)) n++;
                if (fr.Small.Length >= 0xB16 && BinaryPrimitives.ReadUInt16LittleEndian(fr.Small[0xB14..]) >= 200
                    && BinaryPrimitives.ReadUInt16LittleEndian(fr.Small[0xB00..]) >= 200) n++;
                return new StarInfo(n, 4);
            }
            case SAV4DP dp:
            {
                var n = Gen4Common(dp) + (DpTowerStreak(dp) ? 1 : 0) + (dp.UG_FlagsCaptured >= 50 ? 1 : 0);
                return new StarInfo(n, 5);
            }
            case SAV4Pt pt:
            {
                var n = Gen4Common(pt) + (FrontierStreak(pt, PtFrontier) ? 1 : 0) + (pt.UG_FlagsCaptured >= 50 ? 1 : 0);
                return new StarInfo(n, 5);
            }
            case SAV4HGSS hg:
            {
                var n = (hg.GetEventFlag(2404) ? 1 : 0) + (DexComplete4(hg, HgssMythicals) ? 1 : 0)
                    + (FrontierStreak(hg, HgssFrontier) ? 1 : 0) + (hg.GetEventFlag(241) ? 1 : 0) + (hg.GetEventFlag(388) ? 1 : 0);
                return new StarInfo(n, 5);
            }
            default:
                return null;
        }
    }

    // Offsets in the General block: the Frontier save entry follows the Chatot entry (0x3EC bytes: BOOL + 1000 audio).
    private const int PtFrontier = 0x64EC + 0x3EC;
    private const int HgssFrontier = 0x4E74 + 0x3EC;
    // Diamond/Pearl game stats u16 area (stats ids 44+) starts 0xB0 into the records block at 0x5F08.
    private const int DpStats16 = 0x5F08 + 0xB0;

    private static readonly ushort[] DppMythicals = [151, 249, 250, 251, 385, 386, 489, 490, 491, 492, 493];
    private static readonly ushort[] HgssMythicals = [151, 251, 385, 386, 489, 490, 491, 492, 493];

    /// <summary>Game cleared, National Dex complete, any contest master.</summary>
    private static int Gen4Common(SAV4 sav)
    {
        var n = 0;
        if (sav.GetEventFlag(2404)) n++;
        if (DexComplete4(sav, DppMythicals)) n++;
        for (int f = 2408; f <= 2412; f++)
        {
            if (sav.GetEventFlag(f)) { n++; break; }
        }
        return n;
    }

    private static bool DexComplete4(SAV4 sav, ushort[] excluded)
    {
        for (ushort s = 1; s <= 493; s++)
        {
            if (Array.IndexOf(excluded, s) < 0 && !sav.GetCaught(s))
                return false;
        }
        return true;
    }

    // Frontier stats u16 array: tower record streak single/double/multi/link multi/wifi are stat ids 0, 2, 4, 6, 8.
    private static bool FrontierStreak(SAV4 sav, int baseOffset)
    {
        var g = sav.General;
        for (int id = 0; id <= 8; id += 2)
        {
            if (BinaryPrimitives.ReadUInt16LittleEndian(g[(baseOffset + (id * 2))..]) >= 100)
                return true;
        }
        return false;
    }

    // Diamond/Pearl: game stats 0x35, 0x37, 0x39, 0x3B, 0x3D (u16 area index id - 44).
    private static bool DpTowerStreak(SAV4DP sav)
    {
        var g = sav.General;
        for (int id = 0x35; id <= 0x3D; id += 2)
        {
            if (BinaryPrimitives.ReadUInt16LittleEndian(g[(DpStats16 + ((id - 44) * 2))..]) >= 100)
                return true;
        }
        return false;
    }

    // GAME_STAT_ENTERED_HOF = 10 and GAME_STAT_FIRST_HOF_PLAY_TIME = 1 in all three gen 3 stat lists.
    private static bool HofEntered(SAV3 sav) => sav.GetRecord(10) != 0 && sav.GetRecord(1) != 0;

    private static bool HoennComplete(SAV3 sav)
    {
        foreach (var species in HoennDex)
        {
            if (!sav.GetCaught(species))
                return false;
        }
        return true;
    }

    private static int Paintings(SAV3 sav)
    {
        if (sav.LargeBlock is not ISaveBlock3LargeHoenn h)
            return 0;
        var count = 0;
        for (int i = 0; i < 5; i++)
        {
            if (h.GetPainting(i, sav.Japanese).Species != 0)
                count++;
        }
        return count;
    }

    private static bool AllFrontierSymbols(SAV3E sav)
    {
        // Flags 2244..2257: silver/gold symbol of each of the 7 facilities.
        for (int f = 2244; f <= 2257; f++)
        {
            if (!sav.GetEventFlag(f))
                return false;
        }
        return true;
    }

    private static bool AllKantoWithoutMew(SAV3 sav)
    {
        for (ushort s = 1; s <= 150; s++)
        {
            if (!sav.GetCaught(s))
                return false;
        }
        return true;
    }

    // HasAllMons: 1..150, 152..248 (no Lugia/Ho-Oh/Celebi), 252..384 (no Jirachi/Deoxys).
    private static bool AllSpeciesForCard(SAV3 sav)
    {
        if (!AllKantoWithoutMew(sav))
            return false;
        for (ushort s = 152; s <= 248; s++)
        {
            if (!sav.GetCaught(s))
                return false;
        }
        for (ushort s = 252; s <= 384; s++)
        {
            if (!sav.GetCaught(s))
                return false;
        }
        return true;
    }

    // National numbers of Hoenn dex entries 1..200 (Jirachi and Deoxys excluded, as the game's check does).
    private static readonly ushort[] HoennDex =
    [
        252, 253, 254, 255, 256, 257, 258, 259, 260, 261, 262, 263, 264, 265, 266, 267, 268, 269, 270, 271, 272, 273, 274,
        275, 276, 277, 278, 279, 280, 281, 282, 283, 284, 285, 286, 287, 288, 289, 63, 64, 65, 290, 291, 292, 293, 294, 295,
        296, 297, 118, 119, 129, 130, 298, 183, 184, 74, 75, 76, 299, 300, 301, 41, 42, 169, 72, 73, 302, 303, 304, 305,
        306, 66, 67, 68, 307, 308, 309, 310, 311, 312, 81, 82, 100, 101, 313, 314, 43, 44, 45, 182, 84, 85, 315, 316, 317,
        318, 319, 320, 321, 322, 323, 218, 219, 324, 88, 89, 109, 110, 325, 326, 27, 28, 327, 227, 328, 329, 330, 331,
        332, 333, 334, 335, 336, 337, 338, 339, 340, 341, 342, 343, 344, 345, 346, 347, 348, 174, 39, 40, 349, 350, 351,
        120, 121, 352, 353, 354, 355, 356, 357, 358, 359, 37, 38, 172, 25, 26, 54, 55, 360, 202, 177, 178, 203, 231, 232,
        127, 214, 111, 112, 361, 362, 363, 364, 365, 366, 367, 368, 369, 222, 170, 171, 370, 116, 117, 230, 371, 372, 373,
        374, 375, 376, 377, 378, 379, 380, 381, 382, 383, 384,
    ];
}
