package com.arkhins.akashic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.Constellation
import com.arkhins.akashic.ui.components.drawConstellation
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The boot animation drawn by the app, frame by frame, for checking by eye against the splash preview. */
class ConstellationTest {
    @Test fun framesOfTheBootAnimation() {
        val frames = listOf(Constellation.SPLASH_AT, 0.42f, 0.55f, 0.66f, 0.75f, 0.84f, 0.9f, 1f)
        val scene = ImageComposeScene(frames.size * 120 * 2 + 40, 160 * 2, Density(2f)) {
            Row(Modifier.background(Color(0xFF121013)).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                frames.forEach { t ->
                    Canvas(Modifier.size(100.dp).clip(RoundedCornerShape(27.dp))) {
                        drawRect(Brush.linearGradient(listOf(Color(0xFFD7263D), Color(0xFFFF6B5B))))
                        drawConstellation(t)
                    }
                }
            }
        }
        val image = scene.render()
        File("build/screens").mkdirs()
        File("build/screens/180-boot-constellation.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    @Test fun theSplashFrameIsWhereTheAppPicksUp() {
        // The boot screen shows the small stars settled and nothing else; the app starts from there.
        assertEquals(0.32f, Constellation.SPLASH_AT)
        assertEquals(1f, Constellation.part(Constellation.SPLASH_AT * Constellation.MS, 280f, 40f))
    }
}
