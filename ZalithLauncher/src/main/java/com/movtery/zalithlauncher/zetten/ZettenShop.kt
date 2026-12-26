/*
 * ZETTEN — modificação do Zalith Launcher 2 (GPL-3.0). Veja ZETTEN.md na raiz do projeto.
 *
 * O que a tela inicial busca na internet: a vitrine da loja (a mesma do site e do launcher do PC) e as
 * novidades da última versão.
 */
package com.movtery.zalithlauncher.zetten

import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private const val TAG = "ZettenShop"
private val PT_BR = Locale("pt", "BR")

/** Um item na vitrine. Preços em centavos; [was] é o preço sem promoção (0 = sem promoção). */
internal data class ShelfItem(val item: CosmeticItem, val price: Int = 0, val was: Int = 0)

/** Um "anúncio" da vitrine: promoção, pacote ou destaques. */
internal data class ShelfSlide(
    val title: String,
    val items: List<ShelfItem>,
    val badge: String = "",
    val price: Int = 0,
    val was: Int = 0,
    val until: Long = 0,
)

internal object ZettenShop {
    private const val LIST_URL = "https://zetten-cloud.zetten-cloud.workers.dev/shop/list"
    private const val SITE = "https://zettenclient.com.br/#/loja"
    private const val KEEP_MS = 5 * 60_000L

    private var cached: List<ShelfSlide> = emptyList()
    private var cachedAt = 0L

    /** Categoria da loja do site de cada lugar do boneco. */
    fun link(slot: String? = null): String = when (slot) {
        "cape" -> "Capa"
        "wings" -> "Asas"
        "head" -> "Cabe%C3%A7a"
        "headband" -> "Bandana"
        "pet" -> "Pet"
        "aura" -> "Aura"
        "badge" -> "%C3%8Dcone"
        "emote" -> "Emote"
        else -> null
    }?.let { "$SITE?f=$it" } ?: SITE

    fun money(cents: Int): String = NumberFormat.getCurrencyInstance(PT_BR).format(cents / 100.0)

    fun timeLeft(until: Long, now: Long): String {
        val s = maxOf(0L, (until - now) / 1000)
        val d = s / 86400
        val h = s % 86400 / 3600
        val m = s % 3600 / 60
        return if (d > 0) "${d}d ${h}h ${m}min" else String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s % 60)
    }

    /** Os anúncios, do mais chamativo para o mais simples. Sem internet ou loja fechada = lista vazia. */
    suspend fun slides(): List<ShelfSlide> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cached.isNotEmpty() && now - cachedAt in 0 until KEEP_MS) return@withContext cached
        runCatching { parse(JSONObject(request(LIST_URL, "{}"))) }
            .onSuccess {
                cached = it
                cachedAt = now
            }
            .onFailure { Logger.warning(TAG, "Shop unavailable", it) }
            .getOrDefault(cached)
    }

    private fun percentOff(price: Int, list: Int) = if (list > price && list > 0) ((1 - price.toDouble() / list) * 100).roundToInt() else 0

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun parse(shop: JSONObject): List<ShelfSlide> {
        if (!shop.optBoolean("open")) return emptyList()

        class Product(val shelf: ShelfItem, val until: Long, val featured: Boolean) {
            val off: Int = percentOff(shelf.price, shelf.was)
        }

        val products = shop.optJSONArray("products").objects().mapNotNull { p ->
            val item = ZettenCosmetics.find(p.optString("item")) ?: return@mapNotNull null
            val price = p.optInt("price")
            val list = p.optInt("listPrice", price)
            Product(ShelfItem(item, price, if (list > price) list else 0), p.optLong("saleUntil"), p.optBoolean("featured"))
        }
        val slides = mutableListOf<ShelfSlide>()

        val sales = products.filter { it.off > 0 }
        if (sales.isNotEmpty()) {
            slides += ShelfSlide(
                title = "Até ${sales.maxOf { it.off }}% off",
                items = sales.take(4).map { it.shelf },
                until = sales.filter { it.until > 0 }.minOfOrNull { it.until } ?: 0
            )
        }
        shop.optJSONArray("bundles").objects().forEach { b ->
            val ids = b.optJSONArray("items") ?: return@forEach
            val items = (0 until ids.length()).mapNotNull { ZettenCosmetics.find(ids.optString(it)) }
            if (items.size < 2) return@forEach
            val price = b.optInt("price")
            val list = b.optInt("listPrice", price)
            val off = percentOff(price, list)
            slides += ShelfSlide(
                title = "Pacote ${b.optString("name")}",
                items = items.take(4).map { ShelfItem(it) },
                badge = if (off > 0) "-$off%" else "",
                price = price,
                was = if (off > 0) list else 0
            )
        }
        val featured = products.filter { it.featured && it.off == 0 }
        if (featured.isNotEmpty()) slides += ShelfSlide("Novidades na loja", featured.take(4).map { it.shelf })
        if (slides.isEmpty() && products.isNotEmpty()) {
            slides += ShelfSlide("Cosméticos ZETTEN", products.take(4).map { it.shelf })
        }
        return slides
    }
}

/** As novidades da última versão (o texto da release pública). */
internal data class ZettenNews(val version: String, val date: String, val notes: String) {
    companion object {
        private const val LATEST_URL = "https://api.github.com/repos/AstaBW/zetten-updates/releases/latest"
        private var cached: ZettenNews? = null

        suspend fun latest(): ZettenNews? = cached ?: withContext(Dispatchers.IO) {
            runCatching {
                val r = JSONObject(request(LATEST_URL))
                val day = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .parse(r.getString("published_at"))
                ZettenNews(
                    version = r.getString("tag_name").removePrefix("v"),
                    date = day?.let { SimpleDateFormat("d 'de' MMMM 'de' yyyy", PT_BR).format(it) } ?: "",
                    //o aviso do código-fonte no fim é da release, não é novidade
                    notes = r.optString("body").replace("\r\n", "\n").substringBefore("\n\nApp do celular:")
                        .trim().removePrefix("Novidades:").trim()
                )
            }
                .onSuccess { cached = it }
                .onFailure { Logger.warning(TAG, "Release notes unavailable", it) }
                .getOrNull()
        }
    }
}

/** GET, ou POST quando tem [body]. Só textos pequenos. */
private fun request(url: String, body: String? = null): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 8_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "ZETTEN-Mobile")
        if (body != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                out.write(buffer, 0, n)
                if (out.size() > 512 * 1024) throw IOException("resposta grande demais")
            }
            String(out.toByteArray(), Charsets.UTF_8)
        }
    } finally {
        c.disconnect()
    }
}
