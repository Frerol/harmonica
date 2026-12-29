package app.harmonica

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.sonorahq.sonora.core.coverKey
import java.io.File
import java.security.MessageDigest

/** How much the covers on disk may take before the oldest go. */
private const val DISK_LIMIT = 200L * 1024 * 1024

/**
 * Loads covers and keeps them, in memory at the size they are shown and on disk as they came.
 * `fetch` reads them through the core, since they may lie on a server at home.
 */
class Covers(private val folder: File, private val fetch: suspend (String) -> ByteArray) {
    private val memory = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).toInt(),
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val lanes = Semaphore(6)

    /** The cover when it is in memory already, so a list draws it without a blink. */
    fun ready(address: String, side: Int): Bitmap? = memory.get(key(address, side))

    suspend fun load(address: String, side: Int): Bitmap? {
        ready(address, side)?.let { return it }
        return try {
            withContext(Dispatchers.IO) {
                lanes.withPermit { decode(bytes(address), side) }
            }?.also { memory.put(key(address, side), it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("Harmonica", "a cover did not load: ${error.javaClass.simpleName}")
            null
        }
    }

    /** Drops the oldest covers on disk once they take too much. Blocking. */
    fun trim() {
        val files = folder.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        for (file in files) {
            total += file.length()
            if (total > DISK_LIMIT) file.delete()
        }
    }

    private suspend fun bytes(address: String): ByteArray {
        val file = File(folder, name(address))
        if (file.isFile) return file.readBytes()
        val bytes = fetch(address)
        folder.mkdirs()
        // Written aside first, so a cover cut short is never taken for a whole one.
        val part = File.createTempFile("cover", null, folder)
        part.writeBytes(bytes)
        if (!part.renameTo(file)) part.delete()
        return bytes
    }

    private fun decode(bytes: ByteArray, side: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (minOf(options.outWidth, options.outHeight) / (sample * 2) >= side) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** `coverKey` leaves out what signs an address, so no name on disk holds a sign-in. */
    private fun key(address: String, side: Int) = "${coverKey(address)}@$side"

    private fun name(address: String) = MessageDigest.getInstance("SHA-256")
        .digest(coverKey(address).toByteArray())
        .joinToString("") { "%02x".format(it) }
}
