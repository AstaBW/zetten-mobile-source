/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.movtery.zalithlauncher.game.addons.modloader.forgelike.forge.ForgeVersion
import com.movtery.zalithlauncher.game.download.game.GameDownloadInfo
import com.movtery.zalithlauncher.game.path.getVersionsHome
import com.movtery.zalithlauncher.game.version.installed.SettingState
import com.movtery.zalithlauncher.game.version.installed.VersionConfig
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/**
 * A versão do ZETTEN no app: "ZETTEN 1.8.9" = Minecraft 1.8.9 + Forge 11.15.1.2318, com pasta
 * própria (isolada), o mod do ZETTEN embutido no app e o OptiFine escolhido pelo jogador.
 */
object ZettenSetup {
    private const val TAG = "ZettenSetup"

    const val VERSION_NAME = "ZETTEN 1.8.9"
    private const val GAME_VERSION = "1.8.9"
    private const val MOD_ASSET = "zetten/zetten-client-1.8.9-pojav.jar"
    private const val MOD_FILE = "zetten-client-1.8.9-pojav.jar"

    /** Pasta do perfil do ZETTEN no app antigo (Pojav), para trazer as escolhas do jogador. */
    private const val OLD_APP_INSTANCE = "custom_instances/zetten"
    private const val MIGRATED_MARKER = ".zetten_migrated"
    private const val BLOCKED_DIR = "mods-bloqueados"

    /** Forge 1.8.9 recomendado (instalador oficial: forge-1.8.9-11.15.1.2318-1.8.9-installer.jar). */
    private fun forge1890() = ForgeVersion(
        versionName = "11.15.1.2318",
        branch = "1.8.9",
        inherit = GAME_VERSION,
        releaseTime = "",
        hash = null,
        isRecommended = true,
        category = "installer",
        fileVersion = "11.15.1.2318-1.8.9"
    )

    /** O que o instalador do Zalith precisa para criar a versão do ZETTEN. */
    fun downloadInfo() = GameDownloadInfo(
        gameVersion = GAME_VERSION,
        customVersionName = VERSION_NAME,
        forge = forge1890()
    )

    fun versionDir(): File = File(getVersionsHome(), VERSION_NAME)

    /** A versão isolada usa a própria pasta como pasta do jogo (mods, config, options...). */
    fun gameDir(): File = versionDir()

    fun modsDir(): File = VersionFolders.MOD.getDir(gameDir())

    fun isInstalled(): Boolean = VersionsManager.isVersionExists(VERSION_NAME, checkJson = true)

    /**
     * Deixa a versão pronta para jogar. Roda depois de instalar e a cada abertura do app
     * (é rápido quando nada mudou): pasta isolada, mod do ZETTEN atualizado e, uma vez, as
     * escolhas trazidas do app antigo.
     */
    suspend fun prepare(context: Context) = withContext(Dispatchers.IO) {
        val dir = versionDir()
        val config = VersionConfig.parseConfig(dir)
        if (config.isolationType != SettingState.ENABLE) {
            config.isolationType = SettingState.ENABLE
            config.saveWithThrowable()
        }
        installMod(context)
        migrateFromOldApp()
    }

    /** Copia o mod embutido para a pasta mods (só se mudou), tirando versões antigas. */
    private fun installMod(context: Context) {
        val mods = modsDir()
        if (!mods.isDirectory && !mods.mkdirs()) throw IOException("não foi possível criar $mods")
        val target = File(mods, MOD_FILE)
        val assetHash = context.assets.open(MOD_ASSET).use { md5(it) }
        if (target.isFile && target.inputStream().use { md5(it) } == assetHash) return //já é a versão do app

        mods.listFiles { _, name ->
            name.lowercase(Locale.ROOT).startsWith("zetten") && name.endsWith(".jar")
        }?.forEach { it.delete() }
        context.assets.open(MOD_ASSET).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        Logger.info(TAG, "ZETTEN mod installed: $target")
    }

    /**
     * Uma vez: traz do app antigo (mesmo pacote, então a mesma pasta de arquivos) os cosméticos
     * escolhidos, as opções do jogo, a lista de servidores e o OptiFine já importado.
     */
    private fun migrateFromOldApp() {
        val old = File(PathManager.DIR_FILES_EXTERNAL, OLD_APP_INSTANCE)
        val dir = gameDir()
        val marker = File(dir, MIGRATED_MARKER)
        if (!old.isDirectory || marker.exists()) return

        listOf("config/zetten/cosmetics.json", "options.txt", "optionsof.txt", "servers.dat").forEach { path ->
            val from = File(old, path)
            val to = File(dir, path)
            if (from.isFile && !to.exists()) {
                runCatching { from.copyTo(to) }.onFailure { e ->
                    Logger.warning(TAG, "Failed to bring $path from the old app", e)
                }
            }
        }
        if (!hasOptiFine()) {
            File(old, "mods").listFiles { _, name -> looksLikeOptiFineName(name) }
                ?.firstOrNull { looksLikeOptiFine(it) }
                ?.let { jar -> runCatching { jar.copyTo(File(modsDir(), jar.name)) } }
        }
        runCatching { marker.createNewFile() }
        Logger.info(TAG, "Old app data migrated from $old")
    }

