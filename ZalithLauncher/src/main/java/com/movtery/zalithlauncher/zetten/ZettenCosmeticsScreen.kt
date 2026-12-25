/*
 * ZETTEN — versão modificada não oficial do Zalith Launcher 2 (GPL-3.0).
 * Este arquivo é do ZETTEN; o resto do app é do Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery e contribuidores).
 */

package com.movtery.zalithlauncher.zetten

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "ZettenCosmetics"

private data class CosmeticItem(
    val id: String,
    val slot: String,
    val name: String,
    @param:DrawableRes val image: Int
)

/**
 * Cosméticos do ZETTEN. Grava `config/zetten/cosmetics.json` na pasta da versão do ZETTEN — o
 * mesmo arquivo (e formato) que o client lê e que o launcher do PC escreve. Os ids batem com o
 * `CosmeticCatalog` do client.
 */
object ZettenCosmetics {
    /**
     * Bandana tem lugar próprio: dá para usar junto com chifres, auréola ou orelhas. "pet2" é o Liebe quando a
     * Bell também está equipada: os únicos pets que se usam juntos. "aura" é o efeito no pé.
     */
    val SLOTS = listOf("cape", "wings", "head", "headband", "pet", "badge", "pet2", "aura")
    private const val BELL = "pet_bell"
    private const val LIEBE = "pet_nix"

    /** Padrão de quem nunca escolheu (igual ao do jogo e do launcher do PC). */
    val DEFAULTS = listOf("cape_white_girl", "wings_black", "", "", "", "badge", "", "")

    private const val INVENTORY_URL = "https://zetten-cloud.zetten-cloud.workers.dev/inventory"

    /** Contas originais donas do ZETTEN (as mesmas do launcher do PC, do jogo e do servidor). */
    private val OWNERS = setOf("b6db5f9866c1405e8a6f3b0f60795419", "dbaed144aca3407f9ab132fbf0a04c8c")

    /** Conta dona: tem todos os itens (inclusive os que o servidor ainda não conhece). */
    fun isOwner(account: Account?): Boolean =
        account != null && account.isMicrosoftAccount() && account.profileId.replace("-", "").lowercase() in OWNERS

    /** Todos os itens do catálogo do app. */
    fun allItems(): Set<String> = CATALOG.map { it.id }.toSet()

    fun file(): File = File(ZettenSetup.gameDir(), "config/zetten/cosmetics.json")

    internal fun isValid(id: String, slot: String) = CATALOG.any { it.id == id && it.slot == slot.removeSuffix("2") }

    /** Só a Bell e o Liebe valem juntos (a Bell em primeiro); com outro pet, o segundo sai. */
    private fun withPets(equipped: List<String>, pet: String, pet2: String): List<String> {
        val pair = setOf(pet, pet2) == setOf(BELL, LIEBE)
        return equipped.toMutableList().also {
            it[SLOTS.indexOf("pet")] = if (pair) BELL else pet.ifEmpty { pet2 }
            it[SLOTS.indexOf("pet2")] = if (pair) LIEBE else ""
        }
    }

    /** O que fica equipado depois de tocar no item: põe, ou tira se ele já estava. */
    fun toggled(equipped: List<String>, id: String, slot: String): List<String> {
        val i = SLOTS.indexOf(slot)
        if (slot != "pet") return equipped.toMutableList().also { it[i] = if (equipped[i] == id) "" else id }
        val worn = listOf(equipped[i], equipped[SLOTS.indexOf("pet2")])
        if (id in worn) return withPets(equipped, worn.first { it != id }, "")
        val mate = when (id) {
            BELL -> LIEBE
            LIEBE -> BELL
            else -> null
        }
        return withPets(equipped, id, if (mate != null && mate in worn) mate else "")
    }

    /** Lê as escolhas; arquivo faltando ou inválido = padrão. */
    fun load(): List<String> {
        val equipped = DEFAULTS.toMutableList()
        val f = file()
        if (!f.isFile) return equipped
        runCatching {
            val o = JSONObject(f.readText())
            SLOTS.forEachIndexed { i, slot ->
                if (!o.has(slot)) return@forEachIndexed
                val v = o.get(slot)
                equipped[i] = if (v is Boolean) {
                    if (v) "badge" else "" //formato antigo do ícone: true/false
                } else {
                    v.toString().takeIf { isValid(it, slot) } ?: ""
                }
            }
            //até a 2.1.0 a bandana ficava em "head": vai para o lugar dela
            val head = o.optString("head")
            if (!o.has("headband") && isValid(head, "headband")) equipped[SLOTS.indexOf("headband")] = head
        }.onFailure { e ->
            Logger.warning(TAG, "Invalid cosmetics.json, using defaults", e)
        }
        return withPets(equipped, equipped[SLOTS.indexOf("pet")], equipped[SLOTS.indexOf("pet2")])
    }

