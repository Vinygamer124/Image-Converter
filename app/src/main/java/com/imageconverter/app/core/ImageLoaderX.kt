package com.imageconverter.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max
import kotlin.math.roundToInt

object ImageLoaderX {
    private enum class Kind { HEIF_AVIF, JXL, OTHER }

    /** Decode [uri] into an ARGB_8888 bitmap whose longest side is at most [maxSide] (0 = original). */
    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val head = readHead(context, uri)
        return when (sniff(head)) {
            Kind.HEIF_AVIF -> try {
                scaleDown(NativeCodecs.decodeHeif(readAll(context, uri)), maxSide)
            } catch (e: Throwable) {
                decodeSystem(context, uri, maxSide)
            }
            Kind.JXL -> scaleDown(NativeCodecs.decodeJxl(readAll(context, uri)), maxSide)
            Kind.OTHER -> decodeSystem(context, uri, maxSide)
        }
    }

    /** Small preview: system decoder first (fast, sampled), native codecs as fallback. */
    fun decodeThumb(context: Context, uri: Uri, size: Int): Bitmap =
        try {
            decodeSystem(context, uri, size)
        } catch (e: Throwable) {
            decode(context, uri, size)
        }

    private fun decodeSystem(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = max(w, h)
            if (maxSide in 1 until longest) {
                val s = maxSide.toFloat() / longest
                decoder.setTargetSize(max(1, (w * s).roundToInt()), max(1, (h * s).roundToInt()))
            }
        }
        return ensureArgb8888(bmp)
    }

    private fun ensureArgb8888(bmp: Bitmap): Bitmap {
        if (bmp.config == Bitmap.Config.ARGB_8888) return bmp
        val copy = bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return bmp
        if (copy !== bmp) bmp.recycle()
        return copy
    }

    private fun scaleDown(bmp: Bitmap, maxSide: Int): Bitmap {
        val argb = ensureArgb8888(bmp)
        val longest = max(argb.width, argb.height)
        if (maxSide <= 0 || longest <= maxSide) return argb
        val s = maxSide.toFloat() / longest
        val out = Bitmap.createScaledBitmap(
            argb,
            max(1, (argb.width * s).roundToInt()),
            max(1, (argb.height * s).roundToInt()),
            true,
        )
        if (out !== argb) argb.recycle()
        return out
    }

    private fun readHead(context: Context, uri: Uri): ByteArray {
        val buf = ByteArray(32)
        val n = context.contentResolver.openInputStream(uri)?.use { it.read(buf) } ?: 0
        return buf.copyOf(max(n, 0))
    }

    private fun readAll(context: Context, uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw java.io.IOException("Cannot open $uri")

    private fun sniff(h: ByteArray): Kind {
        if (h.size >= 12 && h[4] == 'f'.code.toByte() && h[5] == 't'.code.toByte() &&
            h[6] == 'y'.code.toByte() && h[7] == 'p'.code.toByte()
        ) {
            val brand = String(h, 8, 4, Charsets.ISO_8859_1)
            if (brand in HEIF_BRANDS) return Kind.HEIF_AVIF
        }
        if (h.size >= 2 && h[0] == 0xFF.toByte() && h[1] == 0x0A.toByte()) return Kind.JXL
        if (h.size >= 12 && h[0] == 0.toByte() && h[1] == 0.toByte() && h[2] == 0.toByte() &&
            h[3] == 0x0C.toByte() && h[4] == 'J'.code.toByte() && h[5] == 'X'.code.toByte() &&
            h[6] == 'L'.code.toByte() && h[7] == ' '.code.toByte()
        ) return Kind.JXL
        return Kind.OTHER
    }

    private val HEIF_BRANDS = setOf(
        "avif", "avis", "heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1",
    )
}
