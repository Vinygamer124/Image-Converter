package com.imageconverter.app.core

import android.graphics.Bitmap
import com.awxkee.jxlcoder.JxlCoder
import com.awxkee.jxlcoder.JxlCompressionOption
import com.radzivon.bartoshyk.avif.coder.HeifCoder

/**
 * All third-party native codecs (AVIF / HEIC / JPEG XL) live in this single file.
 * If a library API changes, this is the only place to adjust.
 */
object NativeCodecs {
    private val heif by lazy { HeifCoder() }

    fun decodeHeif(bytes: ByteArray): Bitmap = heif.decode(bytes)
    fun encodeAvif(bmp: Bitmap, quality: Int): ByteArray = heif.encodeAvif(bmp, quality)
    fun encodeHeic(bmp: Bitmap, quality: Int): ByteArray = heif.encodeHeic(bmp, quality = quality)

    fun decodeJxl(bytes: ByteArray): Bitmap = JxlCoder.decode(bytes)
    fun encodeJxl(bmp: Bitmap, quality: Int): ByteArray =
        JxlCoder.encode(bmp, compressionOption = JxlCompressionOption.LOSSY, quality = quality)
}
