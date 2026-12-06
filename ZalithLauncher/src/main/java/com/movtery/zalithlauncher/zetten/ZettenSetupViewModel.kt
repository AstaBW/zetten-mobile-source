/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.game.GameInstaller
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.components.AppAlertDialog
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.ProgressDialog
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.TitleTaskFlowDialog
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ZettenSetupVM"

sealed interface ZettenSetupOperation {
    data object None : ZettenSetupOperation
    /** A versão do ZETTEN ainda não está instalada: oferece instalar */
    data object AskInstall : ZettenSetupOperation
    /** Instalando (Minecraft 1.8.9 + Forge) */
    data object Installing : ZettenSetupOperation
    data class InstallError(val message: String) : ZettenSetupOperation
    /** Falta o OptiFine: oferece baixar pela página oficial ou escolher o arquivo */
    data object AskOptiFine : ZettenSetupOperation
    /** Página oficial do OptiFine aberta */
    data object OptiFinePage : ZettenSetupOperation
    data object OptiFineDownloading : ZettenSetupOperation
}

/**
 * Primeira abertura e manutenção da versão do ZETTEN: instala "ZETTEN 1.8.9" se faltar, mantém o
 * mod do ZETTEN atualizado e pede o OptiFine enquanto ele não estiver instalado.
 */
class ZettenSetupViewModel : ViewModel() {
    var operation by mutableStateOf<ZettenSetupOperation>(ZettenSetupOperation.None)
    var installer by mutableStateOf<GameInstaller?>(null)
        private set

    private companion object {
        /** "Agora não" vale até fechar o app */
        var installDeclinedThisRun = false
        var optiFineDeclinedThisRun = false
    }

    /**
     * Uma vez por tela (ViewModel), não por processo: ao sair com "voltar" o Android mantém o processo
     * vivo, e com a marca no companion o app reaberto não oferecia mais a instalação.
     */
    private var startedThisRun = false

    /** Mantém a tela ligada durante a instalação (definido pela tela principal) */
    var keepScreen: (Boolean) -> Unit = {}

    /** Ao abrir o app. */
    fun onAppStart(context: Context) {
        if (startedThisRun) return
        startedThisRun = true
        viewModelScope.launch {
            VersionsManager.waitForRefresh()
            if (ZettenSetup.isInstalled()) {
                prepareAndContinue(context, select = VersionsManager.currentVersion.value == null)
            } else if (!installDeclinedThisRun) {
                operation = ZettenSetupOperation.AskInstall
            }
        }
    }

    fun declineInstall() {
        installDeclinedThisRun = true
        operation = ZettenSetupOperation.None
    }

    /** Botão "Instalar" da tela inicial e "Tentar de novo": instala, ou volta a mostrar a instalação em andamento. */
    fun installNow(context: Context) {
        installDeclinedThisRun = false
        if (installer != null) {
            operation = ZettenSetupOperation.Installing
            return
        }
        install(context, onStart = { keepScreen(true) }, onStop = { keepScreen(false) })
    }

    override fun onCleared() {
        if (installer != null) keepScreen(false)
        super.onCleared()
    }

    fun install(context: Context, onStart: () -> Unit, onStop: () -> Unit) {
        if (installer != null) return
        operation = ZettenSetupOperation.Installing
        onStart()
        installer = GameInstaller(context, ZettenSetup.downloadInfo(), viewModelScope).also {
            it.installGame(
                onInstalled = {
                    installer = null
                    onStop()
                    viewModelScope.launch { prepareAndContinue(context, select = true) }
                },
                onError = { th ->
                    installer = null
                    onStop()
                    Logger.error(TAG, "Failed to install ZETTEN", th)
                    operation = ZettenSetupOperation.InstallError(shortReason(th))
                },
                onGameAlreadyInstalled = {
                    installer = null
                    onStop()
                    viewModelScope.launch { prepareAndContinue(context, select = true) }
                }
            )
        }
    }

