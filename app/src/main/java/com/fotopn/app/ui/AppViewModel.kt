package com.fotopn.app.ui

import android.app.Activity
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fotopn.app.FotoPnApp
import com.fotopn.app.data.AppData
import com.fotopn.app.data.Destination
import com.fotopn.app.data.PN_REGEX
import com.fotopn.app.data.pad3
import com.fotopn.app.net.AuthManager
import com.fotopn.app.net.SignInCancelledException
import com.fotopn.app.work.UploadWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class Screen { LOGIN, HOME, CAMERA, REVIEW, HISTORY, DETAIL, SETTINGS }

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FotoPnApp
    val repo = app.repo
    val data: StateFlow<AppData> = repo.data
    val online: StateFlow<Boolean> = app.connectivity.online

    var booting by mutableStateOf(true)
        private set
    var screen by mutableStateOf(Screen.LOGIN)
        private set
    var accountName by mutableStateOf<String?>(null)
        private set
    var pn by mutableStateOf("")
        private set
    var viewerId by mutableStateOf<Long?>(null)
    var retakeId by mutableStateOf<Long?>(null)
        private set
    var detailPn by mutableStateOf<String?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
        private set
    var signingIn by mutableStateOf(false)
        private set
    var checkingPn by mutableStateOf(false)
        private set
    var resolvingLink by mutableStateOf(false)
        private set

    private var toastJob: Job? = null
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            val account = runCatching { app.auth.currentAccount() }.getOrNull()
            accountName = account?.username
            screen = if (account != null) Screen.HOME else Screen.LOGIN
            booting = false
            if (account != null && UploadWorker.hasPending(app)) UploadWorker.enqueue(app)
        }
        // Al volver la señal: reintenta la cola ya (sin esperar el backoff) y revalida el PN en pantalla.
        viewModelScope.launch {
            online.collect { isOnline ->
                if (isOnline && accountName != null) {
                    if (UploadWorker.hasPending(app)) UploadWorker.enqueue(app)
                    checkPn(pn)
                }
            }
        }
    }

    // ---------- navegación ----------

    fun go(s: Screen) {
        viewerId = null
        if (s != Screen.CAMERA) retakeId = null
        screen = s
    }

    fun openDetail(p: String) {
        detailPn = p
        go(Screen.DETAIL)
    }

    fun openCamera(retake: Long? = null) {
        if (retake == null && !PN_REGEX.matches(pn)) return
        viewerId = null
        retakeId = retake
        screen = Screen.CAMERA
    }

    fun addToDetail() {
        val p = detailPn ?: return
        pn = p
        openCamera()
    }

    /** Botón/gesto atrás. Devuelve false si no hay a dónde volver (deja salir de la app). */
    fun back(): Boolean {
        if (viewerId != null) {
            viewerId = null
            return true
        }
        when (screen) {
            Screen.CAMERA -> go(if (retakeId != null) Screen.REVIEW else Screen.HOME)
            Screen.REVIEW, Screen.HISTORY, Screen.SETTINGS -> go(Screen.HOME)
            Screen.DETAIL -> go(Screen.HISTORY)
            Screen.HOME, Screen.LOGIN -> return false
        }
        return true
    }

    // ---------- PN ----------

    fun onPnChange(raw: String) {
        val v = raw.uppercase().replace(Regex("\\s+"), "-")
        pn = v
        checkJob?.cancel()
        if (PN_REGEX.matches(v)) {
            checkJob = viewModelScope.launch {
                delay(600)
                checkPn(v)
            }
        }
    }

    fun selectPn(p: String) = onPnChange(p)

    /** Consulta OneDrive para que el consecutivo siga al último número existente (aunque lo haya subido otro técnico). */
    private suspend fun checkPn(v: String) {
        if (!PN_REGEX.matches(v) || !online.value || accountName == null) return
        checkingPn = true
        try {
            val max = app.graph.maxSeq(data.value.destination, v)
            repo.applyServerMax(v, max)
        } catch (e: Exception) {
            // Sin conexión o sin permiso: se volverá a verificar al subir.
        } finally {
            checkingPn = false
        }
    }

    // ---------- cámara y revisión ----------

    fun newPhotoFile(): File = repo.newPhotoFile()

    fun onCaptured(file: File) {
        viewModelScope.launch {
            val r = retakeId
            if (r != null) {
                repo.replaceFile(r, file)
                val seq = data.value.photos.firstOrNull { it.id == r }?.seq ?: 0
                showToast("#${pad3(seq)} reemplazada")
                go(Screen.REVIEW)
            } else {
                repo.addCapture(pn, file)
            }
        }
    }

    fun deletePhoto(id: Long) {
        viewModelScope.launch {
            val seq = data.value.photos.firstOrNull { it.id == id }?.seq ?: 0
            repo.delete(id)
            viewerId = null
            showToast("#${pad3(seq)} eliminada")
        }
    }

    fun saveAll() {
        val p = pn
        viewModelScope.launch {
            val n = repo.queueLocal(p)
            if (n == 0) return@launch
            UploadWorker.enqueue(app)
            showToast(
                if (online.value) "Subiendo $n ${if (n == 1) "foto" else "fotos"} a $p"
                else "Sin conexión: se subirán al reconectar."
            )
            openDetail(p)
        }
    }

    fun retryUploads() {
        viewModelScope.launch {
            if (UploadWorker.hasPending(app)) {
                UploadWorker.enqueue(app)
                showToast(if (online.value) "Reintentando la subida…" else "Sin conexión. Las fotos esperarán en cola.")
            } else {
                showToast(if (online.value) "Todo está en OneDrive." else "Sin conexión. Las fotos nuevas esperarán en cola.")
            }
        }
    }

    // ---------- cuenta ----------

    fun signIn(activity: Activity) {
        if (!AuthManager.isConfigured) {
            showToast("Falta configurar el Client ID de Microsoft (ver README).")
            return
        }
        if (signingIn) return
        signingIn = true
        viewModelScope.launch {
            try {
                val account = app.auth.signIn(activity)
                accountName = account.username
                repo.setAuthProblem(false)
                go(Screen.HOME)
                if (UploadWorker.hasPending(app)) UploadWorker.enqueue(app)
            } catch (e: SignInCancelledException) {
            } catch (e: Exception) {
                showToast("No se pudo iniciar sesión: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                signingIn = false
            }
        }
    }

    fun reauthenticate(activity: Activity) {
        if (signingIn) return
        signingIn = true
        viewModelScope.launch {
            try {
                val account = app.auth.reauthenticate(activity)
                accountName = account.username
                repo.setAuthProblem(false)
                UploadWorker.enqueue(app)
                showToast("Sesión renovada. Subiendo la cola…")
            } catch (e: SignInCancelledException) {
            } catch (e: Exception) {
                showToast("No se pudo renovar la sesión: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                signingIn = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { app.auth.signOut() }
            accountName = null
            go(Screen.LOGIN)
        }
    }

    // ---------- destino ----------

    fun useMyDrive() {
        viewModelScope.launch {
            repo.setDestination(Destination.MyDrive)
            showToast("Destino: Mi OneDrive / FotoPN")
        }
    }

    fun useSharedLink(link: String) {
        if (link.isBlank() || resolvingLink) return
        resolvingLink = true
        viewModelScope.launch {
            try {
                val d = app.graph.resolveSharedFolder(link)
                repo.setDestination(d)
                showToast("Destino: ${d.name}")
            } catch (e: Exception) {
                showToast("No se pudo usar el enlace: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                resolvingLink = false
            }
        }
    }

    // ---------- avisos ----------

    fun showToast(text: String) {
        toastJob?.cancel()
        toast = text
        toastJob = viewModelScope.launch {
            delay(2600)
            toast = null
        }
    }
}
