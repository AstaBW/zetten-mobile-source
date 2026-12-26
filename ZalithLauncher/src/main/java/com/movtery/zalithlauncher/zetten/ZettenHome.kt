/*
 * ZETTEN — modificação do Zalith Launcher 2 (GPL-3.0). Veja ZETTEN.md na raiz do projeto.
 *
 * Topo e tela inicial no mesmo visual do launcher do PC (launcher/src/renderer) e do site.
 */
package com.movtery.zalithlauncher.zetten

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.getAccountTypeName
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import com.movtery.zalithlauncher.utils.network.openLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class ZettenPage { HOME, COSMETICS, ACCOUNTS, SETTINGS, OTHER }

/** Link do Discord do ZETTEN (o mesmo do launcher do PC). */
const val ZETTEN_DISCORD = "https://discord.gg/vFxeCNruM9"

// ------------------------------------------------------------------ topo

/** O topo do app: a marca, as páginas (a aberta leva o risco inclinado), os atalhos e a conta. */
@Composable
fun ZettenTopBar(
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

    Column(modifier = modifier.fillMaxWidth().background(ZettenColors.Bg)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(50.dp)) {
            val wide = maxWidth >= 780.dp
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable(role = Role.Button, onClickLabel = "Início", onClick = onHome),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_zetten_mark), "ZETTEN", tint = ZettenColors.Text,
                        modifier = Modifier.width(20.dp).height(30.dp)
                    )
                    if (wide) ZettenWord(Modifier.width(80.dp).height(16.dp))
                }
                Spacer(Modifier.width(if (wide) 24.dp else 14.dp))
                // com a letra do Android aumentada os nomes podem não caber: dá para arrastar
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(if (wide) 10.dp else 2.dp)
                ) {
                    TopLink("Início", page == ZettenPage.HOME, onHome)
                    TopLink("Cosméticos", page == ZettenPage.COSMETICS, onCosmetics)
                    TopLink("Contas", page == ZettenPage.ACCOUNTS, onAccounts)
                    TopLink("Ajustes", page == ZettenPage.SETTINGS, onSettings)
                }
                TopIcon(R.drawable.ic_zetten_discord, "Discord") {
                    runCatching { activity?.openLink(ZETTEN_DISCORD) }.onFailure {
                        Toast.makeText(context, R.string.zetten_cos_toast_discord, Toast.LENGTH_SHORT).show()
                    }
                }
                TopIcon(R.drawable.ic_folder_filled, "Pasta do jogo", onFolder)
                // créditos e licenças (aviso exigido pelos termos do Zalith Launcher 2)
                TopIcon(R.drawable.ic_info_outlined, "Créditos e licenças", onCredits)
                AccountChip(account = account, showName = wide, onClick = onAccounts)
            }
        }
        ZettenRule()
    }
}

@Composable
private fun TopLink(text: String, selected: Boolean, onClick: () -> Unit) {
    val line by animateFloatAsState(if (selected) 1f else 0f, tween(250), label = "zetten-link")
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .drawBehind {
                if (line <= 0f) return@drawBehind
                val side = 4.dp.toPx()
                val thick = 4.dp.toPx()
                val slant = 6.dp.toPx()
                val bottom = size.height - 7.dp.toPx()
                val right = side + (size.width - side * 2) * line
                drawPath(
                    Path().apply {
                        moveTo(side, bottom)
                        lineTo(side + slant, bottom - thick)
                        lineTo(right, bottom - thick)
                        lineTo(maxOf(side, right - slant), bottom)
                        close()
                    },
                    ZettenColors.Text
                )
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (selected) ZettenColors.Text else ZettenColors.Muted,
            fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
        )
    }
}

