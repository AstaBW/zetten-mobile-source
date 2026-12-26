/*
 * ZETTEN — modificação do Zalith Launcher 2 (GPL-3.0). Veja ZETTEN.md na raiz do projeto.
 *
 * O desenho do site e do launcher do PC (launcher/src/renderer/styles.css): só preto e branco, títulos
 * cortados na diagonal, fios de 1 px e quadros com o golpe por trás do item escolhido.
 */
package com.movtery.zalithlauncher.zetten

import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Mesmas cores do launcher do PC (styles.css). */
object ZettenColors {
    val Bg = Color(0xFF0A0A0B)
    val Text = Color(0xFFFAFAFA)
    val Muted = Color(0xFFA2A2AC)
    val Panel = Color(0xFF141416)
    val Soft = Color(0xFF1F1F23)
    val Line = Color(0xFF2A2A2F)
    val Input = Color(0xFF55555E)
    val Tile = Color(0xFF34343B)
    val Slash = Color(0xFF5C5C66)
}

/** As fontes grossa e estreita do próprio Android (as do site não vêm no app). */
internal object ZettenFonts {
    val Display = FontFamily(Typeface.create("sans-serif-black", Typeface.NORMAL))
    val Condensed = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))
}

/** Título grosso e um pouco esticado, como os do site. */
internal fun displayStyle(size: TextUnit, color: Color = ZettenColors.Text) = TextStyle(
    color = color,
    fontSize = size,
    lineHeight = 1.08.em,
    fontFamily = ZettenFonts.Display,
    letterSpacing = (-0.03).em,
    textGeometricTransform = TextGeometricTransform(scaleX = 1.1f)
)

/** Números e preços na fonte estreita. */
internal fun numberStyle(size: TextUnit, color: Color = ZettenColors.Text) = TextStyle(
    color = color,
    fontSize = size,
    lineHeight = 1.em,
    fontFamily = ZettenFonts.Condensed,
    fontFeatureSettings = "tnum"
)

private val CutEasing = CubicBezierEasing(.2f, .9f, .25f, 1f)

/** 0 a 1: as metades do título se separam quando a página abre. */
@Composable
private fun cutOpening(): Animatable<Float, *> {
    val split = remember { Animatable(0f) }
    LaunchedEffect(Unit) { split.animateTo(1f, tween(durationMillis = 500, delayMillis = 60, easing = CutEasing)) }
    return split
}

private fun polygon(vararg points: Float) = Path().apply {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    close()
}

/** Título da página, cortado na diagonal. */
@Composable
internal fun CutTitle(text: String, modifier: Modifier = Modifier, size: TextUnit = 34.sp) {
    val split = cutOpening()
    Text(
        text = text,
        style = displayStyle(size),
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .semantics { heading() }
            .padding(horizontal = 3.dp)
            .drawWithContent {
                val w = this.size.width
                val h = this.size.height
                val dx = h * .03f * split.value
                val dy = h * .008f * split.value
                val top = polygon(-.06f * w, -.2f * h, 1.06f * w, -.2f * h, 1.06f * w, .40f * h, -.06f * w, .64f * h)
                val bottom = polygon(1.06f * w, .425f * h, 1.06f * w, 1.25f * h, -.06f * w, 1.25f * h, -.06f * w, .665f * h)
                translate(dx, -dy) { clipPath(top) { this@drawWithContent.drawContent() } }
                translate(-dx, dy) { clipPath(bottom) { this@drawWithContent.drawContent() } }
            }
    )
}

/** O letreiro ZETTEN em vetor (1000 x 200), igual ao do site e do launcher do PC. */
private object Word {
    private const val Z = "M0 0H156V54L78 146H156V200H0V146L78 54H0Z"
    private const val E = "M0 0H144V52H60V76H132L110 124H60V148H144V200H0Z"
    private const val T = "M0 0H156V54H108V200H48V54H0Z"
    private const val N = "M0 0H64L112 96V0H172V200H108L60 104V200H0Z"

    val whole: Path by lazy {
        Path().apply {
            listOf(Z to 0f, E to 172f, T to 328f, T to 496f, E to 668f, N to 828f).forEach { (letter, x) ->
                addPath(PathParser().parsePathString(letter).toPath(), Offset(x, 0f))
            }
        }
    }
    val top: Path by lazy { half(polygon(-80f, -80f, 1080f, -80f, 1080f, 47f, -80f, 143f)) }
    val bottom: Path by lazy { half(polygon(1080f, 53f, -80f, 149f, -80f, 290f, 1080f, 290f)) }

    private fun half(side: Path) = Path().apply { op(whole, side, PathOperation.Intersect) }
}

/** O letreiro inteiro, para o topo. O tamanho vem de [modifier] (proporção 5 para 1). */
@Composable
internal fun ZettenWord(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        scale(size.width / 1000f, pivot = Offset.Zero) { drawPath(Word.whole, ZettenColors.Text) }
    }
}

/** O letreiro cortado, para a tela inicial. */
@Composable
internal fun ZettenCutWord(modifier: Modifier = Modifier) {
    val split = cutOpening()
    Canvas(modifier) {
        scale(size.width / 1000f, pivot = Offset.Zero) {
            translate(12f * split.value, -split.value) { drawPath(Word.top, ZettenColors.Text) }
            translate(-12f * split.value, split.value) { drawPath(Word.bottom, ZettenColors.Text) }
        }
    }
}

private val TileShape = RoundedCornerShape(12.dp)

/** Quadro de um item. Ligado, o golpe sobe na diagonal por trás dele. [fill] é quanto a imagem ocupa. */
@Composable
internal fun ZettenTile(
    @DrawableRes image: Int,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    fill: Float = .82f,
    photo: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val rise by animateFloatAsState(if (on) 1f else 0f, tween(380), label = "zetten-tile")
    Box(
        modifier = modifier
            .clip(TileShape)
            .background(ZettenColors.Tile)
            .drawBehind {
                if (rise <= 0f) return@drawBehind
                val w = size.width
                val h = size.height
                translate(0f, h * (1f - rise)) {
                    drawPath(polygon(0f, .74f * h, w, .40f * h, w, h, 0f, h), ZettenColors.Slash)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = null, // o nome vem escrito embaixo
            contentScale = if (photo) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize(if (photo) 1f else fill)
        )
        overlay()
    }
}

/** Botão do ZETTEN: branco ([primary]) ou só com o contorno. */
@Composable
internal fun ZettenButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    val ink = if (primary) ZettenColors.Bg else ZettenColors.Text
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (primary) ZettenColors.Text else Color.Transparent)
            .border(1.dp, if (primary) ZettenColors.Text else ZettenColors.Input, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 42.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(17.dp))
        Text(text, color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** O fio branco que abre cada seção. */
@Composable
internal fun ZettenRule(modifier: Modifier = Modifier, color: Color = ZettenColors.Text) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}
