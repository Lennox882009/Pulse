package app.pulse.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

/** Una foto pronta da allegare: versione per l'AI e miniatura per la cronologia. */
data class Attachment(val data: String, val thumb: String)

object ImageUtil {
    const val MAX_PHOTOS = 4
    const val SEND_PX = 1000
    const val THUMB_PX = 240

    /** Dimensioni ridotte in modo che il lato lungo non superi [max], senza mai ingrandire. */
    fun fit(w: Int, h: Int, max: Int): Pair<Int, Int> {
        val longest = maxOf(w, h)
        if (longest <= max || longest <= 0) return w to h
        val f = max.toDouble() / longest
        return maxOf(1, Math.round(w * f).toInt()) to maxOf(1, Math.round(h * f).toInt())
    }

    private fun toBase64(bmp: Bitmap, quality: Int): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun decode(context: Context, uri: Uri, max: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = fit(info.size.width, info.size.height, max)
            decoder.setTargetSize(w, h)
        }
    }

    /** Legge la foto (rispettando la rotazione), la riduce a ~1000 px e crea la miniatura. Null se il file non è leggibile. */
    fun prepare(context: Context, uri: Uri): Attachment? = runCatching {
        val big = decode(context, uri, SEND_PX)
        val (tw, th) = fit(big.width, big.height, THUMB_PX)
        val small = Bitmap.createScaledBitmap(big, tw, th, true)
        Attachment(toBase64(big, 80), toBase64(small, 70))
    }.getOrNull()

    /** Come [prepare] ma più grande (testo piccolo, ad esempio una tabella): solo la versione per l'AI. */
    fun prepareLarge(context: Context, uri: Uri, max: Int = 1800): String? = runCatching { toBase64(decode(context, uri, max), 85) }.getOrNull()

    fun decodeThumb(b64: String): Bitmap? = runCatching {
        val bytes = Base64.decode(b64, Base64.NO_WRAP)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
