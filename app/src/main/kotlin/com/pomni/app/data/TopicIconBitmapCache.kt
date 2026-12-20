package com.pomni.app.data

import android.graphics.Bitmap
import android.util.LruCache

/**
 * Кэш декодированных пользовательских иконок тематик. Прогревается на старте приложения
 * и при изменении списка тем, чтобы иконки рисовались сразу, без кадра с дефолтной иконкой.
 */
internal object TopicIconBitmapCache {
    const val TARGET_PX = 128
    private val cache = LruCache<String, Bitmap>(64)

    private fun key(path: String): String = "$path@$TARGET_PX"

    fun get(path: String?): Bitmap? {
        val p = path?.takeIf { it.isNotBlank() } ?: return null
        return cache.get(key(p))
    }

    fun put(path: String, bitmap: Bitmap) {
        cache.put(key(path), bitmap)
    }

    fun clear() {
        cache.evictAll()
    }

    suspend fun preload(iconStore: TopicIconStorage, path: String?): Bitmap? {
        val p = path?.takeIf { it.isNotBlank() } ?: return null
        cache.get(key(p))?.let { return it }
        val loaded = iconStore.loadBitmap(p, TARGET_PX) ?: return null
        cache.put(key(p), loaded)
        return loaded
    }
}