@Composable
private fun TopIcon(@DrawableRes icon: Int, name: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), name, tint = ZettenColors.Text, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun AccountChip(account: Account?, showName: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .padding(start = 6.dp)
            .height(38.dp)
            .clip(shape)
            .border(1.dp, ZettenColors.Line, shape)
            .clickable(role = Role.Button, onClickLabel = "Contas", onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (account != null) {
            PlayerFace(account = account, avatarSize = 26.dp)
        } else {
            Icon(painterResource(R.drawable.ic_person_filled), "Contas", tint = ZettenColors.Muted, modifier = Modifier.size(24.dp))
        }
        if (showName) {
            Text(
                account?.username ?: "Entrar", color = ZettenColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 84.dp).padding(end = 5.dp)
            )
        }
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
    val activity = LocalActivity.current
    // o mesmo ViewModel da MainActivity (by viewModels()), que mostra os diálogos da instalação
    val setup: ZettenSetupViewModel? = (activity as? ComponentActivity)?.let { viewModel(viewModelStoreOwner = it) }

    val equipped by produceState(0, zetten) {
        value = withContext(Dispatchers.IO) { runCatching { ZettenCosmetics.load().count { it.isNotEmpty() } }.getOrDefault(0) }
    }
    val optifine by produceState<Boolean?>(null, zetten) {
        value = withContext(Dispatchers.IO) { runCatching { ZettenSetup.hasOptiFine() }.getOrNull() }
    }
    val shelf by produceState(emptyList<ShelfSlide>()) { value = ZettenShop.slides() }
    val news by produceState<ZettenNews?>(null) { value = ZettenNews.latest() }

    val acc = account
    val installing = setup?.installer != null
    val needsInstall = !refreshing && zetten == null && setup != null
    val status = when {
        refreshing -> "Carregando…"
        installing -> "Instalando o ZETTEN. Toque no botão para ver o progresso."
        zetten == null -> "O ZETTEN ainda não está instalado neste celular."
        acc == null -> "Adicione uma conta para jogar."
        else -> "O app baixa, confere e otimiza tudo antes de abrir."
    }
    val label = when {
        installing -> "INSTALANDO"
        needsInstall -> "INSTALAR"
        acc == null -> "ENTRAR"
        else -> "JOGAR"
    }
    val play: () -> Unit = {
        when {
            needsInstall -> setup?.installNow(context)
            acc == null -> toAccounts()
            else -> onLaunchGame(zetten)
        }
    }
    val openShop: (String?) -> Unit = { slot -> runCatching { activity?.openLink(ZettenShop.link(slot)) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZettenColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(modifier = Modifier.weight(1.15f)) {
                ZettenCutWord(Modifier.padding(horizontal = 5.dp).fillMaxWidth(.6f).aspectRatio(5f))
                Text(
                    greeting() + (acc?.let { ", ${it.username}." } ?: "."), style = displayStyle(21.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp)
                )
                Text(
                    status, color = ZettenColors.Muted, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2,
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                )
                Spacer(Modifier.weight(1f))
                PlayButton(
                    label = label,
                    enabled = !refreshing && (zetten != null || acc == null || needsInstall),
                    onClick = play
                )
            }
            VersionPoster(modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 190.dp))
        }

        if (shelf.isNotEmpty()) Shelf(shelf, openShop)

        ZettenRule(Modifier.padding(top = 26.dp, bottom = 18.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            News(news, Modifier.weight(1f))
            Column(modifier = Modifier.width(260.dp)) {
                StatusLine("Conta", acc?.let { "${it.username} · ${getAccountTypeName(it)}" } ?: "Nenhuma", first = true)
                StatusLine("Cosméticos", if (equipped == 1) "1 em uso" else "$equipped em uso")
                StatusLine("OptiFine", when (optifine) { true -> "Instalado"; false -> "Baixa ao jogar"; null -> "…" })
                StatusLine("App", "v${ZettenUpdater.currentVersion}")
                Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ZettenButton("Cosméticos", toCosmetics, Modifier.weight(1f))
                    ZettenButton("Pasta", openFolder, Modifier.weight(1f))
                }
                ZettenButton(
                    "Entrar no Discord", { runCatching { activity?.openLink(ZETTEN_DISCORD) } },
                    Modifier.fillMaxWidth().padding(top = 8.dp), primary = true, icon = R.drawable.ic_zetten_discord
                )
            }
        }

        //aviso exigido pelos termos adicionais (GPL-3.0 secao 7) do Zalith Launcher 2
        Text(
            text = "ZETTEN v${ZettenUpdater.currentVersion} · Versão modificada não oficial do Zalith Launcher 2 · créditos e licenças no ícone ⓘ do topo",
            color = ZettenColors.Muted, fontSize = 11.sp, lineHeight = 14.sp,
            modifier = Modifier.padding(top = 22.dp)
        )
    }
}

/** O botão grande: o que ele faz à esquerda e a versão à direita. */
@Composable
private fun PlayButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = if (enabled) ZettenColors.Bg else ZettenColors.Muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) ZettenColors.Text else ZettenColors.Soft)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_play_arrow_filled), null, tint = ink, modifier = Modifier.size(24.dp))
        Text(label, style = displayStyle(20.sp, ink), maxLines = 1, modifier = Modifier.padding(start = 10.dp).weight(1f))
        Text("1.8.9", style = numberStyle(24.sp, ink), maxLines = 1)
    }
}

