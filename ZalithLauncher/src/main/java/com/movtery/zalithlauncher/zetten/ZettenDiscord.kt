/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * Status "Jogando ZETTEN CLIENT" no Discord enquanto o jogo está aberto. Usa o Discord Social SDK
 * (opcional, fechado, não faz parte deste código-fonte): sem ele o app compila e roda normalmente,
 * só sem o status. Modo sem login: o app do Discord precisa estar instalado e logado no aparelho.
 */
package com.movtery.zalithlauncher.zetten

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.utils.logging.Logger

object ZettenDiscord {
    private const val TAG = "ZettenDiscord"

    /** Aplicativo "ZETTEN CLIENT" no Discord Developer Portal (o nome dele é o que aparece em "Jogando"). */
    private const val APP_ID = 1579344489133117532L
    private const val TICK_MS = 250L

    /**
     * Logo do app como link, servido pelo site do ZETTEN. Pelo nome da arte o Discord do celular mostra "?"
     * (sem login ele não sabe de qual app é); e o link do CDN do próprio Discord o proxy de imagens recusa
     * (o card ficava sem ícone para os outros). Link de site comum funciona em todos os tamanhos.
     */
    private const val LOGO_URL =
        "https://zetten.zetten-cloud.workers.dev/assets/discord-logo.png?v=4" // ?v: o Discord guarda a imagem pelo link

    private var ready = false
    private var active = false
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!ready) return
            runCatching { nativeTick() }
            if (active) handler.postDelayed(this, TICK_MS)
        }
    }

    /** Liga o SDK (uma vez por processo). Falha em silêncio: o jogo nunca depende disso. */
    private fun init(activity: Activity): Boolean {
        if (ready) return true
        if (!BuildConfig.ZETTEN_DISCORD) return false
        return runCatching {
            // Classe do SDK do Discord: chamada por reflexão para o código compilar sem o SDK
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, activity)
            System.loadLibrary("zetten_discord")
            nativeInit(APP_ID)
        }.onFailure { Logger.warning(TAG, "Discord indisponível", it) }
            .getOrDefault(false)
            .also { ready = it }
    }

    /** O jogo abriu: mostra o status. */
    fun gameStarted(activity: Activity, versionName: String) {
        if (!init(activity)) return
        val details = if (versionName.contains("1.8.9")) "Minecraft 1.8.9 · PvP" else "Minecraft $versionName"
        runCatching {
            nativeSetPresence(details, "Client PvP para Minecraft", System.currentTimeMillis(), LOGO_URL, "ZETTEN CLIENT")
        }.onFailure { Logger.warning(TAG, "Falhou ao mostrar o status no Discord", it) }
        if (!active) {
            active = true
            handler.post(tick)
        }
    }

    /** O jogo fechou: tira o status. */
    fun gameStopped() {
        if (!ready) return
        runCatching { nativeClear(); nativeTick() }
        active = false
        handler.removeCallbacks(tick)
    }

    @JvmStatic private external fun nativeInit(appId: Long): Boolean
    @JvmStatic private external fun nativeSetPresence(details: String, state: String, startMillis: Long, largeImage: String, largeText: String)
    @JvmStatic private external fun nativeClear()
    @JvmStatic private external fun nativeTick()
}
