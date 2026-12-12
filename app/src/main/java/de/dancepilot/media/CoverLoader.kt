package de.dancepilot.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri

/** Reads the cover picture embedded in a music file (ID3 APIC and the like). */
object CoverLoader {
    /** Blocking; call from a background dispatcher. Null if the file has no picture or cannot be read. */
    fun load(context: Context, uri: Uri, maxSize: Int = 800): Bitmap? {
        // MediaMetadataRetriever is AutoCloseable only from Android 10 on, so it is released by hand.
        val retriever = MediaMetadataRetriever()
        val bytes = try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture
        } catch (_: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        } ?: return null
        // Covers can be several thousand pixels wide; decode them only as large as they are shown.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
