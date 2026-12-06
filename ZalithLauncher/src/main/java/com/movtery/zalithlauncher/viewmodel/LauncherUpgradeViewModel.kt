/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

/*
 * Modificado pelo ZETTEN: o app verifica e instala as versões do ZETTEN
 * (github.com/AstaBW/zetten-updates), não as do Zalith Launcher.
 */

package com.movtery.zalithlauncher.viewmodel

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.ProgressDialog
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.upgrade.TooFrequentOperationException
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.zetten.ZettenUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "LauncherUpgradeVM"

sealed interface LauncherUpgradeOperation {
    data object None : LauncherUpgradeOperation
    /** Há versão nova do ZETTEN: pergunta se quer atualizar */
    data class Upgrade(val version: String) : LauncherUpgradeOperation
    /** Baixando o APK novo */
    data class Downloading(val version: String, val progress: Int) : LauncherUpgradeOperation
    /** O download falhou */
    data class Failed(val message: String) : LauncherUpgradeOperation
}

class LauncherUpgradeViewModel : ViewModel() {
    var operation by mutableStateOf<LauncherUpgradeOperation>(LauncherUpgradeOperation.None)

    private val checkMutex = Mutex()
    private var lastManualCheck = 0L

    private companion object {
        /** Já verificou nesta abertura do app ("Agora não" vale até fechar o app) */
        var checkedThisRun = false
    }

    private suspend fun fetchLatest(): String? = runCatching {
        ZettenUpdater.fetchLatestVersion()
    }.getOrElse { e ->
        if (e is CancellationException) throw e
        //Sem internet, GitHub fora ou ainda sem release: tenta na próxima abertura
        Logger.warning(TAG, "Failed to check for ZETTEN update", e)
        null
    }

    /**
     * Ao abrir o app: confere em segundo plano e, se houver versão nova, mostra o aviso.
     */
    fun checkOnAppStart(
        onIsLatest: suspend () -> Unit = {}
    ) {
        if (checkedThisRun) return
        checkedThisRun = true
        viewModelScope.launch {
            val latest = fetchLatest() ?: return@launch
            if (ZettenUpdater.isNewer(latest, ZettenUpdater.currentVersion)) {
                Logger.info(TAG, "ZETTEN update: ${ZettenUpdater.currentVersion} -> $latest")
                operation = LauncherUpgradeOperation.Upgrade(latest)
            } else {
                onIsLatest()
            }
        }
    }

    /**
     * O jogador tocou em "verificar atualizações" nas configurações.
     * @return false se não deu para verificar
     */
    suspend fun checkManually(
        onInProgress: suspend () -> Unit = {},
        onIsLatest: suspend () -> Unit = {}
    ): Boolean {
        return checkMutex.withLock {
            val now = System.currentTimeMillis()
            if (now >= lastManualCheck && now - lastManualCheck < 5_000L) throw TooFrequentOperationException()
            lastManualCheck = now

            onInProgress()
            val latest = fetchLatest()
            if (latest != null) {
                if (ZettenUpdater.isNewer(latest, ZettenUpdater.currentVersion)) {
                    withContext(Dispatchers.Main) {
                        operation = LauncherUpgradeOperation.Upgrade(latest)
                    }
                } else {
                    onIsLatest()
                }
            }
            latest != null
        }
    }

    /**
     * "Atualizar": baixa o APK e abre o instalador do Android (o jogador só confirma).
     */
    fun update(activity: Activity, version: String) {
        viewModelScope.launch {
            operation = LauncherUpgradeOperation.Downloading(version, 0)
            try {
                val apk = ZettenUpdater.download(activity.applicationContext, version) { pct ->
                    withContext(Dispatchers.Main) {
                        operation = LauncherUpgradeOperation.Downloading(version, pct)
                    }
                }
                if (activity.isFinishing || activity.isDestroyed) {
                    operation = LauncherUpgradeOperation.None
                    return@launch
                }
                operation = if (ZettenUpdater.install(activity, apk)) {
                    LauncherUpgradeOperation.None
                } else {
                    //Foi permitir "instalar apps": ao voltar, "Atualizar" instala o APK já baixado
                    LauncherUpgradeOperation.Upgrade(version)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warning(TAG, "Failed to download ZETTEN update", e)
                operation = LauncherUpgradeOperation.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}

@Composable
fun LauncherUpgradeOperation(
    operation: LauncherUpgradeOperation,
    onChanged: (LauncherUpgradeOperation) -> Unit,
    onUpdate: (version: String) -> Unit
) {
    when (operation) {
        is LauncherUpgradeOperation.None -> {}
        is LauncherUpgradeOperation.Upgrade -> {
            SimpleAlertDialog(
                title = stringResource(R.string.zetten_update_title, operation.version),
                text = stringResource(R.string.zetten_update_message, ZettenUpdater.currentVersion, operation.version),
                confirmText = stringResource(R.string.zetten_update_now),
                dismissText = stringResource(R.string.zetten_later),
                onConfirm = { onUpdate(operation.version) },
                onDismiss = { onChanged(LauncherUpgradeOperation.None) }
            )
        }
        is LauncherUpgradeOperation.Downloading -> {
            ProgressDialog(
                title = stringResource(R.string.zetten_update_title, operation.version),
                text = stringResource(R.string.zetten_update_downloading, operation.progress)
            )
        }
        is LauncherUpgradeOperation.Failed -> {
            SimpleAlertDialog(
                title = stringResource(R.string.zetten_update_failed_title),
                text = stringResource(R.string.zetten_update_failed, operation.message),
                onDismiss = { onChanged(LauncherUpgradeOperation.None) }
            )
        }
    }
}
