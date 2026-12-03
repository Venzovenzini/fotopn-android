package com.fotopn.app.net

import android.app.Activity
import android.content.Context
import com.fotopn.app.BuildConfig
import com.microsoft.identity.client.AcquireTokenParameters
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SignInParameters
import com.microsoft.identity.client.SilentAuthenticationCallback
import com.microsoft.identity.client.exception.MsalException
import com.microsoft.identity.client.exception.MsalUiRequiredException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Hace falta que el usuario vuelva a iniciar sesión (o nunca la inició). */
class AuthRequiredException(message: String) : Exception(message)

/** El usuario cerró la ventana de inicio de sesión. */
class SignInCancelledException : Exception("Inicio de sesión cancelado")

/**
 * Inicio de sesión con cuentas Microsoft (trabajo o personales) usando MSAL en modo de una sola cuenta.
 * La configuración se arma en tiempo de ejecución con el Client ID de BuildConfig.
 */
class AuthManager(private val context: Context) {

    companion object {
        val SCOPES = listOf("Files.ReadWrite.All", "User.Read")
        val isConfigured: Boolean
            get() = BuildConfig.MSAL_CLIENT_ID.isNotBlank() && BuildConfig.MSAL_CLIENT_ID != "PENDIENTE"
    }

    private val mutex = Mutex()
    private var pca: ISingleAccountPublicClientApplication? = null

    private fun configFile(): File {
        val redirect = "msauth://${context.packageName}/" + URLEncoder.encode(BuildConfig.SIGNATURE_HASH, "UTF-8")
        val authority = JSONObject()
            .put("type", "AAD")
            .put("audience", JSONObject().put("type", "AzureADandPersonalMicrosoftAccount").put("tenant_id", "common"))
            .put("default", true)
        val json = JSONObject()
            .put("client_id", BuildConfig.MSAL_CLIENT_ID)
            .put("authorization_user_agent", "DEFAULT")
            .put("redirect_uri", redirect)
            .put("account_mode", "SINGLE")
            .put("broker_redirect_uri_registered", true)
            .put("authorities", JSONArray().put(authority))
        return File(context.noBackupFilesDir, "msal_config.json").apply { writeText(json.toString()) }
    }

    private suspend fun app(): ISingleAccountPublicClientApplication = mutex.withLock {
        pca ?: suspendCancellableCoroutine<ISingleAccountPublicClientApplication> { cont ->
            PublicClientApplication.createSingleAccountPublicClientApplication(
                context,
                configFile(),
                object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                    override fun onCreated(application: ISingleAccountPublicClientApplication) {
                        if (cont.isActive) cont.resume(application)
                    }

                    override fun onError(exception: MsalException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                },
            )
        }.also { pca = it }
    }

    suspend fun currentAccount(): IAccount? {
        if (!isConfigured) return null
        val a = app()
        return suspendCancellableCoroutine { cont ->
            a.getCurrentAccountAsync(object : ISingleAccountPublicClientApplication.CurrentAccountCallback {
                override fun onAccountLoaded(activeAccount: IAccount?) {
                    if (cont.isActive) cont.resume(activeAccount)
                }

                override fun onAccountChanged(priorAccount: IAccount?, currentAccount: IAccount?) {}

                override fun onError(exception: MsalException) {
                    if (cont.isActive) cont.resume(null)
                }
            })
        }
    }

    private fun interactiveCallback(cont: kotlinx.coroutines.CancellableContinuation<IAccount>) = object : AuthenticationCallback {
        override fun onSuccess(authenticationResult: IAuthenticationResult) {
            if (cont.isActive) cont.resume(authenticationResult.account)
        }

        override fun onError(exception: MsalException) {
            if (cont.isActive) cont.resumeWithException(exception)
        }

        override fun onCancel() {
            if (cont.isActive) cont.resumeWithException(SignInCancelledException())
        }
    }

    suspend fun signIn(activity: Activity): IAccount {
        val a = app()
        val existing = currentAccount()
        if (existing != null) return existing
        return suspendCancellableCoroutine { cont ->
            val params = SignInParameters.builder()
                .withActivity(activity)
                .withScopes(SCOPES)
                .withCallback(interactiveCallback(cont))
                .build()
            a.signIn(params)
        }
    }

    /** Cuando la sesión venció: pide credenciales de nuevo para la misma cuenta. */
    suspend fun reauthenticate(activity: Activity): IAccount {
        val a = app()
        val account = currentAccount() ?: return signIn(activity)
        return suspendCancellableCoroutine { cont ->
            val params = AcquireTokenParameters.Builder()
                .startAuthorizationFromActivity(activity)
                .forAccount(account)
                .withScopes(SCOPES)
                .withCallback(interactiveCallback(cont))
                .build()
            a.acquireToken(params)
        }
    }

    /** Token de acceso para Microsoft Graph, sin interfaz. */
    suspend fun accessToken(): String {
        if (!isConfigured) throw AuthRequiredException("Falta el Client ID de Microsoft")
        val a = app()
        val account = currentAccount() ?: throw AuthRequiredException("No hay sesión iniciada")
        return suspendCancellableCoroutine { cont ->
            val params = AcquireTokenSilentParameters.Builder()
                .forAccount(account)
                .fromAuthority(account.authority)
                .withScopes(SCOPES)
                .withCallback(object : SilentAuthenticationCallback {
                    override fun onSuccess(authenticationResult: IAuthenticationResult) {
                        if (cont.isActive) cont.resume(authenticationResult.accessToken)
                    }

                    override fun onError(exception: MsalException) {
                        if (!cont.isActive) return
                        if (exception is MsalUiRequiredException) {
                            cont.resumeWithException(AuthRequiredException("La sesión venció: vuelve a iniciar sesión"))
                        } else {
                            cont.resumeWithException(exception)
                        }
                    }
                })
                .build()
            a.acquireTokenSilentAsync(params)
        }
    }

    suspend fun signOut() {
        if (!isConfigured) return
        val a = app()
        suspendCancellableCoroutine<Unit> { cont ->
            a.signOut(object : ISingleAccountPublicClientApplication.SignOutCallback {
                override fun onSignOut() {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(exception: MsalException) {
                    if (cont.isActive) cont.resume(Unit)
                }
            })
        }
    }
}
