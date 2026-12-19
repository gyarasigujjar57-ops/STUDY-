package com.drs.studyworld

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun StudyVideoPlayer(url: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onBack) { Text("← Back") }
        Text(title, color = Color.White)
        AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player } },
            update = { it.player = player }, modifier = Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
fun StudyPdfViewer(url: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val pages = remember(url) { mutableStateListOf<Bitmap>() }
    var loading by remember(url) { mutableStateOf(true) }
    var error by remember(url) { mutableStateOf("") }

    LaunchedEffect(url) {
        loading = true
        error = ""
        try {
            val rendered = withContext(Dispatchers.IO) {
                val file = File.createTempFile("study-note-", ".pdf", context.cacheDir)
                val connection = URL(url).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 15000
                    connection.readTimeout = 20000
                    connection.setRequestProperty("Accept", "application/pdf")
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalArgumentException("PDF server returned HTTP $code")
                    val type = connection.contentType?.lowercase().orEmpty()
                    if (type.isNotBlank() && !type.contains("pdf") && !url.substringBefore('?').lowercase().endsWith(".pdf")) throw IllegalArgumentException("Server ne PDF file nahi bheji.")
                    if (connection.contentLengthLong > 30L * 1024L * 1024L) throw IllegalArgumentException("PDF 30 MB se badi hai.")
                    connection.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > 30L * 1024L * 1024L) throw IllegalArgumentException("PDF 30 MB se badi hai.")
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                } finally { connection.disconnect() }
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    PdfRenderer(fd).use { renderer ->
                        if (renderer.pageCount > 250) throw IllegalArgumentException("PDF me 250 se zyada pages hain.")
                        val bitmaps = ArrayList<Bitmap>()
                        for (index in 0 until renderer.pageCount) {
                            renderer.openPage(index).use { page ->
                                val scale = minOf(2f, 1400f / page.width.toFloat())
                                val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmaps.add(bitmap)
                            }
                        }
                        bitmaps
                    }
                } finally { fd.close(); file.delete() }
            }
            pages.clear()
            pages.addAll(rendered)
        } catch (e: Exception) { error = e.message ?: "PDF open nahi hua." }
        finally { loading = false }
    }
    DisposableEffect(pages) {
        onDispose { pages.forEach { if (!it.isRecycled) it.recycle() }; pages.clear() }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onBack) { Text("← Back") }
        Text(title, color = Color.White)
        if (loading) Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF9B9B))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(pages) { index, bitmap ->
                Text("Page ${index + 1}", color = Color(0xFFE8C36A))
                Image(bitmap.asImageBitmap(), contentDescription = "PDF page ${index + 1}", modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
