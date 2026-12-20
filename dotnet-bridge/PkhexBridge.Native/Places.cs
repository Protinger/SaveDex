using PKHeX.Core;

namespace SaveDex.PkhexBridge.Native;

/// <summary>Where a game was saved. Kind is a name of the Kotlin enum PlaceKind.</summary>
internal readonly record struct Place(string Name, string Kind);

internal static partial class Places
{
    /// <summary>Null when the map is unknown. Never throws.</summary>
    public static Place? Find(SaveFile sav)
    {
        try
        {
            return sav.Generation <= 5 ? FindOld(sav) : FindNew(sav);
        }
        catch (Exception)
        {
            return null;
        }
    }
}
