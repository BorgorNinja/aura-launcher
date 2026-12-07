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

/**
 * Process-scoped icon cache with a fixed memory budget and bounded background
 * loading. Icons are rasterized directly at their display resolution to avoid
 * allocating large intermediate bitmaps for unusually large source drawables.
 */
object IconCache {

    private const val TARGET_PX = 108
    private val BYTES_PER_ICON = TARGET_PX * TARGET_PX * 4
    private const val MAX_BYTES = 20 * 1024 * 1024
    private const val PRELOAD_CONCURRENCY = 4

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = BYTES_PER_ICON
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
        val bitmap = Bitmap.createBitmap(TARGET_PX, TARGET_PX, Bitmap.Config.ARGB_8888)
        try {
            setBounds(0, 0, TARGET_PX, TARGET_PX)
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
