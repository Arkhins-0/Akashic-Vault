package com.arkhins.akashic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.res.Res
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * A logo in its own colours (Google's four-colour G, Slack's four bars), drawn from paths. From
 * gilbarbara/logos (CC0) and svgl, made by the logo script into files/color_logos.txt, each fitted
 * to a 24 × 24 box. The logos belong to their owners and only say which service an item is for.
 */
class Wordmark(
    val width: Float, val height: Float, val background: Color, internal val paths: List<Part>,
    /** A whole app icon (its own rounded square and ground), not a mark to set on a white disc. */
    val app: Boolean = false,
) {
    class Part(val color: Color, val alpha: Float, val evenOdd: Boolean, val d: String)

    val image: ImageVector by lazy { draw { it } }

    /**
     * The logo for a dark tile: its black, grey and very dark navy parts in white, the way GitHub,
     * Vercel, RuPay and Paytm show theirs on a dark page. Other coloured parts keep their colour
     * (Firebase's deep orange, Paytm's light blue). A logo that already has white in it (a white
     * letter on a black square) is left alone, or the two would run together.
     */
    val onDark: ImageVector by lazy {
        val hasLight = paths.any { it.color.luminance() > 0.8f }
        if (hasLight || paths.none { it.color.nearBlack() }) image else draw { if (it.nearBlack()) Color.White else it }
    }

    /** Black or a dark grey with no colour to speak of, or a colour so dark it can't be seen on a dark tile. */
    private fun Color.nearBlack(): Boolean =
        luminance() < 0.045f || (luminance() < 0.2f && maxOf(red, green, blue) - minOf(red, green, blue) < 0.15f)

    /** True when every part is white or near it: nothing of it would show on a light tile. */
    val allLight: Boolean by lazy { paths.all { it.color.luminance() > 0.85f } }

    private fun draw(colour: (Color) -> Color): ImageVector =
        ImageVector.Builder("logo", (40f * width / height).dp, 40.dp, width, height).apply {
            paths.forEach { p ->
                addPath(
                    addPathNodes(spacedPath(p.d)), fill = SolidColor(colour(p.color)), fillAlpha = p.alpha,
                    pathFillType = if (p.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                )
            }
        }.build()

    /** Width over height. */
    val ratio: Float get() = width / height
}

object Wordmarks {
    /** Every full-colour logo by brand slug, once read; null until then. */
    val all = MutableStateFlow<Map<String, Wordmark>?>(null)

    /**
     * Reads the file: "@slug|width|height|RRGGBB" heads each logo ("|app" after it for a whole app
     * icon), then "AARRGGBB|evenodd|path" lines.
     */
    fun parse(text: String): Map<String, Wordmark> {
        val out = HashMap<String, Wordmark>()
        var slug: String? = null
        var head: List<String> = emptyList()
        val parts = mutableListOf<Wordmark.Part>()
        fun close() {
            val s = slug ?: return
            if (parts.isNotEmpty()) out[s] = Wordmark(head[1].toFloat(), head[2].toFloat(), Color(0xFF000000 or head[3].toLong(16)), parts.toList(), head.getOrNull(4) == "app")
            parts.clear()
        }
        text.lineSequence().forEach { line ->
            when {
                line.startsWith("@") -> { close(); head = line.substring(1).split('|'); slug = head[0] }
                line.isNotBlank() && slug != null -> {
                    val a = line.indexOf('|'); val b = line.indexOf('|', a + 1)
                    if (a > 0 && b > a) {
                        val argb = line.substring(0, a).toLong(16)
                        parts += Wordmark.Part(Color(0xFF000000 or (argb and 0xFFFFFF)), ((argb shr 24) and 0xFF) / 255f, line.substring(a + 1, b) == "1", line.substring(b + 1))
                    }
                }
            }
        }
        close()
        return out
    }

    @OptIn(ExperimentalResourceApi::class)
    suspend fun load() {
        if (all.value != null) return
        all.value = runCatching { parse(Res.readBytes(FILE).decodeToString()) }.getOrElse { emptyMap() }
    }

    const val FILE = "files/color_logos.txt"
}

/** [brand]'s logo in its own colours, or null while the file is read or when there is none (the one-colour mark stands in). */
@Composable
fun rememberColorLogo(brand: Brand?): Wordmark? {
    val all by Wordmarks.all.collectAsState()
    LaunchedEffect(Unit) { Wordmarks.load() }
    return brand?.let { all?.get(it.slug) }
}