    /** Grava trocando o arquivo inteiro de uma vez (o jogo pode estar lendo ao mesmo tempo). */
    fun save(equipped: List<String>) {
        val o = JSONObject().put("version", 1)
        SLOTS.forEachIndexed { i, slot -> o.put(slot, equipped[i]) }
        val f = file()
        val dir = f.parentFile!!
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("pasta $dir")
        val tmp = File(dir, "cosmetics.json.app.tmp")
        tmp.writeText(o.toString(2))
        if (!tmp.renameTo(f)) throw IOException("não deu para gravar $f")
    }

    /** Itens da conta (o admin dá pelo nick). O ícone do ZETTEN é de todos. */
    suspend fun fetchOwned(nick: String): Set<String> = withContext(Dispatchers.IO) {
        val owned = mutableSetOf("badge")
        runCatching {
            val c = URL(INVENTORY_URL).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 8_000
                c.readTimeout = 10_000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(JSONObject().put("name", nick).toString().toByteArray()) }
                if (c.responseCode == 200) {
                    val items: JSONArray? = JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
                        .optJSONArray("owned")
                    for (i in 0 until (items?.length() ?: 0)) owned.add(items!!.optString(i))
                }
            } finally {
                c.disconnect()
            }
        }.onFailure { e ->
            Logger.warning(TAG, "Inventory unavailable", e)
        }
        owned
    }
}

/** id, slot, nome, imagem */
private val CATALOG = listOf(
    CosmeticItem("cape_white_girl", "cape", "White Girl", R.drawable.zetten_cos_preview_cape_white_girl),
    CosmeticItem("cape_natsuki", "cape", "Natsuki", R.drawable.zetten_cos_preview_cape_natsuki),
    CosmeticItem("cape_scorpion_tail", "cape", "Scorpion tail", R.drawable.zetten_cos_preview_cape_scorpion_tail),
    CosmeticItem("cape_ghost_face", "cape", "Ghost Face", R.drawable.zetten_cos_preview_cape_ghost_face),
    CosmeticItem("cape_neon_oni", "cape", "Neon Oni", R.drawable.zetten_cos_preview_cape_neon_oni),
    CosmeticItem("cape_aoi", "cape", "Aoi", R.drawable.zetten_cos_preview_cape_aoi),
    CosmeticItem("cape_akuma", "cape", "Quinta Folha", R.drawable.zetten_cos_preview_cape_akuma),
    CosmeticItem("cape_sunflower", "cape", "Girassol 39", R.drawable.zetten_cos_preview_cape_sunflower),
    CosmeticItem("cape_nap", "cape", "Soneca", R.drawable.zetten_cos_preview_cape_nap),
    CosmeticItem("cape_red_cloud", "cape", "Nuvem Vermelha", R.drawable.zetten_cos_preview_cape_red_cloud),
    CosmeticItem("cape_greed", "cape", "Avareza", R.drawable.zetten_cos_preview_cape_greed),
    CosmeticItem("cape_clover", "cape", "Clover", R.drawable.zetten_cos_preview_cape_clover),
    CosmeticItem("cape_neymar", "cape", "Neymar", R.drawable.zetten_cos_preview_cape_neymar),
    CosmeticItem("cape_custom", "cape", "Capa Personalizada", R.drawable.zetten_cos_preview_cape_custom),
    CosmeticItem("wings_black", "wings", "Asas pretas", R.drawable.zetten_cos_wing_black),
    CosmeticItem("wings_angel", "wings", "Asas de Anjo", R.drawable.zetten_cos_wing_angel),
    CosmeticItem("wings_demon", "wings", "Asas Demoníacas", R.drawable.zetten_cos_wing_demon),
    CosmeticItem("wings_cherub", "wings", "Asas de Querubim", R.drawable.zetten_cos_wing_cherub),
    CosmeticItem("wings_wind", "wings", "Asas do Vento", R.drawable.zetten_cos_wing_wind),
    CosmeticItem("headband_jesus", "headband", "Bandana 100% Jesus", R.drawable.zetten_cos_preview_headband_jesus),
    CosmeticItem("headband_zetten", "headband", "Bandana 絶天", R.drawable.zetten_cos_preview_headband_zetten),
    CosmeticItem("headband_akuma", "headband", "Bandana Akuma", R.drawable.zetten_cos_preview_headband_akuma),
    CosmeticItem("horns_black", "head", "Chifres", R.drawable.zetten_cos_preview_horns_black),
    CosmeticItem("halo_gold", "head", "Auréola Dourada", R.drawable.zetten_cos_preview_halo_gold),
    CosmeticItem("ears_bunny", "head", "Orelhas de Coelho", R.drawable.zetten_cos_preview_ears_bunny),
    CosmeticItem("pet_mini", "pet", "Mini Você", R.drawable.zetten_cos_preview_pet_mini),
    CosmeticItem("pet_bat", "pet", "Morcego", R.drawable.zetten_cos_preview_pet_bat),
    CosmeticItem("pet_bell", "pet", "Bell", R.drawable.zetten_cos_preview_pet_bell),
    CosmeticItem("pet_nix", "pet", "Liebe", R.drawable.zetten_cos_preview_pet_nix),
    CosmeticItem("aura_wind", "aura", "Aura de Vento", R.drawable.zetten_cos_preview_aura_wind),
    CosmeticItem("aura_feather", "aura", "Aura de Pena", R.drawable.zetten_cos_preview_aura_feather),
    CosmeticItem("aura_heart", "aura", "Aura de Coração", R.drawable.zetten_cos_preview_aura_heart),
    CosmeticItem("badge", "badge", "ZETTEN", R.drawable.zetten_cos_badge),
    CosmeticItem("badge_tiktok", "badge", "TikTok", R.drawable.zetten_cos_badge_tiktok),
    CosmeticItem("badge_youtube", "badge", "YouTube", R.drawable.zetten_cos_badge_youtube),
    CosmeticItem("badge_owner", "badge", "Dono", R.drawable.zetten_cos_badge_owner), //só as contas donas têm
)

