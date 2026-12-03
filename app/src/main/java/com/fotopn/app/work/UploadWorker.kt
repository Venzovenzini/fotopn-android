package com.fotopn.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fotopn.app.FotoPnApp
import com.fotopn.app.data.PhotoStatus
import com.fotopn.app.net.AuthRequiredException
import com.fotopn.app.net.GraphHttpException
import com.fotopn.app.net.NameConflictException
import com.microsoft.identity.client.exception.MsalException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Sube la cola de fotos a OneDrive. Corre con WorkManager: espera a que haya red,
 * sobrevive al cierre de la app y se reintenta con espera creciente si falla.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as FotoPnApp
        val repo = app.repo
        return try {
            repo.cleanupOldFiles()
            while (true) {
                // Primero el PN de la foto pendiente más antigua.
                val next = repo.data.value.photos.filter { it.isPending }.minByOrNull { it.id } ?: break
                uploadPn(app, next.pn)
            }
            repo.setAuthProblem(false)
            Result.success()
        } catch (e: AuthRequiredException) {
            // Se retoma cuando el técnico vuelva a iniciar sesión en la app.
            repo.setAuthProblem(true)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.retry()
        } catch (e: MsalException) {
            Result.retry()
        } catch (e: GraphHttpException) {
            Result.retry()
        } catch (e: Exception) {
            // Cualquier otro imprevisto: se reintenta más tarde sin perder la cola.
            Result.retry()
        }
    }

    private suspend fun uploadPn(app: FotoPnApp, pn: String) {
        val repo = app.repo
        val graph = app.graph
        val dest = repo.data.value.destination

        graph.ensureFolder(dest, pn)
        // Si otro técnico ya usó estos números, las pendientes se corren después del último.
        repo.applyServerMax(pn, graph.maxSeq(dest, pn))

        while (true) {
            val photo = repo.data.value.photos
                .filter { it.pn == pn && it.isPending }
                .minByOrNull { it.seq } ?: break
            val file = File(photo.file)
            if (photo.file.isEmpty() || !file.exists() || file.length() == 0L) {
                // El archivo ya no está en el teléfono: se descarta para no trabar la cola.
                repo.delete(photo.id)
                continue
            }
            repo.setUploading(photo.id, 0)
            try {
                graph.upload(dest, pn, photo.fileName, file) { pct -> repo.setUploading(photo.id, pct) }
                repo.setDone(photo.id)
            } catch (e: NameConflictException) {
                // ¿Es nuestra propia foto de un intento anterior que no llegó a confirmarse?
                if (graph.existingSize(dest, pn, photo.fileName) == file.length()) {
                    repo.setDone(photo.id)
                } else {
                    repo.setQueued(photo.id)
                    repo.applyServerMax(pn, graph.maxSeq(dest, pn))
                }
            } catch (e: GraphHttpException) {
                repo.setQueued(photo.id, e.message)
                throw e
            } catch (e: Exception) {
                repo.setQueued(photo.id)
                throw e
            }
        }
    }

    companion object {
        private const val NAME = "fotopn-upload"

        /** Programa la subida. Si ya está corriendo, la nueva tanda se encadena; si estaba esperando, se reinicia ya. */
        suspend fun enqueue(context: Context) = withContext(Dispatchers.IO) {
            val wm = WorkManager.getInstance(context)
            val running = runCatching {
                wm.getWorkInfosForUniqueWork(NAME).get().any { it.state == WorkInfo.State.RUNNING }
            }.getOrDefault(false)
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            wm.enqueueUniqueWork(
                NAME,
                if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun hasPending(app: FotoPnApp): Boolean = app.repo.data.value.photos.any { it.status == PhotoStatus.QUEUED || it.status == PhotoStatus.UPLOADING }
    }
}
