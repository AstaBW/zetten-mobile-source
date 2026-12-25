/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * A música que está tocando no celular, para o mod Música do jogo. O jogo roda em Java e não enxerga o
 * Android; aqui o app lê a sessão de mídia (a mesma do controle da tela de bloqueio) e troca arquivos
 * com o jogo numa pasta privada. Do outro lado está PhoneMedia, no client.
 */
package com.movtery.zalithlauncher.zetten

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.movtery.zalithlauncher.utils.logging.Logger
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/**
 * O Android só deixa ver a música de outro app a quem tem "acesso às notificações", e esse acesso é dado a
 * um serviço. Este existe só para isso: solta a ligação assim que o sistema a abre e não lê notificação
 * nenhuma (no manifesto, todos os tipos também estão desligados).
 */
class ZettenMusicAccess : NotificationListenerService() {
    override fun onListenerConnected() {
        requestUnbind()
    }
}

object ZettenMusic {
    private const val TAG = "ZettenMusic"
    private const val READ_MS = 500L

    /** Mod desligado no jogo: só olha de vez em quando se ele pediu alguma coisa. */
    private const val IDLE_MS = 2000L

    /** O jogo renova o pedido a cada 2 s, ou 3 s com o painel fora da tela. */
    private const val WANT_MS = 12_000L

    /** Sem novidade, escreve de novo neste intervalo para o jogo saber que o app continua aqui. */
    private const val REFRESH_MS = 10_000L
    private const val COVER_SIZE = 256

    private var thread: HandlerThread? = null

    fun dir(context: Context) = File(context.cacheDir, "zetten_music")

    fun allowed(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Abre a tela do Android onde a pessoa libera (ou tira) o acesso. */
    fun openSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { Logger.warning(TAG, "Sem a tela de acesso às notificações", it) }
    }

    /** O jogo vai abrir. */
    @Synchronized
    fun start(context: Context) {
        if (thread != null) return
        val app = context.applicationContext
        val folder = dir(app)
        runCatching {
            folder.mkdirs()
            folder.listFiles()?.forEach { it.delete() } // restos da última vez
        }
        val t = HandlerThread("ZETTEN Musica").apply { start() }
        thread = t
        val handler = Handler(t.looper)
        val loop = Loop(app, folder)
        handler.post(object : Runnable {
            override fun run() {
                val wait = runCatching { loop.step() }
                    .onFailure { Logger.warning(TAG, "Falhou ao ler a música", it) }
                    .getOrDefault(IDLE_MS)
                handler.postDelayed(this, wait)
            }
        })
    }

    @Synchronized
    fun stop() {
        thread?.quitSafely()
        thread = null
    }

    /** Tudo aqui roda na thread própria. */
    private class Loop(private val context: Context, private val folder: File) {
        private val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        private val access = ComponentName(context, ZettenMusicAccess::class.java)
        private var written = ""
        private var writtenAt = 0L
        private var writtenPosition = 0L
        private var playing = false
        private var cover = 0

        /** @return quanto esperar até a próxima volta */
        fun step(): Long {
            val want = File(folder, "want")
            if (!want.exists() || System.currentTimeMillis() - want.lastModified() > WANT_MS) return IDLE_MS
            val onlySpotify = want.readText() != "all"
            if (!allowed(context)) {
                write(JSONObject().put("access", false), 0)
                return IDLE_MS
            }
            val controller = pick(manager.getActiveSessions(access), onlySpotify)
            commands(controller)
            publish(controller)
            return READ_MS
        }

        /** O que está tocando vem antes do que está pausado; o Spotify, antes dos outros. */
        private fun pick(all: List<MediaController>, onlySpotify: Boolean): MediaController? {
            val list = if (onlySpotify) all.filter { it.isSpotify() } else all.sortedByDescending { it.isSpotify() }
            return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        }

        private fun MediaController.isSpotify() = packageName.contains("spotify")

        private fun commands(controller: MediaController?) {
            folder.listFiles { f -> f.name.startsWith("cmd-") }?.sortedBy { it.name }?.forEach { file ->
                val command = file.readText()
                file.delete()
                val controls = controller?.transportControls ?: return@forEach
                when (command) {
                    "NEXT" -> controls.skipToNext()
                    "PREVIOUS" -> controls.skipToPrevious()
                    "PLAY_PAUSE" ->
                        if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
                }
            }
        }

        private fun publish(controller: MediaController?) {
            val meta = controller?.metadata
            val title = meta?.first(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            if (controller == null || meta == null || title.isNullOrEmpty()) {
                write(JSONObject().put("access", true), 0)
                return
            }
            val state = controller.playbackState
            playing = state?.state == PlaybackState.STATE_PLAYING
            saveCover(meta)
            write(
                JSONObject()
                    .put("access", true)
                    .put("app", controller.packageName)
                    .put("title", title)
                    .put("artist", meta.first(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "")
                    .put("album", meta.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "")
                    .put("playing", playing)
                    .put("duration", max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION))),
                position(state)
            )
        }

        private fun MediaMetadata.first(vararg keys: String): String? =
            keys.firstNotNullOfOrNull { key -> getString(key)?.takeIf { it.isNotBlank() } }

        /** O tocador só avisa a posição de vez em quando: o resto é o relógio. */
        private fun position(state: PlaybackState?): Long {
            if (state == null) return 0
            val moved = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) {
                ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
            } else 0L
            return max(0L, state.position + moved)
        }

        /** Só escreve quando muda alguma coisa, a música pula de lugar ou o aviso ficou velho. */
        private fun write(what: JSONObject, position: Long) {
            val text = what.toString()
            val now = System.currentTimeMillis()
            val expected = writtenPosition + if (playing) now - writtenAt else 0L
            if (text == written && now - writtenAt in 0 until REFRESH_MS && abs(position - expected) < 1000) return
            replace("now.json", what.put("position", position).put("at", now).toString().toByteArray())
            written = text
            writtenAt = now
            writtenPosition = position
        }

        private fun saveCover(meta: MediaMetadata) {
            val image = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            // Cada leitura traz outro objeto: a identidade não serve, um resumo da imagem sim
            val small = image?.let { Bitmap.createScaledBitmap(it.readable(), 8, 8, true) }
            val hash = small?.let { s -> IntArray(64).also { s.getPixels(it, 0, 8, 0, 0, 8, 8) }.contentHashCode() } ?: 0
            if (hash == cover) return
            cover = hash
            if (image == null) {
                File(folder, "cover.png").delete()
                return
            }
            val scale = COVER_SIZE.toFloat() / max(1, max(image.width, image.height))
            val fit = if (scale >= 1f) image else Bitmap.createScaledBitmap(
                image.readable(), max(1, (image.width * scale).toInt()), max(1, (image.height * scale).toInt()), true
            )
            val out = java.io.ByteArrayOutputStream()
            fit.compress(Bitmap.CompressFormat.PNG, 100, out)
            replace("cover.png", out.toByteArray())
        }

        /** Imagem guardada na placa de vídeo não deixa ler os pontos. */
        private fun Bitmap.readable(): Bitmap =
            if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this

        /** Escreve à parte e troca de nome: o jogo nunca lê pela metade. */
        private fun replace(name: String, bytes: ByteArray) {
            folder.mkdirs()
            val tmp = File(folder, "app.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(File(folder, name))) tmp.delete()
        }
    }
}
