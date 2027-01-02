package com.cleanersms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache

/**
 * Decodes contact photos and sender logos no larger than they're shown: the image's size is read first,
 * then it's decoded at a power-of-two reduction, so a multi-megapixel photo never loads in full for a
 * 48dp avatar. Blocking: call off the main thread.
 *
 * Decoded bitmaps are kept in a small process-wide LRU cache keyed by URI and target size, so rows
 * scrolling back in, or sender logos toggled off and on again, draw from memory instead of decoding
 * again. [peek] is safe on the main thread for a synchronous cache hit.
 */
object ScaledBitmaps {
    private const val CACHE_BYTES = 12 * 1024 * 1024
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    private fun key(uri: Uri, maxPx: Int): String = "$maxPx|$uri"

    /** The already-decoded bitmap for [uri], or null when it still has to be decoded. */
    fun peek(uri: Uri, maxPx: Int): Bitmap? = cache.get(key(uri, maxPx))

    fun decode(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        val key = key(uri, maxPx)
        cache.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null; it fills in outWidth and outHeight instead
        (context.contentResolver.openInputStream(uri) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxPx) }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    /** Drops every cached bitmap, e.g. when the contacts provider changes. */
    fun clear() = cache.evictAll()

    /** The largest power of two that keeps the longer side at or above [maxPx], so it still looks sharp. */
    internal fun sampleSize(width: Int, height: Int, maxPx: Int): Int {
        val longer = maxOf(width, height)
        var sample = 1
        while (longer / (sample * 2) >= maxPx) sample *= 2
        return sample
    }
}
