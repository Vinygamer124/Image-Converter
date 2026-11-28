package com.imageconverter.app.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Hand-written encoders for formats Android cannot write natively. */
object RawWriters {

    /** 24-bit uncompressed BMP (bitmap must already be opaque). */
    fun writeBmp(bmp: Bitmap, out: OutputStream) {
        val w = bmp.width
        val h = bmp.height
        val rowSize = (w * 3 + 3) and 3.inv()
        val dataSize = rowSize * h
        val hd = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN)
        hd.put('B'.code.toByte()).put('M'.code.toByte())
        hd.putInt(54 + dataSize).putInt(0).putInt(54)
        hd.putInt(40).putInt(w).putInt(h).putShort(1).putShort(24)
        hd.putInt(0).putInt(dataSize).putInt(2835).putInt(2835).putInt(0).putInt(0)
        out.write(hd.array())
        val px = IntArray(w)
        val row = ByteArray(rowSize)
        for (y in h - 1 downTo 0) {
            bmp.getPixels(px, 0, w, 0, y, w, 1)
            var i = 0
            for (x in 0 until w) {
                val p = px[x]
                row[i++] = p.toByte()
                row[i++] = (p shr 8).toByte()
                row[i++] = (p shr 16).toByte()
            }
            out.write(row)
        }
    }

    /** Baseline uncompressed RGBA TIFF (little endian, single strip). */
    fun writeTiff(bmp: Bitmap, out: OutputStream) {
        val w = bmp.width
        val h = bmp.height
        val dataSize = w.toLong() * h * 4
        require(dataSize < Int.MAX_VALUE - 1024) { "Image too large for TIFF" }
        val entries = 11
        val bpsOffset = 8 + 2 + entries * 12 + 4
        val dataOffset = bpsOffset + 8
        val b = ByteBuffer.allocate(dataOffset).order(ByteOrder.LITTLE_ENDIAN)
        b.put('I'.code.toByte()).put('I'.code.toByte()).putShort(42).putInt(8)
        b.putShort(entries.toShort())
        fun entry(tag: Int, type: Int, count: Int, value: Int) {
            b.putShort(tag.toShort()).putShort(type.toShort()).putInt(count)
            if (type == 3 && count == 1) b.putShort(value.toShort()).putShort(0) else b.putInt(value)
        }
        entry(256, 4, 1, w)
        entry(257, 4, 1, h)
        entry(258, 3, 4, bpsOffset)
        entry(259, 3, 1, 1)          // no compression
        entry(262, 3, 1, 2)          // RGB
        entry(273, 4, 1, dataOffset)
        entry(277, 3, 1, 4)          // RGBA
        entry(278, 4, 1, h)
        entry(279, 4, 1, dataSize.toInt())
        entry(284, 3, 1, 1)          // chunky
        entry(338, 3, 1, 2)          // unassociated alpha
        b.putInt(0)
        repeat(4) { b.putShort(8) }
        out.write(b.array())

        val px = IntArray(w)
        val row = ByteArray(w * 4)
        for (y in 0 until h) {
            bmp.getPixels(px, 0, w, 0, y, w, 1)
            var i = 0
            for (x in 0 until w) {
                val p = px[x]
                row[i++] = (p shr 16).toByte()
                row[i++] = (p shr 8).toByte()
                row[i++] = p.toByte()
                row[i++] = (p ushr 24).toByte()
            }
            out.write(row)
        }
    }

    /** QOI ("Quite OK Image") lossless encoder, RGBA. */
    fun writeQoi(bmp: Bitmap, out: OutputStream) {
        val w = bmp.width
        val h = bmp.height
        val hd = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
        hd.put("qoif".toByteArray(Charsets.US_ASCII)).putInt(w).putInt(h).put(4).put(0)
        out.write(hd.array())

        val index = IntArray(64)
        var prev = 0xFF000000.toInt()
        var run = 0
        val px = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(px, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = px[x]
                if (p == prev) {
                    run++
                    if (run == 62) { out.write(0xC0 or (run - 1)); run = 0 }
                } else {
                    if (run > 0) { out.write(0xC0 or (run - 1)); run = 0 }
                    val r = (p shr 16) and 255
                    val g = (p shr 8) and 255
                    val bl = p and 255
                    val a = p ushr 24
                    val hash = (r * 3 + g * 5 + bl * 7 + a * 11) % 64
                    if (index[hash] == p) {
                        out.write(hash)
                    } else {
                        index[hash] = p
                        val pr = (prev shr 16) and 255
                        val pg = (prev shr 8) and 255
                        val pb = prev and 255
                        val pa = prev ushr 24
                        if (a == pa) {
                            val vr = (r - pr).toByte().toInt()
                            val vg = (g - pg).toByte().toInt()
                            val vb = (bl - pb).toByte().toInt()
                            val vgr = vr - vg
                            val vgb = vb - vg
                            if (vr in -2..1 && vg in -2..1 && vb in -2..1) {
                                out.write(0x40 or ((vr + 2) shl 4) or ((vg + 2) shl 2) or (vb + 2))
                            } else if (vgr in -8..7 && vg in -32..31 && vgb in -8..7) {
                                out.write(0x80 or (vg + 32))
                                out.write(((vgr + 8) shl 4) or (vgb + 8))
                            } else {
                                out.write(0xFE); out.write(r); out.write(g); out.write(bl)
                            }
                        } else {
                            out.write(0xFF); out.write(r); out.write(g); out.write(bl); out.write(a)
                        }
                    }
                }
                prev = p
            }
        }
        if (run > 0) out.write(0xC0 or (run - 1))
        out.write(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 1))
    }

    /** Multi-size ICO (16–256 px, PNG-compressed entries). */
    fun writeIco(bmp: Bitmap, out: OutputStream) {
        val sizes = intArrayOf(16, 32, 48, 64, 128, 256)
        val pngs = sizes.map { s ->
            val canvasBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val scale = min(s.toFloat() / bmp.width, s.toFloat() / bmp.height)
            val dw = max(1, (bmp.width * scale).toInt())
            val dh = max(1, (bmp.height * scale).toInt())
            val scaled = Bitmap.createScaledBitmap(halve(bmp, dw, dh), dw, dh, true)
            val c = Canvas(canvasBmp)
            val dst = RectF((s - dw) / 2f, (s - dh) / 2f, (s + dw) / 2f, (s + dh) / 2f)
            c.drawBitmap(scaled, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            val bos = ByteArrayOutputStream()
            canvasBmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
            canvasBmp.recycle()
            if (scaled !== bmp) scaled.recycle()
            bos.toByteArray()
        }
        val head = ByteBuffer.allocate(6 + 16 * sizes.size).order(ByteOrder.LITTLE_ENDIAN)
        head.putShort(0).putShort(1).putShort(sizes.size.toShort())
        var offset = head.capacity()
        sizes.forEachIndexed { i, s ->
            val dim = if (s >= 256) 0 else s
            head.put(dim.toByte()).put(dim.toByte()).put(0).put(0)
            head.putShort(1).putShort(32).putInt(pngs[i].size).putInt(offset)
            offset += pngs[i].size
        }
        out.write(head.array())
        pngs.forEach { out.write(it) }
    }

    /** Repeated halving gives much cleaner downscales than one bilinear jump. */
    private fun halve(src: Bitmap, tw: Int, th: Int): Bitmap {
        var cur = src
        while (cur.width / 2 >= tw * 2 && cur.height / 2 >= th * 2) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== src) cur.recycle()
            cur = next
        }
        return cur
    }
}
