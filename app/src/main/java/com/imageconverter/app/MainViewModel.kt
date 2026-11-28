package com.imageconverter.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imageconverter.app.core.ConvertOptions
import com.imageconverter.app.core.Converter
import com.imageconverter.app.core.OutFormat
import com.imageconverter.app.core.SourceImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class Status { Idle, Working, Done, Failed }

data class UiItem(
    val id: Long,
    val src: SourceImage,
    val status: Status = Status.Idle,
    val outUri: Uri? = null,
    val outBytes: Long = 0,
    val error: String? = null,
)

data class UiState(
    val items: List<UiItem> = emptyList(),
    val format: OutFormat = OutFormat.WEBP,
    val quality: Int = 85,
    val maxSide: Int = 0,
    val mergePdf: Boolean = true,
    val treeUri: Uri? = null,
    val running: Boolean = false,
    val processed: Int = 0,
    val showResult: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val converter = Converter(app)
    private var nextId = 0L
    private var job: Job? = null

    private val _state = MutableStateFlow(
        UiState(
            format = prefs.format,
            quality = prefs.quality,
            maxSide = prefs.maxSide,
            mergePdf = prefs.mergePdf,
            treeUri = prefs.treeUri,
        ),
    )
    val state: StateFlow<UiState> = _state

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val known = _state.value.items.map { it.src.uri }.toSet()
            val fresh = withContext(Dispatchers.IO) {
                uris.distinct().filter { it !in known }.map { describe(it) }
            }
            _state.update { s ->
                s.copy(items = s.items + fresh.map { UiItem(nextId++, it) }, showResult = false)
            }
        }
    }

    fun handleIntent(intent: Intent?) {
        intent ?: return
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(streamUri(intent))
            Intent.ACTION_SEND_MULTIPLE -> streamUris(intent)
            else -> emptyList()
        }
        addUris(uris)
    }

    @Suppress("DEPRECATION")
    private fun streamUri(i: Intent): Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamUris(i: Intent): List<Uri> =
        (if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)) ?: emptyList()

    private fun describe(uri: Uri): SourceImage {
        var name = uri.lastPathSegment ?: "image"
        var size = 0L
        runCatching {
            getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.let { name = it }
                        size = c.getLong(1)
                    }
                }
        }
        return SourceImage(uri, name, size)
    }

    fun remove(id: Long) = _state.update { s -> s.copy(items = s.items.filterNot { it.id == id }) }
    fun clear() = _state.update { it.copy(items = emptyList(), showResult = false, processed = 0) }
    fun dismissResult() = _state.update { it.copy(showResult = false) }

    fun setFormat(f: OutFormat) { prefs.format = f; _state.update { it.copy(format = f) } }
    fun setQuality(q: Int) { prefs.quality = q; _state.update { it.copy(quality = q) } }
    fun setMaxSide(m: Int) { prefs.maxSide = m; _state.update { it.copy(maxSide = m) } }
    fun setMergePdf(b: Boolean) { prefs.mergePdf = b; _state.update { it.copy(mergePdf = b) } }

    fun setTree(uri: Uri?) {
        val app = getApplication<Application>()
        prefs.treeUri?.takeIf { it != uri }?.let {
            runCatching { app.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        if (uri != null) {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        prefs.treeUri = uri
        _state.update { it.copy(treeUri = uri) }
    }

    fun cancel() { job?.cancel() }

    fun startConvert() {
        val s = _state.value
        if (s.running || s.items.isEmpty()) return
        val opts = ConvertOptions(s.format, s.quality, s.maxSide, s.mergePdf, s.treeUri)
        _state.update { st ->
            st.copy(
                running = true, processed = 0, showResult = false,
                items = st.items.map { it.copy(status = Status.Idle, outUri = null, outBytes = 0, error = null) },
            )
        }
        job = viewModelScope.launch {
            try {
                if (opts.format == OutFormat.PDF && opts.mergePdf) runMergedPdf(opts) else runEach(opts)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _state.update { st ->
                    st.copy(
                        running = false,
                        showResult = st.items.any { it.status == Status.Done || it.status == Status.Failed },
                        items = st.items.map { if (it.status == Status.Working) it.copy(status = Status.Idle) else it },
                    )
                }
            }
        }
    }

    private suspend fun runEach(opts: ConvertOptions) {
        val sem = Semaphore(2)
        val items = _state.value.items
        coroutineScope {
            items.map { item ->
                async(Dispatchers.Default) {
                    sem.withPermit {
                        patch(item.id) { it.copy(status = Status.Working) }
                        try {
                            val r = converter.convertOne(item.src, opts)
                            patch(item.id) { it.copy(status = Status.Done, outUri = r.outUri, outBytes = r.outBytes) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            patch(item.id) { it.copy(status = Status.Failed, error = t.message ?: t.javaClass.simpleName) }
                        }
                        _state.update { it.copy(processed = it.processed + 1) }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun runMergedPdf(opts: ConvertOptions) = withContext(Dispatchers.Default) {
        val items = _state.value.items
        try {
            val r = converter.convertMergedPdf(items.map { it.src }, opts) { i ->
                patch(items[i].id) { it.copy(status = Status.Working) }
                _state.update { it.copy(processed = i + 1) }
            }
            // Only the first row carries the output file so size totals stay correct.
            items.forEachIndexed { i, item ->
                patch(item.id) {
                    it.copy(status = Status.Done, outUri = r.outUri, outBytes = if (i == 0) r.outBytes else 0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            items.forEach { item -> patch(item.id) { it.copy(status = Status.Failed, error = msg) } }
        }
    }

    private fun patch(id: Long, f: (UiItem) -> UiItem) =
        _state.update { s -> s.copy(items = s.items.map { if (it.id == id) f(it) else it }) }
}
