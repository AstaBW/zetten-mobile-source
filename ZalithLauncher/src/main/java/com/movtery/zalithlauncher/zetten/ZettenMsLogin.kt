/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import android.net.Uri
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.game.account.microsoft.models.TokenResponse
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Login da Microsoft sem Client ID próprio (modo "live"): o mesmo do app antigo (Pojav/Amethyst) e do
 * launcher do PC. A página oficial da Microsoft abre no WebView do app; ao entrar, ela redireciona para
 * `ms-xal-00000000402b5328://auth/?code=...`, que é interceptado aqui ([handleUrl]); o código vira um
 * token em login.live.com e o resto (Xbox Live → XSTS → Minecraft) é o fluxo normal do Zalith.
 *
 * Se o app for compilado com OAUTH_CLIENT_ID (app próprio no Azure), usa o login por código do Zalith.
 */
object ZettenMsLogin {
    private const val TAG = "ZettenMsLogin"

    private const val LIVE_CLIENT_ID = "00000000402b5328"
    const val LIVE_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"
    private const val REDIRECT_PREFIX = "ms-xal-$LIVE_CLIENT_ID"
    private const val TOKEN_URL = "https://login.live.com/oauth20_token.srf"

    val AUTHORIZE_URL = "https://login.live.com/oauth20_authorize.srf" +
            "?client_id=$LIVE_CLIENT_ID" +
            "&response_type=code" +
            "&scope=" + URLEncoder.encode(LIVE_SCOPE, "UTF-8")

    /** Sem Client ID do Azure no build: usa o modo live. */
    val isLiveMode: Boolean get() = BuildKeys.OAUTH_CLIENT_ID.isBlank()

    /** Client ID para trocar/renovar tokens. */
    val clientId: String get() = BuildKeys.OAUTH_CLIENT_ID.ifBlank { LIVE_CLIENT_ID }

    /** Código esperado pela tela de login (null = o jogador cancelou na página). */
    @Volatile
    private var pending: CompletableDeferred<String?>? = null

    /**
     * Chamado pelo WebView do app a cada navegação.
     * @return true se a URL é o retorno do login (não deve ser carregada)
     */
    fun handleUrl(url: String?): Boolean {
        val deferred = pending ?: return false
        if (url == null) return false
        val isRedirect = url.startsWith(REDIRECT_PREFIX) ||
                (url.startsWith("https://login.live.com/oauth20_desktop.srf") && ("code=" in url || "error=" in url))
        if (!isRedirect) return false
        val uri = Uri.parse(url)
        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            Logger.warning(TAG, "Login page returned without a code: error=${uri.getQueryParameter("error")}")
            deferred.complete(null)
        } else {
            deferred.complete(code)
        }
        return true
    }

    /**
     * Abre a página de login no WebView do app e espera o jogador entrar.
     * @param toWeb abre a tela de WebView do app com a URL
     * @param isInWeb se a tela de WebView ainda está aberta (fechar = cancelar)
     * @param onLeft avisa que o jogador saiu da página
     */
    suspend fun awaitCode(
        toWeb: (String) -> Unit,
        isInWeb: () -> Boolean,
        onLeft: () -> Unit
    ): String {
        val deferred = CompletableDeferred<String?>()
        pending = deferred
        try {
            withContext(Dispatchers.Main) { toWeb(AUTHORIZE_URL) }
            var opened = false
            var waited = 0L
            while (!deferred.isCompleted) {
                val inWeb = isInWeb()
                if (inWeb) {
                    opened = true
                } else if (opened || waited > 5_000) {
                    onLeft()
                    throw CancellationException("The player left the login page")
                }
                delay(300)
                waited += 300
            }
            return deferred.await() ?: throw CancellationException("Login cancelled on the Microsoft page")
        } finally {
            pending = null
        }
    }

    /** Troca o código do login por tokens da conta Microsoft. */
    suspend fun exchangeCode(code: String): TokenResponse = withContext(Dispatchers.IO) {
        val json = postForm(
            TOKEN_URL,
            linkedMapOf(
                "client_id" to LIVE_CLIENT_ID,
                "code" to code,
                "grant_type" to "authorization_code",
                "scope" to LIVE_SCOPE
            )
        )
        TokenResponse(
            accessToken = json.getString("access_token"),
            refreshToken = json.optString("refresh_token"),
            expiresIn = json.optInt("expires_in", 0)
        )
    }

    private fun postForm(url: String, params: Map<String, String>): JSONObject {
        val body = params.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }.toByteArray(Charsets.UTF_8)
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val error = runCatching { JSONObject(text).optString("error_description") }.getOrNull()
                throw IOException("login.live.com HTTP $code${if (!error.isNullOrBlank()) ": $error" else ""}")
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
