package com.imageconverter.app.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import java.io.IOException
import java.io.OutputStream
import kotlin.math.max

object ImageEncoder {

    fun encode(bitmap: Bitmap, format: OutFormat, quality: Int, out: OutputStream) {
        val needsFlatten = !format.hasAlpha && bitmap.hasAlpha()
        val src = if (needsFlatten) flatten(bitmap, Color.WHITE) else bitmap
        try {
            when (format) {
                OutFormat.JPEG -> compress(src, Bitmap.CompressFormat.JPEG, quality, out)
                OutFormat.PNG -> compress(src, Bitmap.CompressFormat.PNG, 100, out)
                OutFormat.WEBP -> compress(src, webpLossy(), quality, out)
                OutFormat.WEBP_LOSSLESS -> compress(src, webpLossless(), 100, out)
                OutFormat.AVIF -> out.write(NativeCodecs.encodeAvif(src, quality))
                OutFormat.HEIC -> out.write(NativeCodecs.encodeHeic(src, quality))
                OutFormat.JXL -> out.write(NativeCodecs.encodeJxl(src, quality))
                OutFormat.BMP -> RawWriters.writeBmp(src, out)
                OutFormat.TIFF -> RawWriters.writeTiff(src, out)
                OutFormat.ICO -> RawWriters.writeIco(src, out)
                OutFormat.QOI -> RawWriters.writeQoi(src, out)
                OutFormat.PDF -> PdfBuilder().also { it.addPage(src); it.writeTo(out) }
            }
        } finally {
            if (needsFlatten && src !== bitmap && format != OutFormat.PDF) src.recycle()
        }
    }

    private fun compress(bmp: Bitmap, f: Bitmap.CompressFormat, q: Int, out: OutputStream) {
        if (!bmp.compress(f, q.coerceIn(1, 100), out)) throw IOException("Bitmap.compress failed for $f")
    }

    @Suppress("DEPRECATION")
    private fun webpLossy() =
        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    // Before API 30 the legacy WEBP format at quality 100 is lossless.
    @Suppress("DEPRECATION")
    private fun webpLossless() =
        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP

    fun flatten(bmp: Bitmap, background: Int): Bitmap {
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(background)
        c.drawBitmap(bmp, 0f, 0f, null)
        return out
    }
}

/** Builds a PDF with one image per page (page long side = A4 height, image keeps full pixel data). */
class PdfBuilder {
    private val doc = PdfDocument()
    private var pages = 0

    fun addPage(bmp: Bitmap) {
        pages++
        val scale = 842f / max(bmp.width, bmp.height)
        val pw = max(1, (bmp.width * scale).toInt())
        val ph = max(1, (bmp.height * scale).toInt())
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pages).create())
        page.canvas.drawColor(Color.WHITE)
        page.canvas.drawBitmap(
            bmp, null, RectF(0f, 0f, pw.toFloat(), ph.toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        doc.finishPage(page)
    }

    fun writeTo(out: OutputStream) {
        doc.writeTo(out)
        doc.close()
    }
}
