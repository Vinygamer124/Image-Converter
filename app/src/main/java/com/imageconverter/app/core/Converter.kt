package com.imageconverter.app.core

import android.content.Context
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream

data class SourceImage(val uri: Uri, val name: String, val size: Long)

data class ConvertOptions(
    val format: OutFormat,
    val quality: Int,
    val maxSide: Int,
    val mergePdf: Boolean,
    val treeUri: Uri?,
)

data class ConvertResult(val outUri: Uri, val outBytes: Long)

private class CountingStream(out: OutputStream) : FilterOutputStream(out) {
    var count = 0L
    override fun write(b: Int) { out.write(b); count++ }
    override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
}

class Converter(private val context: Context) {
    private val store = OutputStore(context)

    fun convertOne(item: SourceImage, o: ConvertOptions): ConvertResult {
        val bmp = ImageLoaderX.decode(context, item.uri, o.maxSide)
        try {
            return write(baseName(item.name), o) { out -> ImageEncoder.encode(bmp, o.format, o.quality, out) }
        } finally {
            bmp.recycle()
        }
    }

    /** Merge several images into one PDF; [onPage] is called after each page. */
    fun convertMergedPdf(items: List<SourceImage>, o: ConvertOptions, onPage: (Int) -> Unit): ConvertResult {
        val pdf = PdfBuilder()
        items.forEachIndexed { i, item ->
            // bitmaps are intentionally not recycled: the PDF canvas may still reference them
            pdf.addPage(ImageLoaderX.decode(context, item.uri, o.maxSide))
            onPage(i)
        }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        return write("ImageConverter_$stamp", o) { out -> pdf.writeTo(out) }
    }

    private fun write(name: String, o: ConvertOptions, body: (OutputStream) -> Unit): ConvertResult {
        val file = store.create(name, o.format, o.treeUri)
        try {
            val counting = CountingStream(BufferedOutputStream(file.stream, 64 * 1024))
            counting.use { body(it) }
            file.finish()
            return ConvertResult(file.uri, counting.count)
        } catch (t: Throwable) {
            runCatching { file.stream.close() }
            file.abort()
            throw t
        }
    }

    private fun baseName(name: String): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        return base.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "image" }
    }
}
