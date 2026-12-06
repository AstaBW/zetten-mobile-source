/*
 * ZETTEN — modificação do Zalith Launcher 2 (GPL-3.0). Veja ZETTEN.md na raiz do projeto.
 *
 * Tela inicial e barra lateral no mesmo visual do launcher do PC (launcher/src/renderer).
 */
package com.movtery.zalithlauncher.zetten

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.getAccountTypeName
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Mesmas cores do launcher do PC (styles.css). */
object ZettenColors {
    val Bg = Color(0xFF090909)
    val Panel = Color(0xFF0D0D0D)
    val Surface = Color(0xFF141414)
    val Surface2 = Color(0xFF191919)
    val Card2 = Color(0xFF0F0F0F)
    val Border = Color(0xFF242424)
    val BorderStrong = Color(0xFF343434)
    val Text = Color(0xFFF3F3F3)
    val Muted = Color(0xFFA0A0A0)
    val Faint = Color(0xFF636363)
    val Ok = Color(0xFF4ADE80)
    val Warn = Color(0xFFFBBF24)
}

enum class ZettenPage { HOME, COSMETICS, ACCOUNTS, SETTINGS, OTHER }

// ------------------------------------------------------------------ barra lateral

@Composable
fun ZettenSidebar(
    page: ZettenPage,
    onHome: () -> Unit,
    onCosmetics: () -> Unit,
    onAccounts: () -> Unit,
    onSettings: () -> Unit,
    onFolder: () -> Unit,
    onCredits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(200.dp)
            .background(ZettenColors.Panel)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // marca
        Row(
            modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.zetten_logo),
                contentDescription = null,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(5.dp))
            )
            Text("ZETTEN", color = ZettenColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 3.4.sp)
            Text("CLIENT", color = ZettenColors.Faint, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp, letterSpacing = 3.sp)
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            NavItem(painterResource(R.drawable.ic_home_filled), "Início", page == ZettenPage.HOME, onHome)
            NavItem(painterResource(R.drawable.ic_zetten_cosmetics), "Cosméticos", page == ZettenPage.COSMETICS, onCosmetics)
            NavLabel("CONTA")
            NavItem(painterResource(R.drawable.ic_person_filled), "Contas", page == ZettenPage.ACCOUNTS, onAccounts)
            NavItem(painterResource(R.drawable.ic_settings_filled), "Configurações", page == ZettenPage.SETTINGS, onSettings)
            NavItem(painterResource(R.drawable.ic_folder_filled), "Pasta do jogo", false, onFolder)
        }

        // conta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, ZettenColors.Border, RoundedCornerShape(12.dp))
                .background(ZettenColors.Surface)
                .clickable(onClick = onAccounts)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val acc = account
            if (acc != null) {
                PlayerFace(account = acc, avatarSize = 28.dp)
            } else {
                Icon(painterResource(R.drawable.ic_person_filled), null, tint = ZettenColors.Muted, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = acc?.username ?: "Adicionar conta",
                    color = ZettenColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (acc != null) getAccountTypeName(acc) else "Toque para entrar",
                    color = ZettenColors.Faint, fontSize = 11.sp, maxLines = 1
                )
            }
        }

        //aviso exigido pelos termos adicionais (GPL-3.0 secao 7) do Zalith Launcher 2;
        //tocar abre os créditos e licenças (direitos autorais que não podem ser removidos)
        Text(
            text = "v${ZettenUpdater.currentVersion} · Versão modificada não oficial do Zalith Launcher 2 · Créditos",
            color = ZettenColors.Faint, fontSize = 9.5.sp, lineHeight = 12.sp,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onCredits)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun NavLabel(text: String) {
    Text(
        text = text, color = ZettenColors.Faint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 4.dp)
    )
}

@Composable
private fun NavItem(icon: Painter, text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0x12FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        val color = if (selected) ZettenColors.Text else ZettenColors.Muted
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, color = color, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

// ------------------------------------------------------------------ tela inicial

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Boa madrugada"
        h < 12 -> "Bom dia"
        h < 18 -> "Boa tarde"
        else -> "Boa noite"
    }
}

