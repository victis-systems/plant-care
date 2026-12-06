package systems.victis.plantcare

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/** A plant's photo: picked with the phone's own picker (no storage or camera permission), shrunk and kept in the app. */
object Photos {
    private const val MAX_SIDE = 1280

    fun dir(ctx: Context): File = File(ctx.filesDir, "photos").apply { mkdirs() }

    fun file(ctx: Context, name: String): File? =
        if (name.matches(Regex("[A-Za-z0-9_-]{1,64}\\.jpg"))) File(dir(ctx), name) else null

    fun delete(ctx: Context, name: String) { file(ctx, name)?.delete() }

    /** Copies the picked picture in, returns its file name, or null if it couldn't be read. */
    fun import(ctx: Context, uri: Uri, plantId: String): String? = try {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            val turn = cr.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            if (bmp == null) null else {
                val scale = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
                if (turn != 0f || scale < 1f) {
                    val m = Matrix().apply { if (scale < 1f) postScale(scale, scale); postRotate(turn) }
                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                }
                val name = "$plantId-${System.currentTimeMillis()}.jpg".takeLast(64).trimStart('-')
                val out = file(ctx, name) ?: return null
                out.outputStream().use { bmp!!.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                name
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    fun load(ctx: Context, name: String?): Bitmap? {
        val f = name?.let { file(ctx, it) } ?: return null
        if (!f.exists()) return null
        return try { BitmapFactory.decodeFile(f.path) } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }
}
