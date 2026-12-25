package dev.aura.launcher.util

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Process-scoped icon cache with a fixed memory budget and bounded background
 * loading. Icons are rasterized at a size derived from screen density (56 dp,
 * clamped to 128–224 px), so they stay sharp on xxhdpi and xxxhdpi screens.
 * Call [configure] once at startup, before any icon is loaded.
 */
object IconCache {

    private const val MIN_PX = 128
    private const val MAX_PX = 224
    private const val MAX_BYTES = 32 * 1024 * 1024
    private const val PRELOAD_CONCURRENCY = 4

    @Volatile private var targetPx = MIN_PX

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }

    /** Sets the icon size from screen density. Call once from Application.onCreate. */
    fun configure(density: Float) {
        targetPx = (56f * density).roundToInt().coerceIn(MIN_PX, MAX_PX)
    }

    fun getSync(packageName: String): ImageBitmap? = cache.get(packageName)

    suspend fun getOrLoad(packageName: String, pm: PackageManager): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { loadAndCache(packageName, pm) }.getOrNull()
        }
    }

    /**
     * Load a small batch at a time. Creating one coroutine per installed app
     * can overwhelm IO and memory on devices with large app collections.
     */
    suspend fun preload(packages: List<String>, pm: PackageManager) {
        val missing = packages.distinct().filter { cache.get(it) == null }
        missing.chunked(PRELOAD_CONCURRENCY).forEach { batch ->
            coroutineScope {
                batch.map { pkg ->
                    async(Dispatchers.IO) {
                        runCatching { loadAndCache(pkg, pm) }
                    }
                }.awaitAll()
            }
        }
    }

    fun evict(packageName: String) { cache.remove(packageName) }
    fun clear() { cache.evictAll() }

    private fun loadAndCache(packageName: String, pm: PackageManager): ImageBitmap {
        cache.get(packageName)?.let { return it }
        val bitmap = pm.getApplicationIcon(packageName).toTargetBitmap()
        cache.put(packageName, bitmap)
        return bitmap
    }

    /**
     * Draw directly into the final-size bitmap. Drawing a drawable at its
     * intrinsic size and scaling afterward could briefly allocate several
     * megabytes per icon when a provider exposes a very large intrinsic size.
     */
    private fun Drawable.toTargetBitmap(): ImageBitmap {
        val px = targetPx
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        try {
            setBounds(0, 0, px, px)
            draw(Canvas(bitmap))
            val hardware = runCatching {
                bitmap.copy(Bitmap.Config.HARDWARE, false)
            }.getOrNull()
            return if (hardware != null) {
                bitmap.recycle()
                hardware.asImageBitmap()
            } else {
                bitmap.asImageBitmap()
            }
        } catch (error: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw error
        }
    }
}
