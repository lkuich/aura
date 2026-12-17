package net.prototux.aare.ui.car

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.graphics.SurfaceTexture
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.prototux.aare.Settings
import net.prototux.aare.ui.decodeWallpaper

// Aura, 2026-12-16. Only the phone picker owns URI grants. The parked album is a subset.
internal class DashboardPhotos(val grants: Set<String>, saved: Set<String>, choice: String?) {
    val gallery = grants.sorted()
    val album = gallery.filter { it in saved }.ifEmpty { gallery }
    // A removed URI or legacy preset must never be sent to the content resolver.
    val images = if (choice != null && choice in album) listOf(choice) + (album - choice) else album
}

@Composable
internal fun rememberDashboardPhotos(settings: Settings): DashboardPhotos {
    fun read() = DashboardPhotos(settings.featuredPhotos, settings.dashboardAlbum, settings.dashboardBackground)
    var photos by remember(settings) { mutableStateOf(read()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == "featured_photos" || key == "aura_album" || key == "aura_background") photos = read()
        }
        settings.registerListener(listener)
        onDispose { settings.unregisterListener(listener) }
    }
    return photos
}

internal class DashboardPhoto(val uri: String, val painter: BitmapPainter)

@Composable
internal fun dashboardPhoto(images: List<String>, thumbnail: Boolean = false): DashboardPhoto? {
    val context = LocalContext.current
    val photo by produceState<DashboardPhoto?>(null, images, thumbnail) {
        value = withContext(Dispatchers.IO) {
            images.firstNotNullOfOrNull { uri ->
                ensureActive()
                runCatching {
                    val bitmap = decodeWallpaper(context, Uri.parse(uri), if (thumbnail) 480 else 1920)
                    DashboardPhoto(uri, BitmapPainter(bitmap.asImageBitmap()))
                }.getOrNull()
            }
        }
    }
    // Keep the previous frame during decoding only while it is still shared and featured.
    return photo?.takeIf { it.uri in images }
}

@Composable
internal fun PhotoMenu(photos: DashboardPhotos, current: String?, gallery: Boolean, edit: Boolean, layout: () -> Unit,
                       pickPhoto: (() -> Unit)?, openGallery: () -> Unit, editAlbum: () -> Unit, close: () -> Unit,
                       save: (Set<String>) -> Unit, select: (String) -> Unit) {
    var draft by remember(photos, edit) { mutableStateOf(photos.album.toSet()) }
    val options = if (gallery || edit) photos.gallery else photos.album
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth(.85f)
        .background(Color(0xFC12161A), demoCard).border(1.dp, Color(0x20FFFFFF), demoCard)
        .padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(when { edit -> "Edit featured"; gallery -> "Gallery"; else -> "Featured" },
                Modifier.weight(1f), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            when {
                edit -> Text("Save (${draft.size})", Modifier.carClickable(shape, enabled = draft.isNotEmpty()) {
                    save(draft)
                }.padding(14.dp), color = if (draft.isEmpty()) Color.Gray else demoGold, fontSize = 18.sp)
                gallery -> if (options.isNotEmpty()) Text("Edit featured", Modifier.carClickable(shape, onClick = editAlbum)
                    .padding(14.dp), color = demoGold, fontSize = 18.sp)
                else -> Text("App layout", Modifier.carClickable(shape, onClick = layout)
                    .padding(14.dp), color = demoGold, fontSize = 18.sp)
            }
            val choose = pickPhoto.takeIf { gallery || options.isEmpty() }
            if (!edit && (!gallery || choose != null)) {
                Row(Modifier.clip(shape).background(demoGold.copy(alpha = .12f))
                    .carClickable(shape, onClick = choose ?: openGallery).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.PhotoLibrary, null, tint = demoGold)
                    Text(if (choose != null) "Choose photo" else "Gallery", color = demoGold, fontSize = 18.sp)
                }
            }
            Icon(Icons.Outlined.Close, "Close", Modifier.padding(start = 8.dp).size(48.dp)
                .carClickable(CircleShape, onClick = close).padding(11.dp), tint = Color.White)
        }
        Spacer(Modifier.height(14.dp))
        if (options.isEmpty()) {
            Column(Modifier.fillMaxWidth().height(150.dp).background(Color(0xFF1D2227), shape),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(36.dp), tint = demoGold)
                Text(if (gallery) "On your phone, open Dashboard and tap Add photos."
                    else "Choose a photo from your phone to get started.", color = Color.LightGray, fontSize = 18.sp)
            }
            return@Column
        }
        LazyVerticalGrid(GridCells.Fixed(options.size.coerceAtMost(3)),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(options, key = { _, uri -> uri }) { i, uri ->
                val checked = if (edit) uri in draft else current == uri
                val painter = dashboardPhoto(listOf(uri), thumbnail = true)?.painter
                Box(Modifier.fillMaxWidth().height(150.dp)
                    .clip(shape).background(Color(0xFF22272C))
                    .then(if (checked) Modifier.border(2.dp, demoGold, shape) else Modifier)
                    .semantics {
                        selected = checked
                        contentDescription = "Photo ${i + 1} of ${options.size}"
                    }.carClickable(shape, enabled = edit || painter != null) {
                        if (edit) draft = if (checked) draft - uri else draft + uri
                        else select(uri)
                    }) {
                    if (painter != null) Image(painter, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Outlined.PhotoLibrary, "Photo unavailable", Modifier.align(Alignment.Center), tint = Color.Gray)
                    if (checked) Icon(Icons.Outlined.Check, null, Modifier.align(Alignment.TopEnd)
                        .padding(10.dp).size(30.dp).background(demoGold, CircleShape).padding(5.dp), tint = Color.Black)
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.SilkWallpaper() {
    if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) return
    AndroidView(factory = ::SilkView, modifier = Modifier.matchParentSize(), onRelease = { it.release() })
}

private class SilkView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var media: MediaPlayer? = null
    init {
        isOpaque = false
        surfaceTextureListener = this
    }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        runCatching {
            val player = MediaPlayer()
            media = player
            context.assets.openFd("silk.mp4").use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val surface = Surface(texture)
            try { player.setSurface(surface) } finally { surface.release() }
            player.setVolume(0f, 0f)
            player.isLooping = true
            player.setOnErrorListener { _, _, _ -> release(); true }
            player.setOnPreparedListener {
                if (media === it) runCatching {
                    crop()
                    player.start()
                }.onFailure { release() }
            }
            player.prepareAsync()
        }.onFailure { release() }
    }
    private fun crop() {
        val player = media ?: return
        if (player.videoHeight <= 0 || player.videoWidth <= 0 || width == 0 || height == 0) return
        val ratio = player.videoWidth.toFloat() * height / (player.videoHeight * width)
        setTransform(android.graphics.Matrix().apply {
            setScale(maxOf(1f, ratio), maxOf(1f, 1f / ratio), width / 2f, height * .565f)
        })
    }
    fun release() {
        media?.release()
        media = null
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop()
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { release(); return true }
}