    // ------------------------------------------------------------------ mods de fora

    /** Pasta para onde vão os mods que não são do ZETTEN (fora de mods/, então o Forge não carrega). */
    fun blockedModsDir(): File = File(gameDir(), BLOCKED_DIR)

    /**
     * Na versão do ZETTEN só rodam o mod do ZETTEN e o OptiFine. Qualquer outro arquivo em mods/
     * (e em mods/1.8.9, que o Forge também lê) vai para [blockedModsDir]. Roda antes de cada
     * abertura do jogo; o próprio client também se recusa a jogar com mods de fora.
     * @return os nomes dos arquivos tirados
     */
    fun removeForeignMods(): List<String> {
        val mods = modsDir()
        val removed = mutableListOf<String>()
        for (dir in listOf(mods, File(mods, GAME_VERSION))) {
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) return@forEach
                if (dir == mods && f.name == MOD_FILE) return@forEach
                if (dir == mods && looksLikeOptiFineName(f.name) && looksLikeOptiFine(f)) return@forEach
                val out = blockedModsDir()
                out.mkdirs()
                var target = File(out, f.name)
                var n = 1
                while (target.exists()) target = File(out, "${n++}-${f.name}")
                // Move para fora; se não der (outro disco, permissão), apaga
                if (!f.renameTo(target) && !runCatching { f.copyTo(target); f.delete() }.getOrDefault(false)) f.delete()
                removed += f.name
            }
        }
        if (removed.isNotEmpty()) Logger.warning(TAG, "Foreign mods removed: $removed")
        return removed
    }

    // ------------------------------------------------------------------ OptiFine

    fun hasOptiFine(): Boolean = modsDir().listFiles { _, name ->
        name.lowercase(Locale.ROOT).startsWith("optifine") && name.endsWith(".jar")
    }?.isNotEmpty() == true

    /** Nome que parece do OptiFine 1.8.9 (escolha manual de arquivo). */
    fun looksLikeOptiFineName(name: String?): Boolean {
        val n = name?.lowercase(Locale.ROOT) ?: return false
        return n.startsWith("optifine") && n.contains("1.8.9") && n.endsWith(".jar")
    }

    /** Jar do OptiFine: um zip com as classes do OptiFine dentro. */
    fun looksLikeOptiFine(jar: File): Boolean = runCatching {
        ZipFile(jar).use { z ->
            z.getEntry("optifine/OptiFineClassTransformer.class") != null ||
                    z.getEntry("optifine/Installer.class") != null
        }
    }.getOrDefault(false)

    /** Põe [jar] (já validado) na pasta mods com o nome [name], trocando outro OptiFine que houver. */
    fun installOptiFine(jar: File, name: String) {
        val mods = modsDir()
        if (!mods.isDirectory && !mods.mkdirs()) throw IOException("não foi possível criar $mods")
        mods.listFiles { _, n -> n.lowercase(Locale.ROOT).startsWith("optifine") && n.endsWith(".jar") }
            ?.forEach { it.delete() }
        val target = File(mods, name)
        if (!jar.renameTo(target)) {
            jar.copyTo(target, overwrite = true)
            jar.delete()
        }
        Logger.info(TAG, "OptiFine installed: $target")
    }

    /**
     * Copia o OptiFine escolhido pelo jogador (seletor de arquivos) para a pasta mods.
     * @return false se o arquivo não parece o OptiFine 1.8.9
     */
    suspend fun importOptiFine(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val name = displayName(context, uri)
        if (!looksLikeOptiFineName(name)) return@withContext false
        val tmp = File(PathManager.DIR_CACHE, "optifine-import.jar")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IOException("arquivo vazio")
        if (!looksLikeOptiFine(tmp)) {
            tmp.delete()
            return@withContext false
        }
        installOptiFine(tmp, name!!)
        true
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    // ------------------------------------------------------------------ util

    private fun md5(input: InputStream): String {
        val digest = MessageDigest.getInstance("MD5")
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
