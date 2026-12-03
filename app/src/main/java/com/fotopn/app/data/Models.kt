package com.fotopn.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Carpeta raíz dentro de "Mi OneDrive". */
const val ROOT_FOLDER = "FotoPN"

/** Mismo criterio que el prototipo: letras, números, guion, punto o guion bajo; 3 a 30 caracteres. */
val PN_REGEX = Regex("^[A-Z0-9][A-Z0-9._-]{2,29}$")
val PN_BAD_CHARS = Regex("[^A-Z0-9._-]")

enum class PhotoStatus {
    /** Tomada, todavía en revisión (sin guardar). */
    LOCAL,
    /** Guardada: esperando subir. */
    QUEUED,
    /** Subiendo ahora. */
    UPLOADING,
    /** Ya está en OneDrive. */
    DONE,
}

data class Photo(
    val id: Long,
    val pn: String,
    val seq: Int,
    /** Fecha de captura AAAAMMDD. */
    val date: String,
    /** Ruta local del JPG; vacía si ya se borró del teléfono. */
    val file: String,
    val status: PhotoStatus,
    val progress: Int = 0,
    val error: String? = null,
    val doneAt: Long = 0L,
) {
    val fileName: String get() = remoteName(pn, date, seq)
    val isPending: Boolean get() = status == PhotoStatus.QUEUED || status == PhotoStatus.UPLOADING
}

sealed class Destination {
    /** OneDrive del usuario que inició sesión: /FotoPN/<PN>/ */
    data object MyDrive : Destination()

    /** Carpeta compartida (de otro usuario o de SharePoint), resuelta desde un enlace. */
    data class Shared(val driveId: String, val itemId: String, val name: String, val link: String) : Destination()
}

data class AppData(
    val photos: List<Photo> = emptyList(),
    /** Último número asignado por PN (incluye lo visto en OneDrive). */
    val counters: Map<String, Int> = emptyMap(),
    /** Mayor número encontrado en OneDrive por PN. */
    val serverMax: Map<String, Int> = emptyMap(),
    /** PN verificados contra OneDrive en esta sesión (no se guarda). */
    val checkedPn: Set<String> = emptySet(),
    val destination: Destination = Destination.MyDrive,
    /** La sesión de Microsoft venció y hay que volver a entrar. */
    val authProblem: Boolean = false,
)

data class PnGroup(
    val pn: String,
    val count: Int,
    val done: Int,
    val pending: Int,
    val local: Int,
    val lastDate: String,
    val lastPhoto: Photo?,
)

fun pad3(n: Int): String = n.toString().padStart(3, '0')

fun remoteName(pn: String, date: String, seq: Int): String = "${pn}_${date}_${pad3(seq)}.jpg"

fun today(): String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)

fun folderLabel(dest: Destination, pn: String): String = when (dest) {
    is Destination.MyDrive -> "OneDrive / $ROOT_FOLDER / $pn"
    is Destination.Shared -> "${dest.name} (compartida) / $pn"
}

fun groupsOf(photos: List<Photo>): List<PnGroup> =
    photos.groupBy { it.pn }.map { (pn, ps) ->
        PnGroup(
            pn = pn,
            count = ps.size,
            done = ps.count { it.status == PhotoStatus.DONE },
            pending = ps.count { it.isPending },
            local = ps.count { it.status == PhotoStatus.LOCAL },
            lastDate = ps.maxOf { it.date },
            lastPhoto = ps.maxByOrNull { it.id },
        )
    }.sortedByDescending { it.lastPhoto?.id ?: 0L }

private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** "hoy", "ayer" o "3 dic". */
fun friendlyDate(ymd: String): String {
    val t = LocalDate.now()
    val fmt = DateTimeFormatter.BASIC_ISO_DATE
    return when (ymd) {
        t.format(fmt) -> "hoy"
        t.minusDays(1).format(fmt) -> "ayer"
        else -> runCatching { "${ymd.substring(6).toInt()} ${MONTHS[ymd.substring(4, 6).toInt() - 1]}" }.getOrDefault(ymd)
    }
}
