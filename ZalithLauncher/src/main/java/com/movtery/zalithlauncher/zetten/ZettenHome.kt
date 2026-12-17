/*
 * ZETTEN — modificação do Zalith Launcher 2 (GPL-3.0). Veja ZETTEN.md na raiz do projeto.
 *
 * Tela inicial e barra lateral no mesmo visual do launcher do PC (launcher/src/renderer).
 */
package com.movtery.zalithlauncher.zetten

import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import com.movtery.zalithlauncher.utils.network.openLink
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

/** Link do Discord do ZETTEN (o mesmo do launcher do PC). */
const val ZETTEN_DISCORD = "https://discord.gg/vFxeCNruM9"

/**
 * Barra lateral só com ícones (como a do launcher do PC). No celular não tem "passar o mouse",
 * então cada ícone leva o nome pequeno embaixo. A barrinha branca desliza até a página aberta.
 */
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
    val activity = LocalActivity.current
    val context = LocalContext.current

    val items = listOf(
        Triple(ZettenPage.HOME, R.drawable.ic_home_filled, "Início") to onHome,
        Triple(ZettenPage.COSMETICS, R.drawable.ic_zetten_cosmetics, "Cosméticos") to onCosmetics,
        Triple(ZettenPage.ACCOUNTS, R.drawable.ic_person_filled, "Contas") to onAccounts,
        Triple(ZettenPage.SETTINGS, R.drawable.ic_settings_filled, "Ajustes") to onSettings,
        Triple(ZettenPage.OTHER, R.drawable.ic_folder_filled, "Pasta") to onFolder,
    )
    val selected = items.indexOfFirst { it.first.first == page && page != ZettenPage.OTHER }
    val indicatorY by animateDpAsState(
        targetValue = (selected.coerceAtLeast(0) * (RAIL_ITEM + RAIL_GAP).value).dp + (RAIL_ITEM - 22.dp) / 2,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "zetten-nav"
    )
    val indicatorAlpha by animateFloatAsState(if (selected >= 0) 1f else 0f, label = "zetten-nav-alpha")

    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(76.dp)
                .background(ZettenColors.Panel)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.zetten_logo),
                contentDescription = "ZETTEN",
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.height(18.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // barrinha da página aberta (desliza)
                Box(
                    modifier = Modifier
                        .offset(y = indicatorY)
                        .alpha(indicatorAlpha)
                        .width(3.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                        .background(Color.White)
                )
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(RAIL_GAP)
                ) {
                    items.forEachIndexed { i, (info, onClick) ->
                        RailItem(painterResource(info.second), info.third, i == selected, onClick = onClick)
                    }
                }
            }

            // Discord
            RailItem(painterResource(R.drawable.ic_zetten_discord), "Discord", false, tint = Color(0xFF8B93FF)) {
                runCatching { activity?.openLink(ZETTEN_DISCORD) }.onFailure {
                    Toast.makeText(context, R.string.zetten_cos_toast_discord, Toast.LENGTH_SHORT).show()
                }
            }
            // créditos e licenças (aviso exigido pelos termos do Zalith Launcher 2)
            RailItem(painterResource(R.drawable.ic_info_outlined), "Créditos", false, onClick = onCredits)
            Spacer(Modifier.height(6.dp))
            // conta
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, if (page == ZettenPage.ACCOUNTS) ZettenColors.BorderStrong else ZettenColors.Border, RoundedCornerShape(12.dp))
                    .background(ZettenColors.Surface)
                    .clickable(onClick = onAccounts),
                contentAlignment = Alignment.Center
            ) {
                val acc = account
                if (acc != null) {
                    PlayerFace(account = acc, avatarSize = 28.dp)
                } else {
                    Icon(painterResource(R.drawable.ic_person_filled), "Contas", tint = ZettenColors.Muted, modifier = Modifier.size(22.dp))
                }
            }
            Text(
                "v${ZettenUpdater.currentVersion}", color = ZettenColors.Faint, fontSize = 9.5.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        // borda da barra
        Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(ZettenColors.Border))
    }
}

private val RAIL_ITEM = 56.dp
private val RAIL_GAP = 6.dp