    /** Motivo curto para o jogador (a lista de arquivos que falharam fica só no log). */
    private fun shortReason(th: Throwable): String {
        val msg = th.localizedMessage ?: th.message ?: return th::class.java.simpleName
        val lines = msg.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.firstOrNull()?.startsWith("Failed downloads") == true) {
            val n = lines.size - 1
            return if (n == 1) "Faltou baixar 1 arquivo do jogo." else "Faltou baixar $n arquivos do jogo."
        }
        return lines.firstOrNull()?.take(200) ?: th::class.java.simpleName
    }

    fun cancelInstall() {
        installer?.cancelInstall()
        installer = null
        operation = ZettenSetupOperation.None
    }

    private suspend fun prepareAndContinue(context: Context, select: Boolean) {
        try {
            ZettenSetup.prepare(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "Failed to prepare ZETTEN", e)
            Toast.makeText(context, context.getString(R.string.zetten_setup_failed, e.message.toString()), Toast.LENGTH_LONG).show()
        }
        if (select) VersionsManager.refresh("[ZETTEN] setup", ZettenSetup.VERSION_NAME)
        nextStep()
    }

    private suspend fun nextStep() {
        val hasOptiFine = withContext(Dispatchers.IO) { ZettenSetup.hasOptiFine() }
        operation = if (!hasOptiFine && !optiFineDeclinedThisRun) {
            ZettenSetupOperation.AskOptiFine
        } else {
            ZettenSetupOperation.None
        }
    }

    fun declineOptiFine() {
        optiFineDeclinedThisRun = true
        operation = ZettenSetupOperation.None
    }

    fun downloadOptiFine(context: Context, url: String, userAgent: String?, cookies: String?) {
        operation = ZettenSetupOperation.OptiFineDownloading
        viewModelScope.launch {
            try {
                OptiFineDownloader.download(url, userAgent, cookies)
                Toast.makeText(context, R.string.zetten_optifine_ok, Toast.LENGTH_LONG).show()
                operation = ZettenSetupOperation.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to download OptiFine", e)
                Toast.makeText(context, context.getString(R.string.zetten_optifine_failed, e.message.toString()), Toast.LENGTH_LONG).show()
                operation = ZettenSetupOperation.AskOptiFine
            }
        }
    }

    fun importOptiFine(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                if (ZettenSetup.importOptiFine(context, uri)) {
                    Toast.makeText(context, R.string.zetten_optifine_ok, Toast.LENGTH_LONG).show()
                    operation = ZettenSetupOperation.None
                } else {
                    Toast.makeText(context, R.string.zetten_optifine_wrong, Toast.LENGTH_LONG).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to import OptiFine", e)
                Toast.makeText(context, context.getString(R.string.zetten_optifine_failed, e.message.toString()), Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
fun ZettenSetupOperation(
    viewModel: ZettenSetupViewModel,
    onKeepScreen: (Boolean) -> Unit
) {
    val context = LocalContext.current
    SideEffect { viewModel.keepScreen = onKeepScreen }
    val pickOptiFine = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importOptiFine(context, uri)
    }

    when (val operation = viewModel.operation) {
        is ZettenSetupOperation.None -> {}
        is ZettenSetupOperation.AskInstall -> {
            SimpleAlertDialog(
                title = stringResource(R.string.zetten_install_title),
                text = stringResource(R.string.zetten_install_message),
                confirmText = stringResource(R.string.zetten_install_now),
                dismissText = stringResource(R.string.zetten_later),
                onConfirm = {
                    viewModel.install(
                        context = context,
                        onStart = { onKeepScreen(true) },
                        onStop = { onKeepScreen(false) }
                    )
                },
                onDismiss = { viewModel.declineInstall() }
            )
        }
        is ZettenSetupOperation.Installing -> {
            val installer = viewModel.installer
            if (installer != null) {
                val tasks by installer.tasksFlow.collectAsStateWithLifecycle()
                val log by installer.logOutput.collectAsStateWithLifecycle()
                if (tasks.isNotEmpty()) {
                    TitleTaskFlowDialog(
                        title = stringResource(R.string.zetten_install_title),
                        tasks = tasks,
                        onCancel = {
                            viewModel.cancelInstall()
                            onKeepScreen(false)
                        },
                        logOutput = log
                    )
                }
            }
        }
        is ZettenSetupOperation.InstallError -> {
            SimpleAlertDialog(
                title = stringResource(R.string.zetten_install_failed_title),
                text = stringResource(R.string.zetten_install_failed, operation.message),
                confirmText = stringResource(R.string.zetten_install_retry),
                dismissText = stringResource(R.string.zetten_later),
                dismissByDialog = false,
                onConfirm = { viewModel.installNow(context) },
                onDismiss = { viewModel.operation = ZettenSetupOperation.None }
            )
        }
        is ZettenSetupOperation.AskOptiFine -> {
            AppAlertDialog(
                onDismissRequest = {},
                title = { Text(text = stringResource(R.string.zetten_optifine_title)) },
                text = { Text(text = stringResource(R.string.zetten_optifine_message)) },
                confirmButton = {
                    Button(onClick = { viewModel.operation = ZettenSetupOperation.OptiFinePage }) {
                        MarqueeText(text = stringResource(R.string.zetten_optifine_download))
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { viewModel.declineOptiFine() }) {
                            MarqueeText(text = stringResource(R.string.zetten_later))
                        }
                        TextButton(onClick = { pickOptiFine.launch(arrayOf("*/*")) }) {
                            MarqueeText(text = stringResource(R.string.zetten_optifine_pick))
                        }
                    }
                }
            )
        }
        is ZettenSetupOperation.OptiFinePage -> {
            OptiFinePageDialog(
                onDownload = { url, userAgent, cookies ->
                    viewModel.downloadOptiFine(context, url, userAgent, cookies)
                },
                onNotOfficial = {
                    Toast.makeText(context, R.string.zetten_optifine_wrong, Toast.LENGTH_LONG).show()
                },
                onDismiss = { viewModel.operation = ZettenSetupOperation.AskOptiFine }
            )
        }
        is ZettenSetupOperation.OptiFineDownloading -> {
            ProgressDialog(
                title = stringResource(R.string.zetten_optifine_title),
                text = stringResource(R.string.zetten_optifine_downloading)
            )
        }
    }
}
