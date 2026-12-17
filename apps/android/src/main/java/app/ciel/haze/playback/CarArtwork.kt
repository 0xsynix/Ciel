package app.ciel.haze.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import app.ciel.haze.data.model.NOTIFICATION_ART_PX
import app.ciel.haze.data.model.artworkAt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap

object CarArtwork {
    const val MAX_SIZE_PX = 1_024

    @Volatile var sizePx: Int = NOTIFICATION_ART_PX

    const val QR_PREFIX = "qr:"

    @Volatile private var signingKey: ByteArray = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }

    fun useSigningKey(key: ByteArray) {
        signingKey = key
    }

    private val base64 = java.util.Base64.getUrlEncoder().withoutPadding()

    private fun signature(url: String): String {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(signingKey, "HmacSHA256"))
        return base64.encodeToString(mac.doFinal(url.toByteArray()).copyOf(16))
    }

    fun register(url: String): String? {
        val readable = url.startsWith("android.resource://") || url.contains(".carart/")
        if (readable || !(url.startsWith("http://") || url.startsWith("https://") ||
                url.startsWith("file://") || url.startsWith("content://") || url.startsWith(QR_PREFIX))
        ) return null
        return base64.encodeToString(url.toByteArray()) + "." + signature(url)
    }

    fun lookup(key: String): String? {
        val url = runCatching { String(java.util.Base64.getUrlDecoder().decode(key.substringBefore('.'))) }.getOrNull()
            ?: return null
        val signed = key.substringAfter('.', missingDelimiterValue = "")
        return url.takeIf { java.security.MessageDigest.isEqual(signature(it).toByteArray(), signed.toByteArray()) }
    }

    suspend fun coverBytes(context: android.content.Context, url: String, px: Int = sizePx): ByteArray? {
        val key = "$px|$url"
        encoded[key]?.let { return it }
        return encodeCover(context, url, px)?.also { encoded.put(key, it) }
    }

    private val encoded = object : android.util.LruCache<String, ByteArray>(ENCODED_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    private const val ENCODED_CACHE_BYTES = 4 * 1024 * 1024

    private suspend fun encodeCover(context: android.content.Context, url: String, px: Int): ByteArray? {
        val source = url.artworkAt(if (isVideoStill(url)) maxOf(px, 480) else px) ?: url
        val request = ImageRequest.Builder(context).data(source).size(px)
            .scale(Scale.FILL).allowHardware(false).build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
        val (x, y, side) = squareCrop(bitmap.width, bitmap.height, url)
        val square = if (side == bitmap.width && side == bitmap.height) bitmap else Bitmap.createBitmap(bitmap, x, y, side, side)
        return ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private val loading = ConcurrentHashMap<String, CompletableDeferred<ByteArray?>>()

    suspend fun loadOnce(key: String, load: suspend () -> ByteArray?): ByteArray? {
        val mine = CompletableDeferred<ByteArray?>()
        loading.putIfAbsent(key, mine)?.let { return it.await() }
        try {
            return load().also { mine.complete(it) }
        } finally {
            mine.complete(null)
            loading.remove(key, mine)
        }
    }

    private val VIDEO_STILL = Regex("""ytimg\.com/vi(_webp)?/""")

    fun isVideoStill(url: String) = VIDEO_STILL.containsMatchIn(url)

    fun squareStill(url: String, authority: String): String? =
        if (isVideoStill(url)) register(url)?.let { "content://$authority/$it" } else null

    fun original(url: String): String =
        if (url.startsWith("content://") && url.contains(".carart/")) lookup(url.substringAfterLast('/')) ?: url else url

    fun squareCrop(width: Int, height: Int, url: String): Triple<Int, Int, Int> {
        val frame = if (isVideoStill(url)) minOf(height, width * 9 / 16) else height
        val side = minOf(width, frame)
        return Triple((width - side) / 2, (height - side) / 2, side)
    }
}

class CarArtworkProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.let { CarArtwork.useSigningKey(savedSigningKey(it)) }
        return true
    }

    private fun savedSigningKey(context: android.content.Context): ByteArray {
        val file = File(context.noBackupFilesDir, "carart.key")
        runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size == 32 }?.let { return it }
        return ByteArray(32).also {
            java.security.SecureRandom().nextBytes(it)
            runCatching { file.writeBytes(it) }
        }
    }

    private val loads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read-only")
        val context = context ?: throw FileNotFoundException(uri.toString())
        val key = uri.lastPathSegment
        val url = key?.let(CarArtwork::lookup) ?: throw FileNotFoundException(uri.toString())
        if (url.startsWith(CarArtwork.QR_PREFIX)) {
            return writeOnce(context, qrBitmap(url.removePrefix(CarArtwork.QR_PREFIX), NOTIFICATION_ART_PX).encoded(Bitmap.CompressFormat.PNG))
        }
        val (read, write) = ParcelFileDescriptor.createReliablePipe()
        loads.launch {
            try {
                val bytes = withTimeoutOrNull(5_000) { CarArtwork.loadOnce(key) { CarArtwork.coverBytes(context, url) } }
                if (bytes == null) write.closeWithError("no cover for $key")
                else ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(bytes) }
            } catch (e: Exception) {
                runCatching { write.closeWithError(e.toString()) }
            }
        }
        return read
    }

    private fun Bitmap.encoded(format: Bitmap.CompressFormat): ByteArray =
        ByteArrayOutputStream().also { compress(format, 90, it) }.toByteArray()

    private fun writeOnce(context: android.content.Context, bytes: ByteArray): ParcelFileDescriptor {
        val file = File.createTempFile("carart", null, context.cacheDir)
        try {
            file.writeBytes(bytes)
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            file.delete()
        }
    }

    private fun qrBitmap(text: String, sizePx: Int): Bitmap {
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
            text,
            com.google.zxing.BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L,
                com.google.zxing.EncodeHintType.MARGIN to 2,
            ),
        )
        val scale = (sizePx / matrix.width).coerceAtLeast(1)
        val size = matrix.width * scale
        val pixels = IntArray(size * size) { i ->
            if (matrix.get((i % size) / scale, (i / size) / scale)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    override fun getType(uri: Uri) = "image/*"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
