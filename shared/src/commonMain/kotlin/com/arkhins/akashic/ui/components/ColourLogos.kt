package com.arkhins.akashic.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Logos in their own colours, as the services draw them, for the places a service is named by its
 * logo (the You tab's services, a contact's buttons). Drawn with `tint = Color.Unspecified`.
 * Paths from the services' own marks; the logos belong to their owners.
 */
object ColourLogos {
    private fun build(name: String, w: Float, h: Float, parts: List<Pair<Brush, String>>): ImageVector {
        val m = maxOf(w, h)
        val b = ImageVector.Builder(name, (24f * w / m).dp, (24f * h / m).dp, w, h)
        parts.forEach { (fill, d) -> b.addPath(addPathNodes(d), fill = fill) }
        return b.build()
    }

    private fun c(hex: Long): Brush = SolidColor(Color(hex))

    val Firebase: ImageVector by lazy {
        build("Firebase", 600f, 600f, listOf(
            c(0xFFFF9100) to "M213.918 560.499c23.248 9.357 48.469 14.909 74.952 15.834 35.84 1.252 69.922-6.158 100.391-20.234-36.537-14.355-69.627-35.348-97.869-61.448-18.306 29.31-45.382 52.462-77.474 65.848Z",
            c(0xFFFFC400) to "M291.389 494.66c-64.466-59.622-103.574-145.917-100.269-240.568.108-3.073.27-6.145.46-9.216a166.993 166.993 0 0 0-36.004-5.241 167.001 167.001 0 0 0-51.183 6.153c-17.21 30.145-27.594 64.733-28.888 101.781-3.339 95.611 54.522 179.154 138.409 212.939 32.093-13.387 59.168-36.51 77.475-65.848Z",
            c(0xFFFF9100) to "M291.39 494.657c14.988-23.986 24.075-52.106 25.133-82.403 2.783-79.695-50.792-148.251-124.942-167.381-.19 3.071-.352 6.143-.46 9.216-3.305 94.651 35.803 180.946 100.269 240.568Z",
            c(0xFFDD2C00) to "M308.231 20.858C266 54.691 232.652 99.302 212.475 150.693c-11.551 29.436-18.81 61.055-20.929 94.2 74.15 19.13 127.726 87.686 124.943 167.38-1.058 30.297-10.172 58.39-25.134 82.404 28.24 26.127 61.331 47.093 97.868 61.447 73.337-33.9 125.37-106.846 128.383-193.127 1.952-55.901-19.526-105.724-49.875-147.778-32.051-44.477-159.5-194.36-159.5-194.36Z",
        ))
    }

    val Cloudflare: ImageVector by lazy {
        build("Cloudflare", 256f, 116f, listOf(
            c(0xFFF4811F) to "M176.332 108.348c1.593-5.31 1.062-10.622-1.593-13.809-2.656-3.187-6.374-5.310-11.154-5.842L71.17 87.634c-.531 0-1.062-.53-1.593-.53-.531-.532-.531-1.063 0-1.594.531-1.062 1.062-1.594 2.124-1.594l92.946-1.062c11.154-.53 22.839-9.56 27.087-20.182l5.312-13.809c0-.532.531-1.063 0-1.594C191.203 20.182 166.772 0 138.091 0 111.535 0 88.697 16.995 80.73 40.896c-5.311-3.718-11.684-5.843-19.12-5.31-12.747 1.061-22.838 11.683-24.432 24.43-.531 3.187 0 6.374.532 9.56C16.996 70.107 0 87.103 0 108.348c0 2.124 0 3.718.531 5.842 0 1.063 1.062 1.594 1.594 1.594h170.489c1.062 0 2.125-.53 2.125-1.594l1.593-5.842Z",
            c(0xFFFAAD3F) to "M205.544 48.863h-2.656c-.531 0-1.062.53-1.593 1.062l-3.718 12.747c-1.593 5.31-1.062 10.623 1.594 13.809 2.655 3.187 6.373 5.31 11.153 5.843l19.652 1.062c.53 0 1.062.53 1.593.53.53.532.53 1.063 0 1.594-.531 1.063-1.062 1.594-2.125 1.594l-20.182 1.062c-11.154.53-22.838 9.56-27.087 20.182l-1.063 4.78c-.531.532 0 1.594 1.063 1.594h70.108c1.062 0 1.593-.531 1.593-1.593 1.062-4.25 2.124-9.03 2.124-13.81 0-27.618-22.838-50.456-50.456-50.456Z",
        ))
    }

    val Supabase: ImageVector by lazy {
        build("Supabase", 109f, 113f, listOf(
            Brush.linearGradient(listOf(Color(0xFF249361), Color(0xFF3ECF8E)), Offset(53.97f, 54.97f), Offset(94.16f, 71.83f)) to
                "M63.7076 110.284C60.8481 113.885 55.0502 111.912 54.9813 107.314L53.9738 40.0627L99.1935 40.0627C107.384 40.0627 111.952 49.5228 106.859 55.9374L63.7076 110.284Z",
            c(0xFF3ECF8E) to "M45.317 2.07103C48.1765 -1.53037 53.9745 0.442937 54.0434 5.041L54.4849 72.2922H9.83113C1.64038 72.2922 -2.92775 62.8321 2.1655 56.4175L45.317 2.07103Z",
        ))
    }

    val Neon: ImageVector by lazy {
        build("Neon", 64f, 64f, listOf(
            c(0xFF37C38F) to "M63 0.0177909V63.5526L38.4178 42.2501V63.5526H0V0L63 0.0177909ZM7.72251 55.8389H30.6953V25.3238L55.2779 47.0476V7.72922L7.72251 7.71559V55.8389Z",
        ))
    }

    /** The camera in Google's four colours. */
    val GoogleMeet: ImageVector by lazy {
        build("Google Meet", 24f, 24f, listOf(
            c(0xFFEA4335) to "M5.53 2.13 0 7.75h5.53z",
            c(0xFFFFBA00) to "M5.928 2.13v5.62h7.608v3.65l5.47-4.45c-.014-1.22.031-2.25-.025-3.46-.148-1.09-1.287-1.47-2.236-1.36z",
            c(0xFF00832D) to "M23.1 4.32c-.802.295-1.358.995-2.047 1.49-2.506 2.05-4.982 4.12-7.468 6.19 3.025 2.59 6.04 5.18 9.065 7.76 1.218.671 1.428-.814 1.328-1.64v-13a.828.828 0 0 0-.877-.825z",
            c(0xFF2684FC) to "M.038 8.15v7.7h5.53v-7.7z",
            c(0xFF00AC47) to "M13.615 16.25H6.008v5.62c3.864-.006 7.737.011 11.58-.009 1.02-.07 1.618-1.12 1.468-2.07v-2.51l-5.47-4.68v3.65z",
            c(0xFF0066DA) to "M.038 16.25c.02 1.44-.041 2.88.033 4.31.162.948 1.158 1.43 2.047 1.31h3.464v-5.62z",
        ))
    }

    /** The colour logo for a service named [name], when there is one. */
    fun of(name: String): ImageVector? = when (name.lowercase().filter { it.isLetterOrDigit() }) {
        "firebase" -> Firebase
        "cloudflare" -> Cloudflare
        "supabase" -> Supabase
        "neon" -> Neon
        "googlemeet", "meet" -> GoogleMeet
        else -> null
    }
}
