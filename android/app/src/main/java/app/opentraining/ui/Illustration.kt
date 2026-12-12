package app.opentraining.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opentraining.otp.Catalogue
import app.opentraining.otp.CatalogueEntry
import com.caverock.androidsvg.RenderOptions
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The library's exercise drawings (spec/illustrations, shipped as assets), rendered once per size and kept in memory. */
private object Illustrations {
    private var files: Set<String>? = null
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** The illustration's asset path when the app ships it; null for custom exercises and missing files. */
    fun pathFor(ctx: Context, entry: CatalogueEntry?): String? {
        val path = entry?.illustration ?: return null
        val have = files ?: (runCatching { ctx.assets.list("illustrations")?.toSet() }.getOrNull() ?: emptySet()).also { files = it }
        return path.takeIf { it.substringAfterLast('/') in have }
    }

    fun cached(path: String, width: Int): ImageBitmap? = cache.get("$path@$width")

    suspend fun render(ctx: Context, path: String, width: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        cached(path, width) ?: runCatching {
            val svg = ctx.assets.open(path).use { SVG.getFromInputStream(it) }
            val height = width / 2 // drawn 664 × 332
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            svg.renderToCanvas(android.graphics.Canvas(bmp), RenderOptions().viewPort(0f, 0f, width.toFloat(), height.toFloat()))
            bmp.asImageBitmap().also { cache.put("$path@$width", it) }
        }.getOrNull()
    }
}

/**
 * The exercise's drawing from the library, full width at 2:1. Shows nothing for custom
 * exercises or when the app has no drawing for it.
 */
@Composable
fun ExerciseIllustration(exerciseId: String?, name: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val path = Illustrations.pathFor(ctx, Catalogue.entry(exerciseId)) ?: return
    BoxWithConstraints(
        modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(14.dp)).background(C.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        val width = constraints.maxWidth
        // key(): produceState's value survives key changes, so without it a reused slot (another day,
        // the next exercise) kept showing the previous exercise's drawing.
        key(path, width) {
            val bmp by produceState(Illustrations.cached(path, width), path, width) {
                if (value == null) value = Illustrations.render(ctx, path, width)
            }
            bmp?.let { Image(it, "How to do $name", Modifier.fillMaxSize()) }
        }
    }
}

/** The library's three cues and the muscles worked; nothing for exercises outside the library. */
@Composable
fun ExerciseCues(exerciseId: String?, modifier: Modifier = Modifier) {
    val entry = Catalogue.entry(exerciseId) ?: return
    if (entry.cues.isEmpty() && entry.muscles == null) return
    Column(modifier) {
        entry.cues.forEachIndexed { i, cue ->
            Row(Modifier.padding(top = if (i == 0) 0.dp else 6.dp)) {
                Text("${i + 1}", style = Body.copy(color = C.accentText, fontWeight = FontWeight.SemiBold), modifier = Modifier.width(22.dp))
                Text(cue, style = Body)
            }
        }
        val m = entry.muscles
        if (m != null && m.primary.isNotEmpty()) {
            val also = m.secondary.takeIf { it.isNotEmpty() }?.let { " · also ${muscleList(it)}" } ?: ""
            Text("Works ${muscleList(m.primary)}$also", style = Support.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 10.dp))
        }
    }
}

private fun muscleList(ids: List<String>) = ids.joinToString(", ") { it.replace('_', ' ') }
