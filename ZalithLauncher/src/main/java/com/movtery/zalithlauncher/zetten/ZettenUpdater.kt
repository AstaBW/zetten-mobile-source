/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.movtery.zalithlauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Atualização do app ZETTEN. A versão mais nova fica na última release pública de
 * github.com/AstaBW/zetten-updates (de onde o launcher do PC também se atualiza):
 * `zetten-mobile.json` diz a versão e `ZETTEN.apk` é o app.
 */
object ZettenUpdater {
    private const val BASE = "https://github.com/AstaBW/zetten-updates/releases/latest/download/"
    private const val INFO_URL = BASE + "zetten-mobile.json"
    private const val APK_URL = BASE + "ZETTEN.apk"

    /** Versão deste app ("1.0.19"), sem o sufixo de build de teste. */
    val currentVersion: String
        get() = BuildConfig.VERSION_NAME.removeSuffix("-debug")

    /** Lê a versão publicada; lança exceção se não deu (sem internet, GitHub fora...). */
    suspend fun fetchLatestVersion(): String = withContext(Dispatchers.IO) {
        val info = JSONObject(String(get(INFO_URL), Charsets.UTF_8))
        info.optString("version", "")
    }

    /** "1.0.10" > "1.0.9"; partes que faltam valem 0; texto inválido nunca é "mais novo". */
    fun isNewer(latest: String?, current: String?): Boolean {
        val a = parse(latest) ?: return false
        val b = parse(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parse(version: String?): IntArray? {
        val v = version?.trim()?.removePrefix("v")?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { v.split('.').map { it.toInt() }.toIntArray() }.getOrNull()
    }

    private fun apkFile(context: Context, version: String): File =
        File(File(context.cacheDir, "zetten-update"), "ZETTEN-$version.apk")

    /**
     * Baixa o APK da versão [version] (se já estiver baixado e válido, usa o mesmo arquivo).
     * [onProgress] recebe 0..100.
     *
     * O APK é grande: se a internet cair no meio, continua de onde parou (até [TRIES] vezes) em
     * vez de começar de novo. Só entrega o arquivo se veio inteiro e o Android consegue lê-lo como
     * o ZETTEN da versão certa; antes, um download cortado virava "pacote inválido" no instalador
     * e ficava guardado, falhando em toda nova tentativa.
     */
    suspend fun download(
        context: Context,
        version: String,
        onProgress: suspend (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val apk = apkFile(context, version)
        //Já baixado (ex.: o jogador foi permitir "instalar apps" e voltou)
        if (apk.isFile && validApk(context, apk, version)) return@withContext apk

        val dir = apk.parentFile!!
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("pasta $dir")
        val tmp = File(apk.path + ".part")
        //versões baixadas antes (e um APK inválido desta); o pedaço desta versão continua
        dir.listFiles()?.forEach { if (it != tmp) it.delete() }

        var total = -1L
        var lastError: IOException? = null
        var last = -1
        for (attempt in 1..TRIES) {
            val from = if (tmp.isFile) tmp.length() else 0L
            if (total > 0 && from >= total) break
            try {
                val connection = open(APK_URL, from)
                try {
                    val partial = connection.responseCode == HttpURLConnection.HTTP_PARTIAL
                    val length = connection.contentLengthLong
                    total = if (length < 0) -1 else if (partial) from + length else length
                    FileOutputStream(tmp, partial).use { output ->
                        var done = if (partial) from else 0L
                        val buffer = ByteArray(64 * 1024)
                        connection.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                done += n
                                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                                if (pct != last) {
                                    last = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                if (total < 0 || tmp.length() >= total) break
                lastError = IOException("download cortado (${tmp.length()} de $total bytes)")
            } catch (e: IOException) {
                lastError = e //internet caiu: tenta de novo, continuando do mesmo ponto
            }
        }
        if (total > 0 && tmp.length() != total) {
            if (tmp.length() > total) tmp.delete()
            throw lastError ?: IOException("download incompleto")
        }
        if (apk.exists() && !apk.delete()) throw IOException("não deu para trocar $apk")
        if (!tmp.renameTo(apk)) throw IOException("não deu para gravar $apk")
        if (!validApk(context, apk, version)) {
            apk.delete()
            throw IOException("o arquivo baixado não é um APK válido do ZETTEN $version")
        }
        apk
    }

    private const val TRIES = 5

    /** O Android lê o arquivo como este app, na versão esperada? */
    private fun validApk(context: Context, apk: File, version: String): Boolean = runCatching {
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0) ?: return false
        info.packageName == context.packageName && info.versionName?.removeSuffix("-debug") == version
    }.getOrDefault(false)

    /**
     * Abre o instalador do Android para [apk].
     * @return false se antes o jogador precisa permitir "instalar apps desconhecidos" (a tela de
     *         permissão é aberta; o APK continua baixado para a próxima tentativa)
     */
    fun install(activity: Activity, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
            )
            return false
        }
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.provider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
        return true
    }

    // ------------------------------------------------------------------ rede

    /** [from] > 0 pede o arquivo a partir desse byte (servidor responde 206) para continuar um download. */
    private fun open(url: String, from: Long = 0): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        c.instanceFollowRedirects = true //o GitHub redireciona para o servidor dos arquivos
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "ZETTEN-Mobile")
        val code = c.responseCode
        if (code != 200 && !(from > 0 && code == HttpURLConnection.HTTP_PARTIAL)) {
            c.disconnect()
            throw IOException("HTTP $code")
        }
        return c
    }

    private fun get(url: String): ByteArray {
        val c = open(url)
        try {
            c.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > 64 * 1024) throw IOException("resposta grande demais")
                }
                return out.toByteArray()
            }
        } finally {
            c.disconnect()
        }
    }
}
