namespace SaveDex.PkhexBridge.Native;

/// <summary>
/// Minimal hand-rolled JNI interop. Every vtable index below was computed by
/// parsing the real <c>jni.h</c> shipped in Android NDK 27.3.13750724
/// (<c>toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/include/jni.h</c>,
/// <c>struct JNINativeInterface</c>, 233 total slots including the 4 leading
/// <c>reserved0..3</c>):
/// <list type="bullet">
///   <item><c>ExceptionClear</c> = 17</item>
///   <item><c>GetStringLength</c> = 164</item>
///   <item><c>GetStringChars</c> = 165</item>
///   <item><c>ReleaseStringChars</c> = 166</item>
///   <item><c>NewStringUTF</c> = 167</item>
///   <item><c>GetArrayLength</c> = 171</item>
///   <item><c>GetByteArrayRegion</c> = 200</item>
///   <item><c>ExceptionCheck</c> = 228</item>
/// </list>
/// </summary>
internal static unsafe class JniEnv
{
    public const int MaxSafeByteArrayLength = 32 * 1024 * 1024;

    private static IntPtr GetFunction(nint env, int vtableIndex)
    {
        IntPtr functions = *(IntPtr*)env;
        return ((IntPtr*)functions)[vtableIndex];
    }

    public static int GetArrayLength(nint env, nint array)
    {
        var fn = (delegate* unmanaged<nint, nint, int>)GetFunction(env, 171);
        return fn(env, array);
    }

    public static void GetByteArrayRegion(nint env, nint array, int start, int length, byte* buffer)
    {
        var fn = (delegate* unmanaged<nint, nint, int, int, byte*, void>)GetFunction(env, 200);
        fn(env, array, start, length, buffer);
    }

    public static int GetStringLength(nint env, nint jstr)
    {
        var fn = (delegate* unmanaged<nint, nint, int>)GetFunction(env, 164);
        return fn(env, jstr);
    }

    public static char* GetStringChars(nint env, nint jstr, byte* isCopy)
    {
        var fn = (delegate* unmanaged<nint, nint, byte*, char*>)GetFunction(env, 165);
        return fn(env, jstr, isCopy);
    }

    public static void ReleaseStringChars(nint env, nint jstr, char* chars)
    {
        var fn = (delegate* unmanaged<nint, nint, char*, void>)GetFunction(env, 166);
        fn(env, jstr, chars);
    }

    public static nint NewStringUtf(nint env, byte* utf8NullTerminated)
    {
        var fn = (delegate* unmanaged<nint, byte*, nint>)GetFunction(env, 167);
        return fn(env, utf8NullTerminated);
    }

    public static bool ExceptionCheck(nint env)
    {
        var fn = (delegate* unmanaged<nint, byte>)GetFunction(env, 228);
        return fn(env) != 0;
    }

    public static void ExceptionClear(nint env)
    {
        var fn = (delegate* unmanaged<nint, void>)GetFunction(env, 17);
        fn(env);
    }

    /// <summary>
    /// Reads a Java <c>byte[]</c> into a managed array. Returns null if the
    /// handle is null, empty-negative, or exceeds <paramref name="maxLength"/>.
    /// </summary>
    public static byte[]? ReadByteArray(nint env, nint array, int maxLength = MaxSafeByteArrayLength)
    {
        if (env == 0 || array == 0)
            return null;

        int length = GetArrayLength(env, array);
        if (length < 0 || length > maxLength)
            return null;

        if (length == 0)
            return [];

        byte[] data = new byte[length];
        fixed (byte* buffer = data)
        {
            GetByteArrayRegion(env, array, 0, length, buffer);
        }

        if (ExceptionCheck(env))
        {
            ExceptionClear(env);
            return null;
        }

        return data;
    }

    /// <summary>
    /// Reads a Java <c>String</c> as UTF-16 directly (exact match for .NET
    /// <see cref="string"/>, avoiding Modified UTF-8 issues with accents or
    /// surrogate pairs).
    /// </summary>
    public static string? ReadString(nint env, nint jstr)
    {
        if (env == 0 || jstr == 0)
            return null;

        int length = GetStringLength(env, jstr);
        if (length < 0)
            return null;
        if (length == 0)
            return string.Empty;

        byte isCopy = 0;
        char* chars = GetStringChars(env, jstr, &isCopy);
        if (chars == null)
        {
            if (ExceptionCheck(env))
                ExceptionClear(env);
            return null;
        }

        try
        {
            return new string(chars, 0, length);
        }
        finally
        {
            ReleaseStringChars(env, jstr, chars);
        }
    }

    /// <summary>
    /// Allocates a Java <c>String</c> from a pure ASCII string using
    /// <c>NewStringUTF</c> (for ASCII, UTF-8 and Modified UTF-8 are identical).
    /// </summary>
    public static nint NewStringAscii(nint env, string value)
    {
        if (env == 0)
            return 0;

        byte[] ascii = new byte[value.Length + 1];
        for (int i = 0; i < value.Length; i++)
        {
            char c = value[i];
            ascii[i] = c < 0x80 ? (byte)c : (byte)'?';
        }
        ascii[value.Length] = 0;

        fixed (byte* p = ascii)
        {
            nint result = NewStringUtf(env, p);
            if (result == 0 && ExceptionCheck(env))
                ExceptionClear(env);
            return result;
        }
    }
}