/** A versão num pôster, com a placa branca cortada na diagonal. */
@Composable
private fun VersionPoster(modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(16.dp)).background(ZettenColors.Tile)) {
        Image(
            painter = painterResource(R.drawable.zetten_cover_189),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().drawWithContent {
                drawContent()
                val plate = Path().apply {
                    moveTo(0f, size.height * .72f)
                    lineTo(size.width, size.height * .50f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(plate, ZettenColors.Text)
            }
        )
        Row(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("PvP · OptiFine", color = ZettenColors.Bg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("1.8.9", style = numberStyle(40.sp, ZettenColors.Bg), maxLines = 1)
        }
    }
}

/** Vitrine da loja: gira a cada 8 s, só enquanto o Início está aberto. */
@Composable
private fun Shelf(slides: List<ShelfSlide>, openShop: (String?) -> Unit) {
    var turn by remember(slides) { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(slides) {
        var seconds = 0
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
            if (slides.size > 1 && ++seconds % 8 == 0) turn = (turn + 1) % slides.size
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        ZettenRule(Modifier.padding(top = 26.dp, bottom = 16.dp))
        Crossfade(targetState = turn, animationSpec = tween(250), label = "zetten-shelf") { i ->
            val slide = slides[i.coerceIn(slides.indices)]
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // o título e o preço ficam com toda a sobra, e o botão encosta na direita
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            slide.title, style = displayStyle(24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (slide.badge.isNotEmpty()) Badge(slide.badge)
                        if (slide.price > 0) Price(slide.price, slide.was, 21)
                        if (slide.until > now) {
                            Text("Termina em ${ZettenShop.timeLeft(slide.until, now)}", color = ZettenColors.Muted, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    ZettenButton("Ver a loja", { openShop(null) })
                }
                Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    slide.items.forEach { shelf ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button, onClickLabel = "Ver na loja") { openShop(shelf.item.slot) }
                        ) {
                            ZettenTile(
                                shelf.item.image, Modifier.fillMaxWidth().height(138.dp), photo = shelf.item.slot == "emote"
                            )
                            Row(modifier = Modifier.padding(top = 7.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        shelf.item.name, color = ZettenColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    Text(slotName(shelf.item.slot), color = ZettenColors.Muted, fontSize = 12.sp, maxLines = 1)
                                }
                                if (shelf.price > 0) Price(shelf.price, shelf.was, 16, stacked = true)
                            }
                        }
                    }
                }
            }
        }
        if (slides.size > 1) {
            Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                slides.indices.forEach { i ->
                    Box(
                        Modifier
                            .width(if (i == turn) 34.dp else 18.dp)
                            .height(4.dp)
                            .background(if (i == turn) ZettenColors.Text else ZettenColors.Tile)
                    )
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    Text(
        text, color = ZettenColors.Bg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(ZettenColors.Text).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
private fun Price(price: Int, was: Int, size: Int, stacked: Boolean = false) {
    val old: @Composable () -> Unit = {
        if (was > 0) {
            Text(
                ZettenShop.money(was), style = numberStyle((size - 3).sp, ZettenColors.Muted),
                textDecoration = TextDecoration.LineThrough, maxLines = 1, softWrap = false
            )
        }
    }
    val current: @Composable () -> Unit = { Text(ZettenShop.money(price), style = numberStyle(size.sp), maxLines = 1, softWrap = false) }
    if (stacked) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) { current(); old() }
    } else {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) { current(); old() }
    }
}

/** O que mudou na última versão. Sem internet, fica o convite para o Discord. */
@Composable
private fun News(news: ZettenNews?, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(news?.version ?: ZettenUpdater.currentVersion, style = numberStyle(58.sp), maxLines = 1, softWrap = false)
        Column(modifier = Modifier.weight(1f)) {
            Text("Novidades", style = displayStyle(17.sp))
            if (news != null) {
                Text(news.date, color = ZettenColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Text(
                news?.notes ?: "As novidades de cada versão também saem no Discord do ZETTEN.",
                color = ZettenColors.Muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 11, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, first: Boolean = false) {
    if (!first) ZettenRule(color = ZettenColors.Line)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(label, color = ZettenColors.Muted, fontSize = 13.sp, maxLines = 1)
        Text(
            value, color = ZettenColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f)
        )
    }
}
