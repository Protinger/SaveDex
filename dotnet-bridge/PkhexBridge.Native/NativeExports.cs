using System.Runtime.InteropServices;

namespace SaveDex.PkhexBridge.Native;

/// <summary>
/// Raw JNI exports for <c>com.savedex.core.pkhexbridge.NativeBridge</c>.
/// None of these methods ever throw across the JNI boundary.
/// </summary>
public static class NativeExports
{
    [UnmanagedCallersOnly(EntryPoint = "Java_com_savedex_core_pkhexbridge_NativeBridge_inspectNative")]
    public static nint Inspect(nint env, nint thiz, nint jData)
    {
        try
        {
            byte[]? data = JniEnv.ReadByteArray(env, jData);
            if (data is null)
                return 0;

            string? json = PkhexLogic.Inspect(data);
            return json is null ? 0 : JniEnv.NewStringAscii(env, json);
        }
        catch
        {
            return 0;
        }
    }

    [UnmanagedCallersOnly(EntryPoint = "Java_com_savedex_core_pkhexbridge_NativeBridge_exportPokemonNative")]
    public static nint ExportPokemon(nint env, nint thiz, nint jData, int box, int slot)
    {
        try
        {
            byte[]? data = JniEnv.ReadByteArray(env, jData);
            if (data is null)
                return 0;

            string? json = PkhexLogic.ExportPokemon(data, box, slot);
            return json is null ? 0 : JniEnv.NewStringAscii(env, json);
        }
        catch
        {
            return 0;
        }
    }

    [UnmanagedCallersOnly(EntryPoint = "Java_com_savedex_core_pkhexbridge_NativeBridge_editNative")]
    public static nint Edit(nint env, nint thiz, nint jData, nint jOpsJson)
    {
        try
        {
            byte[]? data = JniEnv.ReadByteArray(env, jData);
            if (data is null)
                return SafeError(env, PkhexLogic.ErrUnrecognised, "Could not read save byte array.");

            string? opsJson = JniEnv.ReadString(env, jOpsJson);
            if (opsJson is null)
                return SafeError(env, PkhexLogic.ErrInternal, "Could not read edit operations JSON.");

            string json = PkhexLogic.Edit(data, opsJson);
            return JniEnv.NewStringAscii(env, json);
        }
        catch
        {
            return SafeError(env, PkhexLogic.ErrInternal, "Unexpected native error during save edit.");
        }
    }

    [UnmanagedCallersOnly(EntryPoint = "Java_com_savedex_core_pkhexbridge_NativeBridge_advancedNative")]
    public static nint Advanced(nint env, nint thiz, nint jData, nint jRequestJson)
    {
        try
        {
            byte[]? data = JniEnv.ReadByteArray(env, jData);
            string? request = JniEnv.ReadString(env, jRequestJson);
            if (data is null || request is null)
                return 0;

            string? json = PkhexLogic.Advanced(data, request);
            return json is null ? 0 : JniEnv.NewStringAscii(env, json);
        }
        catch
        {
            return 0;
        }
    }

    private static nint SafeError(nint env, string code, string message)
    {
        try
        {
            string json = $"{{\"ok\":false,\"error\":\"{code}\",\"message\":\"{message}\"}}";
            return JniEnv.NewStringAscii(env, json);
        }
        catch
        {
            return 0;
        }
    }
}