@Composable
fun ZettenHomeScreen(
    onLaunchGame: (Version?) -> Unit,
    toAccounts: () -> Unit,
    toCosmetics: () -> Unit,
    openFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val refreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()
    val zetten = versions.find { it.getVersionName() == ZettenSetup.VERSION_NAME && it.isValid() }
    val context = LocalContext.current
    // o mesmo ViewModel da MainActivity (by viewModels()), que mostra os diálogos da instalação
    val setup: ZettenSetupViewModel? = (LocalActivity.current as? ComponentActivity)?.let { activity ->
        viewModel(viewModelStoreOwner = activity)
    }

    val equipped by produceState(0, zetten) {
        value = withContext(Dispatchers.IO) { runCatching { ZettenCosmetics.load().count { it.isNotEmpty() } }.getOrDefault(0) }
    }
    val optifine by produceState<Boolean?>(null, zetten) {
        value = withContext(Dispatchers.IO) { runCatching { ZettenSetup.hasOptiFine() }.getOrNull() }
    }

    val acc = account
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZettenColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        // destaque
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 170.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color(0x12FFFFFF), RoundedCornerShape(20.dp))
        ) {
            Image(
                painter = painterResource(R.drawable.zetten_bg_waves),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().alpha(0.9f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.horizontalGradient(listOf(Color(0xF0090909), Color(0xB0090909), Color(0x40090909))))
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF090909)), startY = 120f))
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 26.dp, vertical = 22.dp)
            ) {
                Text(greeting() + (acc?.let { ", ${it.username}" } ?: ""), color = ZettenColors.Muted, fontSize = 13.sp)
                Text(
                    "ZETTEN", color = ZettenColors.Text, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 3.4.sp, lineHeight = 52.sp, modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    "Client PvP para Minecraft. Toque em Jogar — o app baixa, verifica e otimiza tudo.",
                    color = Color(0xFFC9C9C9), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).width(420.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // jogar
            ZCard(modifier = Modifier.weight(1f), title = "JOGAR") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .border(1.dp, Color(0xB0FFFFFF), RoundedCornerShape(13.dp))
                        .background(Color(0xFF161616))
                        .padding(horizontal = 15.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ZettenSetup.VERSION_NAME, color = ZettenColors.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Tag("PVP")
                    }
                    Text("A versão do ZETTEN, com OptiFine e os mods do client.", color = ZettenColors.Muted, fontSize = 12.5.sp)
                    Text("Forge · Minecraft 1.8.9", color = ZettenColors.Faint, fontSize = 11.5.sp)
                }

                val installing = setup?.installer != null
                val needsInstall = !refreshing && zetten == null && setup != null
                val status = when {
                    refreshing -> "Carregando…"
                    installing -> "Instalando o ZETTEN… toque para ver o progresso."
                    zetten == null -> "O ZETTEN ainda não está instalado. Toque em Instalar."
                    acc == null -> "Adicione uma conta para jogar."
                    else -> ""
                }

                Button(
                    onClick = {
                        when {
                            needsInstall -> setup?.installNow(context)
                            acc == null -> toAccounts()
                            else -> onLaunchGame(zetten)
                        }
                    },
                    enabled = !refreshing && (zetten != null || acc == null || needsInstall),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0A0A0A),
                        disabledContainerColor = Color(0xFF2A2A2A),
                        disabledContentColor = ZettenColors.Muted
                    )
                ) {
                    Icon(painterResource(R.drawable.ic_play_arrow_filled), null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            installing -> "INSTALANDO…"
                            needsInstall -> "INSTALAR"
                            acc == null -> "ENTRAR NA CONTA"
                            else -> "JOGAR"
                        },
                        fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.4.sp
                    )
                }
                if (status.isNotEmpty()) {
                    Text(status, color = ZettenColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }

            Column(modifier = Modifier.width(290.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ZCard(modifier = Modifier.fillMaxWidth(), title = "STATUS") {
                    StatusItem(R.drawable.ic_person_filled, "Conta", acc?.let { "${it.username} · ${getAccountTypeName(it)}" } ?: "Nenhuma", null)
                    StatusItem(R.drawable.ic_zetten_cosmetics, "Cosméticos", "$equipped equipados", null)
                    StatusItem(
                        R.drawable.ic_settings_filled, "OptiFine",
                        when (optifine) { true -> "Instalado"; false -> "Baixa ao jogar"; null -> "…" },
                        if (optifine == true) ZettenColors.Ok else ZettenColors.Warn
                    )
                    StatusItem(R.drawable.ic_home_filled, "App", "v${ZettenUpdater.currentVersion}", null)
                }
                ZCard(modifier = Modifier.fillMaxWidth(), title = "ATALHOS") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton("Cosméticos", onClick = toCosmetics)
                        SmallButton("Contas", onClick = toAccounts)
                        SmallButton("Pasta", onClick = openFolder)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .border(1.dp, ZettenColors.Border, RoundedCornerShape(15.dp))
            .background(ZettenColors.Surface)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Text(
            title, color = ZettenColors.Faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        content()
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text, color = ZettenColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x10FFFFFF))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
private fun StatusItem(icon: Int, label: String, value: String, valueColor: Color?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Icon(painterResource(icon), null, tint = ZettenColors.Muted, modifier = Modifier.size(16.dp))
        Text(label, color = ZettenColors.Text, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(
            value, color = valueColor ?: ZettenColors.Muted, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = ZettenColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(BorderStroke(1.dp, ZettenColors.BorderStrong), RoundedCornerShape(8.dp))
            .background(ZettenColors.Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    )
}
