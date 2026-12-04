package com.cap0.studio.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Owns every PNG CAP0 writes: garment cut-outs, studio renders and share snapshots. */
class ImageStore(private val context: Context) {
    private val garmentDir: File get() = File(context.filesDir, "garments").apply { mkdirs() }
    private val renderDir: File get() = File(context.filesDir, "renders").apply { mkdirs() }
    val shareDir: File get() = File(context.cacheDir, "share").apply { mkdirs() }

    suspend fun saveGarmentPng(bitmap: Bitmap, tag: String): String = withContext(Dispatchers.IO) {
        val f = File(garmentDir, "${tag}_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        f.absolutePath
    }

    suspend fun saveRender(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val f = File(renderDir, "fit_${System.currentTimeMillis()}.png")
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
        f.absolutePath
    }

    suspend fun saveShare(bitmap: Bitmap, name: String): File = withContext(Dispatchers.IO) {
        val f = File(shareDir, name)
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
        f
    }

    suspend fun delete(vararg paths: String?) = withContext(Dispatchers.IO) {
        paths.filterNotNull().forEach { p ->
            val f = File(p)
            if (f.exists() && (f.path.startsWith(context.filesDir.path) || f.path.startsWith(context.cacheDir.path))) f.delete()
        }
    }

    fun storageBytes(): Long = (garmentDir.listFiles()?.sumOf { it.length() } ?: 0L) + (renderDir.listFiles()?.sumOf { it.length() } ?: 0L)
}
