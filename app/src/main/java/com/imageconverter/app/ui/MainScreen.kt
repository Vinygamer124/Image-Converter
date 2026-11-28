package com.imageconverter.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import android.util.LruCache
import com.imageconverter.app.MainViewModel
import com.imageconverter.app.R
import com.imageconverter.app.Status
import com.imageconverter.app.UiItem
import com.imageconverter.app.UiState
import com.imageconverter.app.core.ImageLoaderX
import com.imageconverter.app.core.OutFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val MAX_SIDES = listOf(0, 4096, 2560, 1920, 1280, 1024, 512)

private object ThumbCache {
    val lru = object : LruCache<Uri, Bitmap>(24 * 1024) {
        override fun sizeOf(key: Uri, value: Bitmap) = value.byteCount / 1024
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addUris(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setTree(uri)
    }
    val launchPicker = { pickImages.launch(arrayOf("image/*")) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        floatingActionButton = {
            if (state.items.isNotEmpty() && !state.running) {
                ExtendedFloatingActionButton(
                    onClick = vm::startConvert,
                    icon = { Icon(Icons.Default.Refresh, null) },
                    text = { Text(stringResource(R.string.convert) + " (${state.items.size})") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.items.isEmpty()) {
                EmptyState(onPick = launchPicker)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        HeaderRow(state.items.size, state.running, launchPicker, vm::clear)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SettingsCard(state, vm) { pickFolder.launch(null) }
                    }
                    items(state.items, key = { it.id }) { item ->
                        ImageCell(item, state.running) { vm.remove(item.id) }
                    }
                }
            }
        }
    }

    if (state.running) ProgressDialog(state, vm::cancel)
    if (state.showResult) ResultSheet(state, vm::dismissResult) { shareResults(context, state) }
}

@Composable
private fun EmptyState(onPick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(112.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.ic_photo), null, Modifier.size(64.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPick) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.pick_images))
        }
    }
}

@Composable
private fun HeaderRow(count: Int, running: Boolean, onAdd: () -> Unit, onClear: () -> Unit) {
    val res = LocalContext.current.resources
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            res.getQuantityString(R.plurals.selected_count, count, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClear, enabled = !running) { Text(stringResource(R.string.clear_all)) }
        FilledTonalButton(onClick = onAdd, enabled = !running) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text(stringResource(R.string.add_more))
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsCard(state: UiState, vm: MainViewModel, onPickFolder: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(stringResource(R.string.section_format))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutFormat.entries.forEach { f ->
                    FilterChip(
                        selected = state.format == f,
                        onClick = { vm.setFormat(f) },
                        label = { Text(f.label) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            if (state.format.lossy) {
                Label(stringResource(R.string.section_quality) + " · " + stringResource(R.string.quality_value, state.quality))
                Slider(
                    value = state.quality.toFloat(),
                    onValueChange = { vm.setQuality(it.roundToInt().coerceIn(1, 100)) },
                    valueRange = 1f..100f,
                )
            } else if (!state.format.isDocument) {
                Text(
                    stringResource(R.string.lossless_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Label(stringResource(R.string.section_size))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MAX_SIDES.forEach { m ->
                    FilterChip(
                        selected = state.maxSide == m,
                        onClick = { vm.setMaxSide(m) },
                        label = { Text(if (m == 0) stringResource(R.string.size_original) else "$m px") },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            if (state.format == OutFormat.PDF) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.merge_pdf), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.mergePdf, onCheckedChange = vm::setMergePdf)
                }
                Text(
                    stringResource(R.string.pdf_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Label(stringResource(R.string.section_output))
            Text(
                state.treeUri?.let { Uri.decode(it.lastPathSegment ?: it.toString()) } ?: stringResource(R.string.output_default),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickFolder) { Text(stringResource(R.string.choose_folder)) }
                if (state.treeUri != null) {
                    TextButton(onClick = { vm.setTree(null) }) { Text(stringResource(R.string.use_default)) }
                }
            }
        }
    }
}

@Composable
private fun ImageCell(item: UiItem, running: Boolean, onRemove: () -> Unit) {
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Thumb(item.src.uri, Modifier.fillMaxSize())
        Text(
            item.src.name,
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when (item.status) {
            Status.Working -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 3.dp)
            }
            Status.Done -> Icon(
                Icons.Default.CheckCircle, stringResource(R.string.done_desc),
                Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).background(Color.White, CircleShape),
                tint = Color(0xFF2E7D32),
            )
            Status.Failed -> Icon(
                Icons.Default.Warning, stringResource(R.string.failed_desc),
                Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).background(Color.White, CircleShape).padding(2.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Status.Idle -> {}
        }
        if (!running) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onRemove),
                Alignment.Center,
            ) {
                Icon(Icons.Default.Close, stringResource(R.string.remove_desc), Modifier.size(14.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun Thumb(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        val cached = ThumbCache.lru.get(uri)
        value = if (cached != null) cached.asImageBitmap() else withContext(Dispatchers.IO) {
            runCatching { ImageLoaderX.decodeThumb(context, uri, 256) }.getOrNull()
                ?.also { ThumbCache.lru.put(uri, it) }?.asImageBitmap()
        }
    }
    bmp?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

@Composable
private fun ProgressDialog(state: UiState, onCancel: () -> Unit) {
    val total = state.items.size
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.converting)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else state.processed.toFloat() / total },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${state.processed} / $total", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultSheet(state: UiState, onDismiss: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    val done = state.items.filter { it.status == Status.Done }
    val failed = state.items.filter { it.status == Status.Failed }
    val inBytes = done.sumOf { it.src.size }
    val outBytes = done.sumOf { it.outBytes }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.result_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.result_summary, done.size, state.items.size), style = MaterialTheme.typography.bodyLarge)
            if (done.isNotEmpty() && inBytes > 0 && outBytes > 0) {
                val pct = ((outBytes - inBytes) * 100.0 / inBytes).roundToInt()
                Text(
                    stringResource(
                        R.string.result_size,
                        Formatter.formatShortFileSize(context, inBytes),
                        Formatter.formatShortFileSize(context, outBytes),
                        (if (pct > 0) "+" else "") + "$pct%",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (failed.isNotEmpty()) {
                Text(stringResource(R.string.result_failed_title, failed.size), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                failed.take(5).forEach {
                    Text("• ${it.src.name}: ${it.error ?: ""}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                if (done.isNotEmpty()) {
                    Button(onClick = onShare) {
                        Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.share))
                    }
                }
            }
        }
    }
}

private fun shareResults(context: Context, state: UiState) {
    val uris = state.items.filter { it.status == Status.Done }.mapNotNull { it.outUri }.distinct()
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.type = if (uris.size == 1) state.format.mime else "*/*"
    val clip = ClipData.newRawUri("", uris.first())
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    intent.clipData = clip
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}
