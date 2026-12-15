package com.arkhins.akashic

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.looksLikeSvg
import com.arkhins.akashic.ui.components.blankPicture
import com.arkhins.akashic.ui.components.fitOf
import com.arkhins.akashic.vault.SettingsStore
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Uploaded pictures: SVGs, how a picture sits in its frame, and the "New" tag on codes. All made-up data. */
class PicturesTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private fun svg(body: String, attrs: String = "viewBox=\"0 0 24 24\"") =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<svg xmlns=\"http://www.w3.org/2000/svg\" $attrs>$body</svg>".encodeToByteArray()

    private fun paint(color: Int) = Paint().apply { this.color = color; isAntiAlias = true }

    private fun drawn(draw: (Canvas) -> Unit): ImageBitmap {
        val s = Surface.makeRasterN32Premul(128, 128)
        draw(s.canvas)
        return s.makeImageSnapshot().toComposeImageBitmap()
    }

    @Test fun anSvgBecomesAnIconDrawnWholeOnASeeThroughGround() {
        val png = Images.toIcon(svg("<circle cx=\"12\" cy=\"12\" r=\"12\" fill=\"#ff0000\"/>"))!!
        val px = Images.decode(png)!!.toPixelMap()
        assertEquals(128, px.width); assertEquals(128, px.height)
        val mid = px[64, 64]
        assertTrue(mid.red > 0.9f && mid.green < 0.1f && mid.alpha > 0.9f)
        assertTrue(px[1, 1].alpha < 0.1f)   // the corner is outside the circle
        assertTrue(px[64, 2].alpha > 0.9f)  // drawn at full size, not at 24 px in a corner
        assertFalse(blankPicture(png))
    }

    @Test fun anSvgWithOnlyAWidthAndHeightStillSpansTheSquare() {
        val png = Images.toIcon(svg("<rect width=\"48\" height=\"24\" fill=\"#0000ff\"/>", "width=\"48\" height=\"24\""))!!
        val px = Images.decode(png)!!.toPixelMap()
        // Twice as wide as tall: it spans the width and sits in the middle of the height, uncropped.
        assertTrue(px[4, 64].alpha > 0.9f && px[124, 64].alpha > 0.9f)
        assertTrue(px[64, 8].alpha < 0.1f && px[64, 120].alpha < 0.1f)
    }

    @Test fun whatIsAnSvgAndWhatIsNot() {
        assertTrue(looksLikeSvg(svg("")))
        assertTrue(looksLikeSvg("\uFEFF  <svg xmlns=\"http://www.w3.org/2000/svg\"/>".encodeToByteArray()))
        assertFalse(looksLikeSvg(ApiKeysIconsTest.picture(20, 20, Color.RED)))
        assertFalse(looksLikeSvg("<html><body>no drawing</body></html>".encodeToByteArray()))
        assertFalse(looksLikeSvg(ByteArray(0)))
        // A drawing with nothing in it, or one cut short, is not kept as an invisible icon.
        val empty = Images.toIcon(svg(""))
        assertTrue(empty == null || blankPicture(empty))
        val cut = Images.toIcon("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><circle cx=".encodeToByteArray())
        assertTrue(cut == null || blankPicture(cut))
    }

    @Test fun aPhotoARoundBadgeOrAnAppIconSimplyFillsItsFrame() {
        assertNull(fitOf(drawn { it.clear(Color.RED) }))
        assertNull(fitOf(drawn { it.drawCircle(64f, 64f, 64f, paint(Color.RED)) }))
        assertNull(fitOf(drawn { it.drawRRect(RRect.makeXYWH(0f, 0f, 128f, 128f, 28f), paint(Color.RED)) }))
    }

    @Test fun aSmallRoundDrawingIsBroughtUpToFillTheCircle() {
        val fit = fitOf(drawn { it.drawCircle(40f, 50f, 20f, paint(Color.BLUE)) })!!
        assertTrue(fit.full)
        assertNull(fit.backing)
        assertEquals(40f, fit.cx, 1.5f); assertEquals(50f, fit.cy, 1.5f); assertEquals(20f, fit.radius, 1.5f)
    }

    @Test fun aCutOutMarkSitsOnABackingItShowsAgainst() {
        val dark = fitOf(drawn { it.drawRect(Rect.makeXYWH(34f, 54f, 60f, 20f), paint(Color.BLACK)) })!!
        assertFalse(dark.full)
        assertEquals(androidx.compose.ui.graphics.Color.White, dark.backing)
        assertEquals(64f, dark.cx, 1.5f); assertEquals(64f, dark.cy, 1.5f)
        // A white mark would vanish on white: it gets a dark disc.
        val light = fitOf(drawn { it.drawRect(Rect.makeXYWH(34f, 54f, 60f, 20f), paint(Color.WHITE)) })!!
        assertTrue(light.backing!!.luminance() < 0.1f)
    }

    @Test fun aCopiedCodeNeverLooksNewAgain() {
        val files = MemoryStore()
        val s = SettingsStore(files)
        s.seenCode("zz-code-1")
        // The recently used list only keeps 12; the tag used to come back once the code fell off it.
        repeat(30) { s.used("zz-other-$it") }
        assertFalse("zz-code-1" in s.state.value.recent)
        assertTrue("zz-code-1" in s.state.value.seenCodes)
        // Kept across a restart.
        assertTrue("zz-code-1" in SettingsStore(files).state.value.seenCodes)
        s.seenCode("zz-code-1")
        assertEquals(1, s.state.value.seenCodes.count { it == "zz-code-1" })
    }
}
