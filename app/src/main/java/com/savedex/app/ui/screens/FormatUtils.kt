package com.savedex.app.ui.screens

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val StatLabels = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")
internal val StatShortLabels = listOf("PS", "Atq", "Def", "AtE", "DfE", "Vel")

internal fun formatDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Sin fecha"
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(epochMillis))
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

internal fun genderSymbol(gender: Int): String = when (gender) {
    0 -> "♂"
    1 -> "♀"
    else -> "—"
}

internal fun genderLabel(gender: Int): String = when (gender) {
    0 -> "Macho"
    1 -> "Hembra"
    else -> "Sin género"
}

internal fun computeGridColumns(capacity: Int): Int = when {
    capacity <= 0 -> 6
    capacity % 6 == 0 -> 6
    capacity % 5 == 0 -> 5
    capacity >= 18 -> 6
    capacity >= 12 -> 4
    else -> capacity.coerceAtLeast(1)
}

internal fun friendlyEditError(code: String, fallback: String): String = when (code) {
    "UNRECOGNISED" -> "SaveDex no pudo reconocer el formato de esta partida."
    "EMPTY_SOURCE" -> "La casilla de origen está vacía."
    "OCCUPIED" -> "No se puede usar la casilla de destino. Elige un hueco libre."
    "OUT_OF_RANGE" -> "La casilla seleccionada está fuera del rango válido de la caja."
    "LAST_IN_PARTY" -> "No puedes sacar la última criatura del equipo."
    "INCOMPATIBLE" -> "Esta criatura no es compatible con el formato o generación de la partida."
    "UNSUPPORTED" -> "Esta operación aún no es compatible con esta generación de guardado."
    "IO" -> "No se pudo leer o escribir el archivo de la partida. Comprueba los permisos de almacenamiento."
    "VERIFY_FAILED" -> "La verificación tras escribir falló. Se conservó una copia de seguridad automática."
    "INTERNAL" -> "Ocurrió un error interno al procesar el guardado. $fallback"
    else -> fallback.ifBlank { "No se pudo completar la operación ($code)." }
}

internal fun friendlyStorageError(error: Throwable): String {
    val msg = error.message.orEmpty()
    return when {
        msg.contains("No save file found", ignoreCase = true) ->
            "No se encontró el archivo de la partida. Puede que se haya movido o que falten permisos de almacenamiento."
        msg.contains("Backup file missing", ignoreCase = true) ->
            "Falta el archivo de copia de seguridad para esta versión."
        msg.contains("permission", ignoreCase = true) ->
            "No hay permiso para acceder a esta carpeta o archivo."
        msg.isNotBlank() -> msg
        else -> "Ocurrió un error inesperado. Inténtalo de nuevo."
    }
}
