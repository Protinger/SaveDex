package com.savedex.core.pkhexbridge

/**
 * Raw JNI access to `libPkhexBridgeNative.so` (PKHeX.Core compiled with NativeAOT, see `dotnet-bridge/`).
 *
 * Referencing this object loads the library (about 20 MB of memory), so only [bridgeCall] blocks may
 * touch it: opening the app, the library, slots, versions and backups must never get here.
 * Every input and output is plain bytes or JSON; the native side never touches files and never throws.
 */
object NativeBridge {
    init {
        System.loadLibrary("PkhexBridgeNative")
    }

    private external fun inspectNative(data: ByteArray): String?

    private external fun exportPokemonNative(data: ByteArray, box: Int, slot: Int): String?

    private external fun editNative(data: ByteArray, opsJson: String): String?

    private external fun advancedNative(data: ByteArray, requestJson: String): String?

    /** SaveContents as JSON, or null if [data] is not a recognised save. */
    fun inspect(data: ByteArray): String? = inspectNative(data)

    /** `{"pkm":"<base64>","format":"PK5","info":{...}}`, or null when there is nothing to export. [box] -1 is the party. */
    fun exportPokemon(data: ByteArray, box: Int, slot: Int): String? = exportPokemonNative(data, box, slot)

    /**
     * Applies every op (`move`, `clear`, `put`, `replace`, `renameBox`) or none:
     * `{"ok":true,"save":"<base64>"}` or `{"ok":false,"error":"CODE","message":"..."}`.
     */
    fun edit(data: ByteArray, opsJson: String): String =
        editNative(data, opsJson)
            ?: """{"ok":false,"error":"INTERNAL","message":"El componente de guardados no ha respondido."}"""

    /** Advanced mode requests (`options`, `species`, `check`, `checkBox`, `draftOf`, `modify`, `build`, `legalize`); null when impossible. */
    fun advanced(data: ByteArray, requestJson: String): String? = advancedNative(data, requestJson)
}
