package com.fotopn.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Estado de la app (fotos, consecutivos, destino) guardado en un JSON privado.
 * Toda modificación pasa por [update], que serializa los cambios y los persiste.
 */
class PhotoRepository(context: Context) {
    private val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
    private val stateFile = File(context.filesDir, "fotopn-state.json")
    private val mutex = Mutex()
    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data.asStateFlow()

    fun newPhotoFile(): File = File(photoDir, "${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")

    private suspend fun update(block: (AppData) -> AppData): AppData = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = block(_data.value)
            if (next !== _data.value) {
                _data.value = next
                save(next)
            }
            next
        }
    }

    // ---------- captura y revisión ----------

    suspend fun addCapture(pn: String, file: File): Photo {
        var created: Photo? = null
        update { d ->
            val seq = (d.counters[pn] ?: 0) + 1
            val id = maxOf(System.currentTimeMillis(), (d.photos.maxOfOrNull { it.id } ?: 0L) + 1)
            val p = Photo(id = id, pn = pn, seq = seq, date = today(), file = file.absolutePath, status = PhotoStatus.LOCAL)
            created = p
            d.copy(photos = d.photos + p, counters = d.counters + (pn to seq))
        }
        return created!!
    }

    /** Retomar: reemplaza el archivo y conserva el número. */
    suspend fun replaceFile(id: Long, file: File) = update { d ->
        d.copy(photos = d.photos.map { p ->
            if (p.id == id) {
                deleteQuietly(p.file)
                p.copy(file = file.absolutePath, date = today())
            } else p
        })
    }

    /** Elimina una foto sin subir y renumera las pendientes para no dejar huecos. */
    suspend fun delete(id: Long) = update { d ->
        val target = d.photos.firstOrNull { it.id == id } ?: return@update d
        deleteQuietly(target.file)
        renumber(d.copy(photos = d.photos.filter { it.id != id }), target.pn)
    }

    /** Pasa las fotos en revisión de un PN a la cola de subida. Devuelve cuántas. */
    suspend fun queueLocal(pn: String): Int {
        var n = 0
        update { d ->
            n = d.photos.count { it.pn == pn && it.status == PhotoStatus.LOCAL }
            if (n == 0) d else d.copy(photos = d.photos.map {
                if (it.pn == pn && it.status == PhotoStatus.LOCAL) it.copy(status = PhotoStatus.QUEUED, progress = 0, error = null) else it
            })
        }
        return n
    }

    // ---------- coordinación con OneDrive ----------

    /**
     * Registra el mayor número que ya existe en OneDrive para el PN.
     * Si alguna foto pendiente quedó con un número ya ocupado (otro técnico subió antes), renumera las pendientes
     * para que continúen después del último, conservando el orden.
     */
    suspend fun applyServerMax(pn: String, max: Int) = update { d ->
        val d2 = d.copy(
            serverMax = d.serverMax + (pn to maxOf(max, d.serverMax[pn] ?: 0)),
            checkedPn = d.checkedPn + pn,
        )
        val minPending = d2.photos
            .filter { it.pn == pn && (it.status == PhotoStatus.LOCAL || it.status == PhotoStatus.QUEUED) }
            .minOfOrNull { it.seq }
        if (minPending != null && minPending <= max) renumber(d2, pn)
        else d2.copy(counters = d2.counters + (pn to maxOf(d2.counters[pn] ?: 0, max)))
    }

    /** Las fotos subidas o subiéndose quedan fijas; las demás siguen al mayor número ocupado. */
    private fun renumber(d: AppData, pn: String): AppData {
        val fixedMax = d.photos
            .filter { it.pn == pn && (it.status == PhotoStatus.DONE || it.status == PhotoStatus.UPLOADING) }
            .maxOfOrNull { it.seq } ?: 0
        val base = maxOf(fixedMax, d.serverMax[pn] ?: 0)
        val movable = d.photos
            .filter { it.pn == pn && (it.status == PhotoStatus.LOCAL || it.status == PhotoStatus.QUEUED) }
            .sortedBy { it.seq }
        val newSeq = movable.mapIndexed { i, p -> p.id to (base + i + 1) }.toMap()
        return d.copy(
            photos = d.photos.map { p -> newSeq[p.id]?.let { p.copy(seq = it) } ?: p },
            counters = d.counters + (pn to base + movable.size),
        )
    }

    suspend fun setUploading(id: Long, progress: Int) = update { d ->
        d.copy(photos = d.photos.map {
            if (it.id == id) it.copy(status = PhotoStatus.UPLOADING, progress = progress, error = null) else it
        })
    }

    suspend fun setDone(id: Long) = update { d ->
        val p = d.photos.firstOrNull { it.id == id } ?: return@update d
        d.copy(
            photos = d.photos.map {
                if (it.id == id) it.copy(status = PhotoStatus.DONE, progress = 100, error = null, doneAt = System.currentTimeMillis()) else it
            },
            serverMax = d.serverMax + (p.pn to maxOf(d.serverMax[p.pn] ?: 0, p.seq)),
        )
    }

    /** Vuelve a la cola (por error o conflicto de nombre), opcionalmente con un mensaje. */
    suspend fun setQueued(id: Long, error: String? = null) = update { d ->
        d.copy(photos = d.photos.map {
            if (it.id == id) it.copy(status = PhotoStatus.QUEUED, progress = 0, error = error) else it
        })
    }

    suspend fun setAuthProblem(value: Boolean) = update { d ->
        if (d.authProblem == value) d else d.copy(authProblem = value)
    }

    suspend fun setDestination(dest: Destination) = update { d ->
        d.copy(destination = dest, serverMax = emptyMap(), checkedPn = emptySet())
    }

    /** Borra del teléfono los JPG ya subidos hace más de [days] días (el registro queda en el historial). */
    suspend fun cleanupOldFiles(days: Int = 7) = update { d ->
        val limit = System.currentTimeMillis() - days * 86_400_000L
        val old = d.photos.filter { it.status == PhotoStatus.DONE && it.doneAt in 1 until limit && it.file.isNotEmpty() }
        if (old.isEmpty()) d else {
            old.forEach { deleteQuietly(it.file) }
            val ids = old.map { it.id }.toSet()
            d.copy(photos = d.photos.map { if (it.id in ids) it.copy(file = "") else it })
        }
    }

    // ---------- persistencia ----------

    private fun deleteQuietly(path: String) {
        if (path.isNotEmpty()) runCatching { File(path).delete() }
    }

    private fun save(d: AppData) {
        val o = JSONObject()
        o.put("v", 1)
        val arr = JSONArray()
        d.photos.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("pn", p.pn)
                put("seq", p.seq)
                put("date", p.date)
                put("file", p.file)
                put("status", p.status.name)
                put("error", p.error ?: JSONObject.NULL)
                put("doneAt", p.doneAt)
            })
        }
        o.put("photos", arr)
        o.put("counters", JSONObject().apply { d.counters.forEach { (k, v) -> put(k, v) } })
        o.put("serverMax", JSONObject().apply { d.serverMax.forEach { (k, v) -> put(k, v) } })
        o.put("destination", when (val dest = d.destination) {
            is Destination.MyDrive -> JSONObject().put("type", "me")
            is Destination.Shared -> JSONObject()
                .put("type", "shared")
                .put("driveId", dest.driveId)
                .put("itemId", dest.itemId)
                .put("name", dest.name)
                .put("link", dest.link)
        })
        o.put("authProblem", d.authProblem)
        val tmp = File(stateFile.parentFile, stateFile.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(stateFile)) {
            stateFile.writeText(o.toString())
            tmp.delete()
        }
    }

    private fun load(): AppData {
        if (!stateFile.exists()) return AppData()
        return try {
            val o = JSONObject(stateFile.readText())
            val arr = o.optJSONArray("photos") ?: JSONArray()
            val photos = (0 until arr.length()).map { i ->
                val j = arr.getJSONObject(i)
                val st = runCatching { PhotoStatus.valueOf(j.getString("status")) }.getOrDefault(PhotoStatus.QUEUED)
                Photo(
                    id = j.getLong("id"),
                    pn = j.getString("pn"),
                    seq = j.getInt("seq"),
                    date = j.getString("date"),
                    file = j.optString("file", ""),
                    // Si la app se cerró a mitad de una subida, esa foto vuelve a la cola.
                    status = if (st == PhotoStatus.UPLOADING) PhotoStatus.QUEUED else st,
                    progress = if (st == PhotoStatus.DONE) 100 else 0,
                    error = if (j.isNull("error")) null else j.optString("error"),
                    doneAt = j.optLong("doneAt", 0L),
                )
            }
            val destJson = o.optJSONObject("destination")
            val dest = if (destJson?.optString("type") == "shared") Destination.Shared(
                driveId = destJson.optString("driveId"),
                itemId = destJson.optString("itemId"),
                name = destJson.optString("name"),
                link = destJson.optString("link"),
            ) else Destination.MyDrive
            AppData(
                photos = photos,
                counters = readIntMap(o.optJSONObject("counters")),
                serverMax = readIntMap(o.optJSONObject("serverMax")),
                destination = dest,
                authProblem = o.optBoolean("authProblem", false),
            )
        } catch (e: Exception) {
            // Archivo dañado: se conserva una copia y se empieza de cero.
            runCatching { stateFile.copyTo(File(stateFile.parentFile, "fotopn-state.bad.json"), overwrite = true) }
            AppData()
        }
    }

    private fun readIntMap(o: JSONObject?): Map<String, Int> {
        if (o == null) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.optInt(k, 0)
        }
        return out
    }
}
