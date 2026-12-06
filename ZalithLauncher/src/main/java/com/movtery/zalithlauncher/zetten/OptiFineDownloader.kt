/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.path.PathManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Baixa o OptiFine 1.8.9 pela página OFICIAL (optifine.net), dentro do app. O OptiFine não pode
 * ser redistribuído, então não vem no APK: o jogador abre a página oficial (com o anúncio do
 * autor), toca em "Download" e o app instala o arquivo na pasta mods da versão do ZETTEN.
 */
object OptiFineDownloader {
    const val FILE_NAME = "OptiFine_1.8.9_HD_U_M5.jar"
    /** Página oficial de download deste arquivo. */
    const val OFFICIAL_PAGE = "https://optifine.net/adloadx?f=$FILE_NAME"

    /** Só a navegação principal no site oficial (anúncios abrem em quadros, que não são afetados). */
    fun isOfficial(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return (host == "optifine.net" || host.endsWith(".optifine.net")) && uri.scheme == "https"
    }

    /** Baixa o arquivo que a página oficial entregou e o instala na versão do ZETTEN. */
    suspend fun download(url: String, userAgent: String?, cookies: String?) = withContext(Dispatchers.IO) {
        val tmp = File(PathManager.DIR_CACHE, "optifine-download.jar")
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            userAgent?.let { c.setRequestProperty("User-Agent", it) }
            cookies?.let { c.setRequestProperty("Cookie", it) }
            try {
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                c.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > 32L * 1024 * 1024) throw IOException("arquivo grande demais")
                            output.write(buffer, 0, n)
                        }
                    }
                }
            } finally {
                c.disconnect()
            }
            if (!ZettenSetup.looksLikeOptiFine(tmp)) throw IOException("o arquivo baixado não é o OptiFine")
            ZettenSetup.installOptiFine(tmp, FILE_NAME)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
}

/**
 * Página oficial do OptiFine em tela cheia. Quando o jogador toca em Download, chama
 * [onDownload] com o link, o User-Agent e os cookies da página (o download é feito pelo app).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OptiFinePageDialog(
    onDownload: (url: String, userAgent: String?, cookies: String?) -> Unit,
    onNotOfficial: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true //a página oficial usa JavaScript no botão de download
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            //Fica no site oficial: links para fora (anúncios) não tiram o jogador da página
                            return !OptiFineDownloader.isOfficial(request.url)
                        }
                    }
                    setDownloadListener { url, userAgent, _, _, _ ->
                        if (!OptiFineDownloader.isOfficial(Uri.parse(url))) {
                            onNotOfficial()
                        } else {
                            onDownload(url, userAgent, CookieManager.getInstance().getCookie(url))
                        }
                    }
                    loadUrl(OptiFineDownloader.OFFICIAL_PAGE)
                }
            },
            onRelease = { it.destroy() }
        )
    }
}