@Composable
private fun RailItem(icon: Painter, text: String, selected: Boolean, tint: Color? = null, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Color(0x16FFFFFF) else Color.Transparent, label = "zetten-rail-bg")
    val color by animateColorAsState(
        tint ?: if (selected) ZettenColors.Text else ZettenColors.Muted, label = "zetten-rail-fg"
    )
    Column(
        modifier = Modifier
            .size(width = 60.dp, height = RAIL_ITEM)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, text, tint = color, modifier = Modifier.size(21.dp))
        Text(
            text, color = if (selected) ZettenColors.Text else ZettenColors.Faint, fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
            modifier = Modifier.padding(top = 3.dp)
        )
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
    val activity = LocalActivity.current
    val installing = setup?.installer != null
    val needsInstall = !refreshing && zetten == null && setup != null
    val status = when {
        refreshing -> "Carregando…"
        installing -> "Instalando o ZETTEN… toque para ver o progresso."
        zetten == null -> "O ZETTEN ainda não está instalado. Toque em Instalar."
        acc == null -> "Adicione uma conta para jogar."
        else -> ""
    }
    val play = {
        when {
            needsInstall -> setup?.installNow(context)
            acc == null -> toAccounts()
            else -> onLaunchGame(zetten)
        }
        Unit
    }

    // entrada da página: sobe e aparece (como no launcher do PC)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enter by animateFloatAsState(if (shown) 1f else 0f, animationSpec = tween(380), label = "zetten-home-in")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZettenColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp)
            .graphicsLayer { alpha = enter; translationY = (1f - enter) * 24f }
    ) {
        // destaque: saudação, nome e JOGAR à esquerda; a capa da versão à direita
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(22.dp))
                .background(ZettenColors.Panel)
        ) {
            Image(
                painter = painterResource(R.drawable.zetten_bg_waves),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().alpha(0.55f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.horizontalGradient(listOf(Color(0xF7090909), Color(0xC8090909), Color(0x80090909))))
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(greeting() + (acc?.let { ", ${it.username}" } ?: ""), color = ZettenColors.Muted, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "ZETTEN", color = ZettenColors.Text, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp, lineHeight = 48.sp
                        )
                        Text(
                            "CLIENT", color = ZettenColors.Faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp,
                            modifier = Modifier.padding(bottom = 9.dp)
                        )
                    }
                    Text(
                        "Client PvP para Minecraft. Toque em Jogar — o app baixa, verifica e otimiza tudo.",
                        color = Color(0xFFC9C9C9), fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp)
                    )
                    Button(
                        onClick = play,
                        enabled = !refreshing && (zetten != null || acc == null || needsInstall),
                        modifier = Modifier.padding(top = 16.dp).fillMaxWidth().height(58.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0A0A0A),
                            disabledContainerColor = Color(0xFF2A2A2A),
                            disabledContentColor = ZettenColors.Muted
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 1.dp)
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
                            fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp
                        )
                    }
                    if (status.isNotEmpty()) {
                        Text(status, color = ZettenColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                VersionPoster(onClick = play)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ZCard(modifier = Modifier.weight(1f), title = "STATUS") {
                StatusItem(R.drawable.ic_person_filled, "Conta", acc?.let { "${it.username} · ${getAccountTypeName(it)}" } ?: "Nenhuma", null)
                StatusItem(R.drawable.ic_zetten_cosmetics, "Cosméticos", "$equipped equipados", null)
                StatusItem(
                    R.drawable.ic_settings_filled, "OptiFine",
                    when (optifine) { true -> "Instalado"; false -> "Baixa ao jogar"; null -> "…" },
                    if (optifine == true) ZettenColors.Ok else ZettenColors.Warn
                )
                StatusItem(R.drawable.ic_home_filled, "App", "v${ZettenUpdater.currentVersion}", null)
                Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Cosméticos", onClick = toCosmetics)
                    SmallButton("Contas", onClick = toAccounts)
                    SmallButton("Pasta", onClick = openFolder)
                }
            }
            DiscordCard(modifier = Modifier.width(300.dp)) { runCatching { activity?.openLink(ZETTEN_DISCORD) } }
        }

        //aviso exigido pelos termos adicionais (GPL-3.0 secao 7) do Zalith Launcher 2
        Text(
            text = "ZETTEN v${ZettenUpdater.currentVersion} · Versão modificada não oficial do Zalith Launcher 2 · créditos e licenças no ícone ⓘ da barra",
            color = ZettenColors.Faint, fontSize = 10.sp, lineHeight = 13.sp,
            modifier = Modifier.padding(top = 14.dp, start = 4.dp)
        )
    }
}

/** Capa da versão no estilo "pôster" (como no launcher do PC). */
@Composable
private fun VersionPoster(onClick: () -> Unit) {
    Column(modifier = Modifier.width(190.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, Color(0xCCFFFFFF), RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
        ) {
            Image(
                painter = painterResource(R.drawable.zetten_cover_189),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD0000000)), startY = 160f))
            )
            Text(
                "PVP", color = Color(0xFF0A0A0A), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(9.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Row(modifier = Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ZettenSetup.VERSION_NAME, color = ZettenColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
                Text("OptiFine · Minecraft 1.8.9", color = ZettenColors.Faint, fontSize = 11.sp, maxLines = 1)
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.White)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_play_arrow_filled), "Jogar", tint = Color(0xFF0A0A0A), modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Cartão do Discord oficial (como no launcher do PC). */
@Composable
private fun DiscordCard(modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .border(1.dp, Color(0x335865F2), RoundedCornerShape(15.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF15162A), ZettenColors.Surface)))
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_zetten_discord), null, tint = Color(0xFF5865F2), modifier = Modifier.size(24.dp))
            }
            Column {
                Text("Discord Oficial", color = ZettenColors.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("discord.gg/vFxeCNruM9", color = ZettenColors.Faint, fontSize = 11.5.sp)
            }
        }
        Text(
            "Suporte rápido, novos cosméticos, changelogs e sorteios.",
            color = ZettenColors.Muted, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 12.dp)
        )
        Button(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(42.dp),
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0A0A0A))
        ) {
            Icon(painterResource(R.drawable.ic_zetten_discord), null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Entrar no Discord", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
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
