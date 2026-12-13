/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * Converte layouts de controle do PojavLauncher (o formato do app ZETTEN antigo: mControlDataList,
 * mDrawerDataList, mJoystickDataList) para o formato de camadas do Zalith. As posições do Pojav são
 * expressões (${screen_width}, px(), abs()...), então a conversão calcula tudo para o tamanho de
 * tela do aparelho onde roda e grava em porcentagem.
 */
package com.movtery.zalithlauncher.zetten

import android.content.Context
import android.content.res.Resources
import com.movtery.inputmap.keycodes.ControlEventKeycode
import com.movtery.layer_controller.layout.ControlLayout
import com.movtery.layer_controller.layout.loadLayoutFromString
import com.movtery.layer_controller.utils.saveToFile
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object ZettenPojavControls {
    private const val TAG = "ZettenPojavControls"

    /** Arquivo do controle padrão do Pojav já convertido (dentro de control_layouts). */
    const val DEFAULT_FILE_NAME = "zetten_pojav_padrao.json"
    private const val MARKER = ".zetten_pojav_importado_v3"
    private const val PREVIOUS_MARKER = ".zetten_pojav_importado_v2"
    private const val ASSET = "pojav_default.json"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** É um layout do Pojav (e não do Zalith)? */
    fun isPojavLayout(text: String): Boolean = runCatching {
        val obj = json.parseToJsonElement(text).jsonObject
        obj.containsKey("mControlDataList") && !obj.containsKey("editorVersion")
    }.getOrDefault(false)

    /**
     * Na primeira vez: cria o controle padrão do Pojav, traz os layouts do app antigo
     * (pasta controlmap, que fica no mesmo lugar porque o pacote é o mesmo) e deixa o padrão do
     * Pojav selecionado. Depois disso não mexe mais (o usuário pode trocar ou apagar à vontade).
     *
     * Quem já tinha importado (marcador v2) ganha uma vez os botões "Atacar" e "Usar": o padrão
     * é refeito, e os layouts trazidos do app antigo também, se não foram mexidos no editor
     * desde a importação. A escolha de layout da pessoa fica como está.
     */
    suspend fun installOnce(context: Context) {
        val dir = PathManager.DIR_CONTROL_LAYOUTS
        val marker = File(dir, MARKER)
        if (marker.exists()) return
        val previous = File(dir, PREVIOUS_MARKER)
        val upgrade = previous.isFile
        val importedAt = previous.lastModified()
        dir.mkdirs()
        val (w, h, density) = screen()

        val defaultFile = File(dir, DEFAULT_FILE_NAME)
        // o padrão também só é refeito se não foi editado depois da importação
        val keepDefault = upgrade && defaultFile.isFile && defaultFile.lastModified() > importedAt + 60_000
        val okDefault = keepDefault || runCatching {
            val text = context.assets.open(ASSET).use { it.readBytes().decodeToString() }
            convert(text, "Pojav (padrão)", w, h, density).saveToFile(defaultFile)
        }.onFailure { Logger.warning(TAG, "Falhou ao converter o controle padrão do Pojav", it) }.isSuccess

        val oldDir = File(PathManager.DIR_FILES_EXTERNAL, "controlmap")
        oldDir.listFiles()?.filter { it.isFile && it.extension.equals("json", true) }?.forEach { old ->
            // o default antigo é igual ao que acabamos de criar
            // (TMP_IMPORT_FILE é sobra de uma importação que o Pojav não terminou)
            if (old.nameWithoutExtension in setOf("default", "new_default", "TMP_IMPORT_FILE")) return@forEach
            runCatching {
                val text = old.readText()
                if (!isPojavLayout(text)) return@forEach
                val out = File(dir, "zetten_pojav_" + old.nameWithoutExtension.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(40) + ".json")
                // na atualização: só refaz o que ninguém editou depois de importar (1 min de folga)
                val untouched = upgrade && out.isFile && out.lastModified() <= importedAt + 60_000
                if (!out.exists() || untouched) convert(text, old.nameWithoutExtension, w, h, density).saveToFile(out)
            }.onFailure { Logger.warning(TAG, "Falhou ao importar ${old.name}", it) }
        }

        // se falhou, tenta de novo na próxima abertura
        if (okDefault) {
            if (!upgrade) ControlSettings.controlLayout.save(defaultFile.name)
            runCatching { marker.writeText("1") }
        }
    }

    /** Converte um layout do Pojav usando o tamanho da tela deste aparelho. */
    fun convertForThisDevice(text: String, name: String): ControlLayout {
        val (w, h, density) = screen()
        return convert(text, name, w, h, density)
    }

    private fun screen(): Triple<Int, Int, Float> {
        val m = Resources.getSystem().displayMetrics
        // o jogo roda deitado: largura = lado maior
        return Triple(max(m.widthPixels, m.heightPixels), min(m.widthPixels, m.heightPixels), m.density)
    }

    // ---------------------------------------------------------------- conversão

    private class Placed(val data: JsonObject, val x: Double, val y: Double, val w: Double, val h: Double)

    fun convert(text: String, name: String, screenW: Int, screenH: Int, density: Float): ControlLayout {
        val root = json.parseToJsonElement(text).jsonObject
        val ctx = Ctx(screenW.toDouble(), screenH.toDouble(), density.toDouble(), root.num("scaledAt") ?: 100.0)

        val styles = LinkedHashMap<String, JsonObject>() // chave visual -> estilo
        val mainButtons = mutableListOf<JsonObject>()
        val drawerLayers = mutableListOf<JsonObject>()
        val joysticks = mutableListOf<JsonObject>()
        val mainUuid = id(12)
        val hideGuiButtons = mutableListOf<JsonObject>()

        root["mControlDataList"]?.jsonArray?.forEach { el ->
            val p = ctx.place(el.jsonObject) ?: return@forEach
            val isHideGui = p.data.keycodes().contains(-2)
            val b = button(p, ctx, styles, if (isHideGui) emptyList() else null) ?: return@forEach
            if (isHideGui) hideGuiButtons += b else mainButtons += b
        }

        // Botões de clique: sem eles, no celular não dá para defender (ou comer) e bater ao mesmo
        // tempo — o toque na tela é um clique rápido. Layouts que não têm ganham "Atacar" e "Usar"
        // na lateral direita (dá para mover no editor).
        val allCodes = (root["mControlDataList"]?.jsonArray.orEmpty() +
                root["mDrawerDataList"]?.jsonArray.orEmpty().flatMap { it.jsonObject["buttonProperties"]?.jsonArray.orEmpty() })
            .flatMap { (it as? JsonObject)?.keycodes().orEmpty() }
        val clickSize = 69.6 * ctx.density
        val midY = ctx.h / 2 - clickSize / 2
        if (-4 !in allCodes) {
            mouseButton("Usar", -4, ctx.w - clickSize - ctx.margin * 4, midY, clickSize)?.let {
                button(it, ctx, styles, null)?.let { b -> mainButtons += b }
            }
        }
        if (-3 !in allCodes) {
            mouseButton("Atacar", -3, ctx.w - clickSize * 2 - ctx.margin * 6, midY, clickSize)?.let {
                button(it, ctx, styles, null)?.let { b -> mainButtons += b }
            }
        }

        root["mDrawerDataList"]?.jsonArray?.forEach { el ->
            val drawer = el.jsonObject
            val props = drawer["properties"]?.jsonObject ?: return@forEach
            val dp = ctx.place(props) ?: return@forEach
            val layerUuid = id(12)
            val orientation = drawer["orientation"]?.jsonPrimitive?.content ?: "FREE"
            val margin = ctx.margin
            val subs = mutableListOf<JsonObject>()
            drawer["buttonProperties"]?.jsonArray?.forEachIndexed { i, sub ->
                val so = sub.jsonObject
                val placed = if (orientation == "FREE") ctx.place(so) else {
                    val n = i + 1
                    val (x, y) = when (orientation) {
                        "RIGHT" -> dp.x + (dp.w + margin) * n to dp.y
                        "LEFT" -> dp.x - (dp.w + margin) * n to dp.y
                        "UP" -> dp.x to dp.y - (dp.h + margin) * n
                        else -> dp.x to dp.y + (dp.h + margin) * n
                    }
                    Placed(so, x, y, dp.w, dp.h)
                } ?: return@forEachIndexed
                // os botões da gaveta aparecem onde a gaveta estiver visível
                button(placed, ctx, styles, null, forceAlways = true)?.let { subs += it }
            }
            if (subs.isEmpty()) return@forEach
            mainButtons += button(dp, ctx, styles, listOf(event("switch_layer", layerUuid)), forceAlways = false)
                ?: return@forEach
            drawerLayers += layer(props.str("name")?.replace("\n", " ") ?: "Gaveta", layerUuid, hide = true, subs)
        }

        root["mJoystickDataList"]?.jsonArray?.forEach { el ->
            val p = ctx.place(el.jsonObject) ?: return@forEach
            val vis = visibility(p.data) ?: return@forEach
            val size = max(p.w, p.h)
            joysticks += buildJsonObject {
                put("uuid", id(18))
                putJsonObject("position") { pos(p.x, p.y, size, size, ctx) }
                put("sizeType", "percentage")
                put("sizeDp", (size / ctx.density).toFloat().coerceAtLeast(20f))
                put("sizePercentage", ((size / ctx.h) * 10000).roundToInt().coerceIn(2000, 10000))
                put("visibilityType", vis)
                put("canLock", p.data.bool("forwardLock") ?: true)
            }
        }

        val layers = buildJsonArray {
            // "Hide GUI" do Pojav: liga/desliga a camada principal (e as gavetas)
            if (hideGuiButtons.isNotEmpty()) {
                val events = listOf(event("switch_layer", mainUuid))
                add(layer("gui", id(12), hide = false, hideGuiButtons.map { it.withEvents(events) }))
            }
            add(layer("controles", mainUuid, hide = false, mainButtons, joysticks))
            drawerLayers.forEach { add(it) }
        }

        val out = buildJsonObject {
            putJsonObject("info") {
                put("name", tr(name))
                put("author", tr("PojavLauncher (convertido pelo ZETTEN)"))
                put("description", tr("Layout do Pojav convertido para esta tela (${screenW}x${screenH})."))
                put("versionCode", 0)
                put("versionName", "pojav")
            }
            put("layers", layers)
            put("styles", JsonArray(styles.values.toList()))
            putJsonArray("joystickStyles") {}
            put("editorVersion", 12)
        }
        return loadLayoutFromString(out.toString())
    }

    private class Ctx(val w: Double, val h: Double, val density: Double, scaledAt: Double) {
        /** Igual ao Pojav: margem = 2dp (inteiro). */
        val margin = (2 * density).toInt().toDouble()
        /**
         * "scaledAt" é o tamanho de botão do Pojav quando o layout foi salvo; é assim que a pessoa via os
         * botões. Mantemos esse tamanho (sem reescalar) e usamos ele como ${preferred_scale}.
         */
        val preferredScale = if (scaledAt > 0) scaledAt else 100.0
        val scale = 1.0

        fun place(o: JsonObject): Placed? {
            val bw = (o.num("width") ?: 50.0) * scale * density
            val bh = (o.num("height") ?: 50.0) * scale * density
            val vars = mapOf(
                "top" to 0.0, "left" to 0.0, "right" to w - bw, "bottom" to h - bh,
                "width" to bw, "height" to bh, "screen_width" to w, "screen_height" to h,
                "margin" to margin, "preferred_scale" to preferredScale
            )
            val x = o.str("dynamicX")?.let { Expr(it, vars, density).eval() } ?: o.num("x") ?: return null
            val y = o.str("dynamicY")?.let { Expr(it, vars, density).eval() } ?: o.num("y") ?: return null
            if (x.isNaN() || y.isNaN()) return null
            // o Pojav esconde alguns botões jogando eles para fora da tela (depende do tamanho dela)
            if (x >= w || y >= h || x + bw <= 0 || y + bh <= 0) return null
            return Placed(o, x, y, bw, bh)
        }
    }

    /** Botão de mouse no formato do Pojav, já posicionado (em px). */
    private fun mouseButton(name: String, code: Int, x: Double, y: Double, size: Double): Placed? {
        if (x < 0 || y < 0) return null
        val o = buildJsonObject {
            put("name", name)
            putJsonArray("keycodes") { add(JsonPrimitive(code)); repeat(3) { add(JsonPrimitive(0)) } }
            put("isSwipeable", true)
            put("cornerRadius", 100.0)
            put("opacity", 1.0)
        }
        return Placed(o, x, y, size, size)
    }

    /** Nomes em inglês dos botões de clique do Pojav → português. */
    private fun ptName(name: String?, codes: List<Int>): String? {
        val n = name?.replace("\n", " ") ?: return null
        return when {
            codes == listOf(-3) && n.equals("Left Click", true) -> "Atacar"
            codes == listOf(-4) && n.equals("Right Click", true) -> "Usar"
            codes == listOf(-6) && n.equals("Middle Click", true) -> "Bloco"
            else -> name
        }
    }

    private fun button(
        p: Placed,
        ctx: Ctx,
        styles: MutableMap<String, JsonObject>,
        fixedEvents: List<JsonObject>?,
        forceAlways: Boolean = false
    ): JsonObject? {
        val vis = if (forceAlways) "always" else visibility(p.data) ?: return null
        val events = fixedEvents ?: events(p.data)
        if (fixedEvents == null && events.isEmpty()) return null
        val styleId = style(p.data, styles)
        return buildJsonObject {
            put("text", tr(ptName(p.data.str("name"), p.data.keycodes()) ?: ""))
            put("uuid", id(18))
            putJsonObject("position") { pos(p.x, p.y, p.w, p.h, ctx) }
            putJsonObject("buttonSize") {
                put("type", "percentage")
                put("widthDp", (p.w / ctx.density).toFloat().coerceAtLeast(5f))
                put("heightDp", (p.h / ctx.density).toFloat().coerceAtLeast(5f))
                put("widthPercentage", ((p.w / ctx.h) * 10000).roundToInt().coerceIn(100, 10000))
                put("heightPercentage", ((p.h / ctx.h) * 10000).roundToInt().coerceIn(100, 10000))
                put("widthReference", "screen_height")
                put("heightReference", "screen_height")
            }
            put("buttonStyle", styleId)
            put("textAlignment", "Center")
            put("visibilityType", vis)
            put("clickEvents", JsonArray(events))
            put("isSwipple", p.data.bool("isSwipeable") ?: false)
            put("isPenetrable", p.data.bool("passThruEnabled") ?: false)
            put("isToggleable", p.data.bool("isToggle") ?: false)
        }
    }

    private fun JsonObject.withEvents(events: List<JsonObject>): JsonObject =
        JsonObject(this + ("clickEvents" to JsonArray(events)))

    private fun kotlinx.serialization.json.JsonObjectBuilder.pos(x: Double, y: Double, bw: Double, bh: Double, ctx: Ctx) {
        val freeW = ctx.w - bw
        val freeH = ctx.h - bh
        put("x", if (freeW <= 0) 0 else ((x / freeW) * 10000).roundToInt().coerceIn(0, 10000))
        put("y", if (freeH <= 0) 0 else ((y / freeH) * 10000).roundToInt().coerceIn(0, 10000))
    }

    private fun visibility(o: JsonObject): String? {
        val game = o.bool("displayInGame") ?: true
        val menu = o.bool("displayInMenu") ?: false
        return when {
            game && menu -> "always"
            game -> "in_game"
            menu -> "in_menu"
            else -> null
        }
    }

    private fun JsonObject.keycodes(): List<Int> {
        val list = this["keycodes"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }
            ?: this["keycode"]?.jsonPrimitive?.intOrNull?.let { listOf(it) }
            ?: emptyList()
        return list.filter { it != 0 }
    }

    private fun events(o: JsonObject): List<JsonObject> = o.keycodes().mapNotNull { code ->
        when (code) {
            -1 -> event("launcher_event", "launcher.event.switch_ime")
            -3 -> event("key", "GLFW_MOUSE_BUTTON_LEFT")
            -4 -> event("key", "GLFW_MOUSE_BUTTON_RIGHT")
            -6 -> mouse("GLFW_MOUSE_BUTTON_MIDDLE", "GLFW_MOUSE_BUTTON_3")
            -7 -> event("launcher_event", "launcher.event.scroll_up")
            -8 -> event("launcher_event", "launcher.event.scroll_down")
            -9 -> event("launcher_event", "launcher.event.switch_menu")
            -10 -> mouse("GLFW_MOUSE_BUTTON_4", null)
            -11 -> mouse("GLFW_MOUSE_BUTTON_5", null)
            else -> if (code > 0) keyName(code)?.let { event("key", it) } else null // -2/-5 sem equivalente
        }
    }.distinctBy { it.toString() }

    private fun mouse(name: String, fallback: String?): JsonObject? = when {
        ControlEventKeycode.getKeycodeFromEvent(name) != null -> event("key", name)
        fallback != null && ControlEventKeycode.getKeycodeFromEvent(fallback) != null -> event("key", fallback)
        else -> null
    }

    private fun keyName(code: Int): String? {
        val suffix = when (code) {
            32 -> "SPACE"; 39 -> "APOSTROPHE"; 44 -> "COMMA"; 45 -> "MINUS"; 46 -> "PERIOD"; 47 -> "SLASH"
            in 48..57 -> (code - 48).toString()
            59 -> "SEMICOLON"; 61 -> "EQUAL"
            in 65..90 -> code.toChar().toString()
            91 -> "LEFT_BRACKET"; 92 -> "BACKSLASH"; 93 -> "RIGHT_BRACKET"; 96 -> "GRAVE_ACCENT"
            256 -> "ESCAPE"; 257 -> "ENTER"; 258 -> "TAB"; 259 -> "BACKSPACE"; 260 -> "INSERT"; 261 -> "DELETE"
            262 -> "RIGHT"; 263 -> "LEFT"; 264 -> "DOWN"; 265 -> "UP"; 266 -> "PAGE_UP"; 267 -> "PAGE_DOWN"
            268 -> "HOME"; 269 -> "END"; 280 -> "CAPS_LOCK"; 281 -> "SCROLL_LOCK"; 282 -> "NUM_LOCK"
            283 -> "PRINT_SCREEN"; 284 -> "PAUSE"
            in 290..314 -> "F" + (code - 289)
            in 320..329 -> "KP_" + (code - 320)
            330 -> "KP_DECIMAL"; 331 -> "KP_DIVIDE"; 332 -> "KP_MULTIPLY"; 333 -> "KP_SUBTRACT"
            334 -> "KP_ADD"; 335 -> "KP_ENTER"; 336 -> "KP_EQUAL"
            340 -> "LEFT_SHIFT"; 341 -> "LEFT_CONTROL"; 342 -> "LEFT_ALT"; 343 -> "LEFT_SUPER"
            344 -> "RIGHT_SHIFT"; 345 -> "RIGHT_CONTROL"; 346 -> "RIGHT_ALT"; 347 -> "RIGHT_SUPER"; 348 -> "MENU"
            else -> return null
        }
        val name = "GLFW_KEY_$suffix"
        return name.takeIf { ControlEventKeycode.getKeycodeFromEvent(it) != null }
    }

    /** Um estilo por aparência (cor, borda, arredondamento), igual ao visual do Pojav. */
    private fun style(o: JsonObject, styles: MutableMap<String, JsonObject>): String {
        val bg = argb(o["bgColor"], 0x4D000000L)
        val stroke = argb(o["strokeColor"], 0xFFFFFFFFL)
        val strokeW = (o.num("strokeWidth") ?: 0.0).roundToInt().coerceIn(0, 50)
        // Pojav: cornerRadius em % da metade do lado menor; Zalith: % do lado (50 = pílula)
        val radius = ((o.num("cornerRadius") ?: 0.0) / 2.0).coerceIn(0.0, 50.0)
        val alpha = (o.num("opacity") ?: 1.0).coerceIn(0.0, 1.0)
        val key = "$bg|$stroke|$strokeW|$radius|$alpha"
        styles[key]?.let { return it["uuid"]!!.jsonPrimitive.content }
        val uuid = id(12)
        val pressedBg = (bg and 0x00FFFFFFL) or (((bg ushr 24) + 0x40L).coerceAtMost(0xFFL) shl 24)
        val config = buildJsonObject {
            put("alpha", alpha)
            put("pressedAlpha", alpha)
            put("backgroundColor", bg)
            put("pressedBackgroundColor", pressedBg)
            put("contentColor", 0xFFFFFFFFL)
            put("pressedContentColor", 0xFFFFFFFFL)
            put("borderWidth", strokeW)
            put("pressedBorderWidth", strokeW)
            put("borderColor", stroke)
            put("pressedBorderColor", stroke)
            val shape = buildJsonObject {
                put("topStart", radius); put("topEnd", radius); put("bottomEnd", radius); put("bottomStart", radius)
            }
            put("borderRadius", shape)
            put("pressedBorderRadius", shape)
        }
        styles[key] = buildJsonObject {
            put("name", "Pojav ${styles.size + 1}")
            put("uuid", uuid)
            put("animateSwap", false)
            put("commonStyle", true)
            put("lightStyle", config)
            put("darkStyle", config)
        }
        return uuid
    }

    private fun argb(e: JsonElement?, def: Long): Long {
        val v = (e as? JsonPrimitive)?.longOrNull ?: return def
        return v and 0xFFFFFFFFL
    }

    private fun layer(name: String, uuid: String, hide: Boolean, buttons: List<JsonObject>, joysticks: List<JsonObject> = emptyList()) =
        buildJsonObject {
            put("name", name)
            put("uuid", uuid)
            put("hide", hide)
            put("visibilityType", "always")
            put("normalButtons", JsonArray(buttons))
            if (joysticks.isNotEmpty()) put("joystickButtons", JsonArray(joysticks))
        }

    private fun event(type: String, key: String) = buildJsonObject { put("type", type); put("key", key) }

    private fun tr(text: String) = buildJsonObject { put("default", text); putJsonArray("matchQueue") {} }

    private fun id(len: Int) = (UUID.randomUUID().toString() + UUID.randomUUID().toString()).replace("-", "").take(len)

    private fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.booleanOrNull

    // ---------------------------------------------------------------- expressões do Pojav

    /**
     * Calculadora das posições do Pojav (mesmas regras do exp4j que ele usa):
     * + - * / % ^, menos unário (abaixo de ^), parênteses, abs(), px(), dp() e ${variáveis}.
     */
    private class Expr(src: String, vars: Map<String, Double>, private val density: Double) {
        // no Android (ICU) a chave de fechar precisa de escape
        private val s: String = Regex("""\$\{(\w+)\}""").replace(src) { m ->
            val v = vars[m.groupValues[1]] ?: 0.0
            "(" + v.toBigDecimal().toPlainString() + ")"
        }
        private var i = 0

        fun eval(): Double = runCatching {
            val v = expr()
            skip()
            if (i < s.length) Double.NaN else v
        }.getOrDefault(Double.NaN)

        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun peek(): Char? { skip(); return s.getOrNull(i) }

        private fun expr(): Double {
            var v = term()
            while (true) when (peek()) {
                '+' -> { i++; v += term() }
                '-' -> { i++; v -= term() }
                else -> return v
            }
        }

        private fun term(): Double {
            var v = unary()
            while (true) when (peek()) {
                '*' -> { i++; v *= unary() }
                '/' -> { i++; v /= unary() }
                '%' -> { i++; v %= unary() }
                else -> return v
            }
        }

        private fun unary(): Double = when (peek()) {
            '-' -> { i++; -unary() }
            '+' -> { i++; unary() }
            else -> power()
        }

        private fun power(): Double {
            val base = atom()
            return if (peek() == '^') { i++; base.pow(unary()) } else base
        }

        private fun atom(): Double {
            val c = peek() ?: error("fim inesperado")
            if (c == '(') {
                i++
                val v = expr()
                if (peek() != ')') error("falta )")
                i++
                return v
            }
            if (c.isDigit() || c == '.') {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                if (i < s.length && (s[i] == 'e' || s[i] == 'E') &&
                    (s.getOrNull(i + 1)?.isDigit() == true ||
                        ((s.getOrNull(i + 1) == '-' || s.getOrNull(i + 1) == '+') && s.getOrNull(i + 2)?.isDigit() == true))
                ) {
                    i += 2
                    while (i < s.length && s[i].isDigit()) i++
                }
                return s.substring(start, i).toDouble()
            }
            if (c.isLetter()) {
                val start = i
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                val name = s.substring(start, i)
                if (peek() != '(') error("função sem (")
                i++
                val arg = expr()
                if (peek() != ')') error("falta )")
                i++
                return when (name) {
                    "abs" -> abs(arg)
                    "px" -> (arg * density).toFloat().toDouble()
                    "dp" -> (arg / density).toFloat().toDouble()
                    else -> error("função $name")
                }
            }
            error("caractere $c")
        }
    }
}
