package com.fotopn.app.net

import android.util.Base64
import com.fotopn.app.data.Destination
import com.fotopn.app.data.ROOT_FOLDER
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Error HTTP de Microsoft Graph que no se arregla reintentando enseguida (permisos, carpeta inexistente…). */
class GraphHttpException(val code: Int, message: String) : Exception(message)

/** Ya existe un archivo con ese nombre en la carpeta del PN. */
class NameConflictException : Exception("El nombre ya existe en OneDrive")

/**
 * Cliente mínimo de Microsoft Graph para OneDrive: carpetas por PN, mayor consecutivo existente y subida por sesión.
 * Los errores de red se propagan como IOException (la subida se reintenta sola).
 */
class GraphClient(private val tokenProvider: suspend () -> String) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val base = "https://graph.microsoft.com/v1.0"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val ensured = mutableSetOf<String>()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Prefijo para direccionar por ruta dentro del destino. Se le agrega "/<PN>[/<archivo>]" y luego ":/…". */
    private fun prefix(dest: Destination): String = when (dest) {
        is Destination.MyDrive -> "/me/drive/root:/${enc(ROOT_FOLDER)}"
        is Destination.Shared -> "/drives/${enc(dest.driveId)}/items/${enc(dest.itemId)}:"
    }

    private fun destKey(dest: Destination): String = when (dest) {
        is Destination.MyDrive -> "me"
        is Destination.Shared -> "${dest.driveId}/${dest.itemId}"
    }

    private suspend fun call(builder: Request.Builder, auth: Boolean = true): Response = withContext(Dispatchers.IO) {
        if (auth) builder.header("Authorization", "Bearer ${tokenProvider()}")
        val res = http.newCall(builder.build()).execute()
        if (res.code == 429 || res.code == 502 || res.code == 503 || res.code == 504) {
            res.close()
            throw IOException("OneDrive ocupado (${res.code}), se reintentará")
        }
        res
    }

    private fun httpError(res: Response): GraphHttpException {
        val body = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
        val msg = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrNull()
        val friendly = when (res.code) {
            401 -> "Sesión no válida"
            403 -> "Sin permiso para escribir en la carpeta"
            404 -> "Carpeta no encontrada"
            507 -> "OneDrive sin espacio"
            else -> null
        }
        return GraphHttpException(res.code, listOfNotNull(friendly, msg?.takeIf { it.isNotBlank() }).joinToString(": ").ifEmpty { "Error ${res.code}" })
    }

    /** Crea (si hace falta) la carpeta del PN y, en Mi OneDrive, también /FotoPN. */
    suspend fun ensureFolder(dest: Destination, pn: String) {
        val key = "${destKey(dest)}|$pn"
        if (key in ensured) return
        when (dest) {
            is Destination.MyDrive -> {
                createFolder("/me/drive/root/children", ROOT_FOLDER)
                createFolder("/me/drive/root:/${enc(ROOT_FOLDER)}:/children", pn)
            }
            is Destination.Shared -> createFolder("/drives/${enc(dest.driveId)}/items/${enc(dest.itemId)}/children", pn)
        }
        ensured += key
    }

    private suspend fun createFolder(childrenPath: String, name: String) {
        val body = JSONObject()
            .put("name", name)
            .put("folder", JSONObject())
            .put("@microsoft.graph.conflictBehavior", "fail")
        call(Request.Builder().url(base + childrenPath).post(body.toString().toRequestBody(jsonType))).use { r ->
            // 409 = ya existe, que es lo que queremos.
            if (r.code != 200 && r.code != 201 && r.code != 409) throw httpError(r)
        }
    }

    /** Mayor consecutivo de archivos "<PN>_AAAAMMDD_NNN.jpg" en la carpeta del PN (0 si no hay). */
    suspend fun maxSeq(dest: Destination, pn: String): Int {
        val rx = Regex("^" + Regex.escape(pn) + "_\\d{8}_(\\d+)\\.jpe?g$", RegexOption.IGNORE_CASE)
        var url: String? = base + prefix(dest) + "/" + enc(pn) + ":/children?\$select=name&\$top=999"
        var max = 0
        while (url != null) {
            val next: String? = call(Request.Builder().url(url).get()).use { r ->
                if (r.code == 404) return 0
                if (!r.isSuccessful) throw httpError(r)
                val o = JSONObject(r.body?.string().orEmpty())
                val arr = o.optJSONArray("value") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val name = arr.getJSONObject(i).optString("name")
                    val n = rx.find(name)?.groupValues?.get(1)?.toIntOrNull()
                    if (n != null && n > max) max = n
                }
                o.optString("@odata.nextLink").takeIf { it.isNotEmpty() }
            }
            url = next
        }
        return max
    }

    /** Tamaño del archivo con ese nombre en la carpeta del PN, o null si no existe. */
    suspend fun existingSize(dest: Destination, pn: String, name: String): Long? {
        val url = base + prefix(dest) + "/" + enc(pn) + "/" + enc(name) + "?\$select=size"
        return call(Request.Builder().url(url).get()).use { r ->
            when {
                r.code == 404 -> null
                !r.isSuccessful -> throw httpError(r)
                else -> JSONObject(r.body?.string().orEmpty()).optLong("size", -1L).takeIf { it >= 0 }
            }
        }
    }

    /**
     * Sube el archivo por sesión de carga (sirve para fotos de cualquier tamaño).
     * Si el nombre ya existe lanza [NameConflictException] sin sobrescribir.
     */
    suspend fun upload(
        dest: Destination,
        pn: String,
        name: String,
        file: File,
        onProgress: suspend (Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val sessionUrl = base + prefix(dest) + "/" + enc(pn) + "/" + enc(name) + ":/createUploadSession"
        val body = JSONObject().put("item", JSONObject().put("@microsoft.graph.conflictBehavior", "fail"))
        val uploadUrl = call(Request.Builder().url(sessionUrl).post(body.toString().toRequestBody(jsonType))).use { r ->
            if (r.code == 409) throw NameConflictException()
            if (!r.isSuccessful) throw httpError(r)
            JSONObject(r.body?.string().orEmpty()).getString("uploadUrl")
        }

        val total = file.length()
        val chunkSize = 320L * 1024L * 10L // múltiplo de 320 KiB, como pide OneDrive
        val octet = "application/octet-stream".toMediaType()
        var start = 0L
        RandomAccessFile(file, "r").use { raf ->
            while (start < total) {
                val end = minOf(start + chunkSize, total) - 1
                val buf = ByteArray((end - start + 1).toInt())
                raf.seek(start)
                raf.readFully(buf)
                val req = Request.Builder()
                    .url(uploadUrl)
                    .header("Content-Range", "bytes $start-$end/$total")
                    .put(buf.toRequestBody(octet))
                // La URL de carga ya está autorizada: no se manda el token.
                call(req, auth = false).use { r ->
                    when (r.code) {
                        200, 201, 202 -> Unit
                        409 -> throw NameConflictException()
                        404 -> throw IOException("La sesión de subida venció; se reintentará")
                        else -> throw httpError(r)
                    }
                }
                start = end + 1
                onProgress(((start * 100) / total).toInt())
            }
        }
    }

    /** Resuelve un enlace de carpeta compartida de OneDrive/SharePoint a un destino utilizable. */
    suspend fun resolveSharedFolder(link: String): Destination.Shared {
        val clean = link.trim()
        val b64 = Base64.encodeToString(clean.toByteArray(Charsets.UTF_8), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        val url = "$base/shares/u!$b64/driveItem?\$select=id,name,folder,parentReference,remoteItem"
        return call(Request.Builder().url(url).get()).use { r ->
            if (!r.isSuccessful) throw httpError(r)
            val o = JSONObject(r.body?.string().orEmpty())
            val item = o.optJSONObject("remoteItem") ?: o
            if (!item.has("folder") && !o.has("folder")) throw GraphHttpException(400, "El enlace no es de una carpeta")
            val driveId = item.optJSONObject("parentReference")?.optString("driveId").orEmpty()
            if (driveId.isEmpty()) throw GraphHttpException(400, "No se pudo identificar la unidad de la carpeta")
            Destination.Shared(
                driveId = driveId,
                itemId = item.getString("id"),
                name = o.optString("name").ifEmpty { item.optString("name", "Carpeta compartida") },
                link = clean,
            )
        }
    }
}
