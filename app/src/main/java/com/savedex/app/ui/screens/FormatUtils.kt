package com.savedex.app.ui.screens

import android.text.format.DateFormat
import com.savedex.core.data.backup.CloudError
import com.savedex.core.data.backup.CloudState
import com.savedex.core.domain.tr
import java.io.FileNotFoundException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val StatLabels get() = listOf(tr("PS"), tr("Ataque"), tr("Defensa"), tr("At. Esp."), tr("Def. Esp."), tr("Velocidad"))
internal val StatShortLabels get() = listOf(tr("PS"), tr("Atq"), tr("Def"), tr("AtE"), tr("DfE"), tr("Vel"))

internal fun formatDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return tr("Sin fecha")
    val locale = Locale.getDefault()
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "ddMMyyyyHHmm"), locale).format(Date(epochMillis))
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
    0 -> tr("Macho")
    1 -> tr("Hembra")
    else -> tr("Sin género")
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
    "UNRECOGNISED" -> tr("SaveDex no pudo reconocer el formato de esta partida.")
    "EMPTY_SOURCE" -> tr("La casilla de origen está vacía.")
    "OCCUPIED" -> tr("No se puede usar la casilla de destino. Elige un hueco libre.")
    "OUT_OF_RANGE" -> tr("La casilla seleccionada está fuera del rango válido de la caja.")
    "LAST_IN_PARTY" -> tr("No puedes sacar al último Pokémon del equipo.")
    "INCOMPATIBLE" -> tr("Este Pokémon no existe en ese juego o no se puede adaptar a su formato.")
    "UNSUPPORTED" -> tr("Esta operación aún no es compatible con esta generación de guardado.")
    "IO" -> tr("No se pudo leer o escribir el archivo de la partida. Comprueba los permisos de almacenamiento.")
    "VERIFY_FAILED" -> tr("La verificación tras escribir falló. Se conservó una copia de seguridad automática.")
    "INTERNAL" -> tr("Algo falló al procesar la partida. El archivo no se ha cambiado; inténtalo de nuevo.")
    else -> fallback.ifBlank { tr("No se pudo completar la operación ({0}).", code) }
}

/** What is wrong with the cloud copy, or null when nothing is. */
internal fun cloudErrorText(cloud: CloudState): String? = when (cloud.error) {
    null -> null
    CloudError.NoAccess -> tr("{0} ya no deja escribir en ese archivo, o se ha borrado. Desconecta y vuelve a conectar.", cloud.provider)
    CloudError.Failed -> tr("La última copia no se pudo hacer. Se intentará otra vez cuando haya conexión.")
}

internal fun friendlyStorageError(error: Throwable): String {
    val msg = error.message.orEmpty()
    fun has(vararg marks: String) = marks.any { msg.contains(it, ignoreCase = true) }
    return when {
        has("ENOSPC", "No space left") -> tr("No queda espacio en el dispositivo. Libera un poco y vuelve a intentarlo.")
        error is SecurityException || has("EACCES", "EPERM", "permission") ->
            tr("No hay permiso para acceder a esta carpeta o archivo.")
        error is FileNotFoundException || error is NoSuchFileException || has("ENOENT", "No save file found") ->
            tr("No se encontró el archivo de la partida. Puede que se haya movido o que falten permisos de almacenamiento.")
        has("Backup file missing") -> tr("Falta el archivo de copia de seguridad para esta versión.")
        // SaveDex's own errors are written for the user, as full sentences; the system's never are.
        msg.endsWith('.') && msg.any { it == ' ' } -> msg
        else -> tr("Ocurrió un error inesperado. Inténtalo de nuevo.")
    }
}
