package com.imageconverter.app

import android.content.Context
import android.net.Uri
import com.imageconverter.app.core.OutFormat

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var format: OutFormat
        get() = runCatching { OutFormat.valueOf(sp.getString("format", "") ?: "") }.getOrDefault(OutFormat.WEBP)
        set(v) = sp.edit().putString("format", v.name).apply()

    var quality: Int
        get() = sp.getInt("quality", 85)
        set(v) = sp.edit().putInt("quality", v).apply()

    var maxSide: Int
        get() = sp.getInt("maxSide", 0)
        set(v) = sp.edit().putInt("maxSide", v).apply()

    var mergePdf: Boolean
        get() = sp.getBoolean("mergePdf", true)
        set(v) = sp.edit().putBoolean("mergePdf", v).apply()

    var treeUri: Uri?
        get() = sp.getString("tree", null)?.let(Uri::parse)
        set(v) = sp.edit().putString("tree", v?.toString()).apply()
}
