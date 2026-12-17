package com.arkhins.akashic.platform

import jj2000.j2k.codestream.HeaderInfo
import jj2000.j2k.codestream.reader.BitstreamReaderAgent
import jj2000.j2k.codestream.reader.HeaderDecoder
import jj2000.j2k.entropy.decoder.EntropyDecoder
import jj2000.j2k.fileformat.reader.FileFormatReader
import jj2000.j2k.image.Coord
import jj2000.j2k.image.DataBlkInt
import jj2000.j2k.image.ImgDataConverter
import jj2000.j2k.image.invcomptransf.InvCompTransf
import jj2000.j2k.quantization.dequantizer.Dequantizer
import jj2000.j2k.roi.ROIDeScaler
import jj2000.j2k.util.ISRandomAccessIO
import jj2000.j2k.util.ParameterList
import jj2000.j2k.wavelet.synthesis.InverseWT
import java.io.ByteArrayInputStream

/**
 * JJ2000's decoding chain, used piece by piece: its own Decoder class draws in AWT windows, which
 * Android doesn't have, so its few settings are given here instead.
 */
actual object Jp2 {
    private val SETTINGS = mapOf(
        "u" to "off", "v" to "off", "verbose" to "off", "rate" to "-1", "nbytes" to "-1", "parsing" to "on",
        "ncb_quit" to "-1", "l_quit" to "-1", "m_quit" to "-1", "poc_quit" to "off", "one_tp" to "off",
        "comp_transf" to "on", "debug" to "off", "cdstr_info" to "off", "nocolorspace" to "on", "colorspace_debug" to "off",
    )

    actual fun decode(bytes: ByteArray): Pixels? = runCatching {
        val defaults = ParameterList()
        listOf(
            BitstreamReaderAgent.getParameterInfo(), EntropyDecoder.getParameterInfo(), ROIDeScaler.getParameterInfo(),
            Dequantizer.getParameterInfo(), InvCompTransf.getParameterInfo(), HeaderDecoder.getParameterInfo(),
        ).forEach { info -> info?.forEach { p -> if (p.size > 3 && p[3] != null) defaults.put(p[0], p[3]) } }
        SETTINGS.forEach { (k, v) -> defaults.put(k, v) }
        val pl = ParameterList(defaults)

        val input = ISRandomAccessIO(ByteArrayInputStream(bytes), bytes.size, 1, bytes.size)
        val format = FileFormatReader(input)
        format.readFileFormat()
        if (format.JP2FFUsed) input.seek(format.firstCodeStreamPos)
        val info = HeaderInfo()
        val header = HeaderDecoder(input, pl, info)
        val comps = header.numComps
        val specs = header.decoderSpecs
        val depth = IntArray(comps) { header.getOriginalBitDepth(it) }
        val reader = BitstreamReaderAgent.createInstance(input, header, pl, specs, false, info)
        val entropy = header.createEntropyDecoder(reader, pl)
        val roi = header.createROIDeScaler(entropy, pl, specs)
        val dequant = header.createDequantizer(roi, depth, specs)
        val wavelet = InverseWT.createInstance(dequant, specs)
        wavelet.setImgResLevel(reader.imgRes)
        val src = InvCompTransf(ImgDataConverter(wavelet, 0), specs, depth, pl)

        val w = src.imgWidth
        val h = src.imgHeight
        val used = if (comps >= 3) 3 else 1
        val planes = Array(used) { IntArray(w * h) }
        val tiles = src.getNumTiles(Coord())
        for (ty in 0 until tiles.y) for (tx in 0 until tiles.x) {
            src.setTile(tx, ty)
            for (c in 0 until used) {
                val tw = src.getTileCompWidth(src.tileIdx, c)
                val th = src.getTileCompHeight(src.tileIdx, c)
                val ox = src.getCompULX(c) - src.imgULX
                val oy = src.getCompULY(c) - src.imgULY
                val blk = DataBlkInt(0, 0, tw, th)
                blk.progressive = false
                val got = src.getInternCompData(blk, c) as DataBlkInt
                val fp = src.getFixedPoint(c)
                val shift = 1 shl (depth[c] - 1)
                val top = (1 shl depth[c]) - 1
                for (y in 0 until th) for (x in 0 until tw) {
                    val px = ox + x
                    val py = oy + y
                    if (px !in 0 until w || py !in 0 until h) continue
                    val v = ((got.data[got.offset + y * got.scanw + x] shr fp) + shift).coerceIn(0, top)
                    planes[c][py * w + px] = if (depth[c] == 8) v else v * 255 / top
                }
            }
        }
        val argb = IntArray(w * h) { i ->
            val r = planes[0][i]
            val g = if (used == 3) planes[1][i] else r
            val b = if (used == 3) planes[2][i] else r
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        Pixels(w, h, argb)
    }.onFailure {
        // Only the kind of failure, never the data: it shows in logcat or the console when a photo won't open.
        System.err.println("AkashicJp2: ${it::class.java.name}: ${it.message?.take(160)}")
    }.getOrNull()
}