private val SLOT_NAMES = listOf(
    R.string.zetten_cos_slot_cape,
    R.string.zetten_cos_slot_wings,
    R.string.zetten_cos_slot_head,
    R.string.zetten_cos_slot_headband,
    R.string.zetten_cos_slot_pet,
    R.string.zetten_cos_slot_badge,
    R.string.zetten_cos_slot_pet, //"pet2" não tem itens próprios
    R.string.zetten_cos_slot_aura
)

@Composable
fun ZettenCosmeticsScreen(
    backStackViewModel: ScreenBackStackViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var equipped by remember { mutableStateOf(ZettenCosmetics.DEFAULTS) }
    LaunchedEffect(Unit) {
        equipped = withContext(Dispatchers.IO) { ZettenCosmetics.load() }
    }

    //null = ainda verificando
    var owned by remember { mutableStateOf<Set<String>?>(null) }
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val nick = account?.username
    val owner = ZettenCosmetics.isOwner(account)
    LaunchedEffect(nick, owner) {
        owned = when {
            owner -> ZettenCosmetics.allItems()
            nick.isNullOrBlank() -> setOf("badge")
            else -> ZettenCosmetics.fetchOwned(nick)
        }
    }

    fun toggle(slot: String, id: String) {
        val before = equipped
        val after = ZettenCosmetics.toggled(before, id, slot)
        equipped = after
        scope.launch {
            try {
                withContext(Dispatchers.IO) { ZettenCosmetics.save(after) }
            } catch (e: Exception) {
                equipped = before
                Toast.makeText(
                    context,
                    context.getString(R.string.zetten_cos_save_failed, e.message.toString()),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    BaseScreen(
        screenKey = NormalNavKey.ZettenCosmetics,
        currentKey = backStackViewModel.mainScreen.currentKey
    ) { isVisible ->
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.zetten_cos_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.alpha(0.8f)
                )

                //Só aparece o que a conta tem (igual ao jogo e ao launcher do PC)
                val have = owned
                if (have == null) {
                    Text(
                        text = stringResource(R.string.zetten_cos_checking),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 18.dp).alpha(0.7f)
                    )
                }
                val mine = CATALOG.filter { item ->
                    item.id == "badge" || have?.contains(item.id) == true || item.id in equipped
                }
                if (have != null && mine.none { it.id != "badge" }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, ZettenColors.Border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.zetten_cos_empty_title), color = ZettenColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            stringResource(R.string.zetten_cos_empty_sub), color = ZettenColors.Muted, fontSize = 12.5.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                ZettenCosmetics.SLOTS.forEachIndexed { slotIndex, slot ->
                    val slotItems = mine.filter { it.slot == slot }
                    if (slotItems.isEmpty()) return@forEachIndexed
                    Text(
                        text = stringResource(SLOT_NAMES[slotIndex]).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        modifier = Modifier
                            .padding(top = 16.dp, bottom = 8.dp)
                            .alpha(0.7f)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(end = 12.dp)
                    ) {
                        items(slotItems, key = { it.id }) { item ->
                            val on = item.id in equipped
                            CosmeticCard(
                                item = item,
                                equipped = on,
                                locked = false,
                                checking = false,
                                onClick = { toggle(slot, item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CosmeticCard(
    item: CosmeticItem,
    equipped: Boolean,
    locked: Boolean,
    checking: Boolean,
    onClick: () -> Unit
) {
    BackgroundCard(
        modifier = Modifier
            .width(170.dp)
            .alpha(if (locked) 0.6f else 1f),
        border = if (equipped) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(item.image),
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (equipped) {
                    Text(
                        text = stringResource(R.string.zetten_cos_equipped),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            val label = when {
                locked && checking -> R.string.zetten_cos_checking
                locked -> R.string.zetten_cos_locked
                equipped -> R.string.zetten_cos_unequip
                else -> R.string.zetten_cos_equip
            }
            if (locked || equipped) {
                OutlinedButton(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    MarqueeText(text = stringResource(label))
                }
            } else {
                Button(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    MarqueeText(text = stringResource(label))
                }
            }
        }
    }
}
