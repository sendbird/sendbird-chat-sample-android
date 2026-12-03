package com.sendbird.chat.module.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** A picked file copied into the app's files directory, ready to upload. */
data class PickedFile(val file: File, val name: String, val mimeType: String, val size: Int)

/**
 * The copies of picked files that file messages upload. The SDK uploads a [File], but pickers
 * return a content URI that may be revoked later, so the file is copied first.
 */
object UploadCopies {

    private const val TAG = "UploadCopies"
    private const val UPLOAD_DIR = "uploads"
    private const val PARTIAL_SUFFIX = ".part"

    // File systems allow 255 bytes per name, and the copy adds a UUID, "_" and PARTIAL_SUFFIX.
    private const val MAX_NAME_BYTES = 255 - 37 - PARTIAL_SUFFIX.length

    // A single thread keeps the picked files in the order they were picked.
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)

    // Deletions must finish even when the screen that started them is gone.
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /**
     * Copies the content of the given URI. Copying a large video takes long, so it runs on a
     * background thread.
     *
     * @return null on failure.
     */
    suspend fun create(context: Context, uri: Uri): PickedFile? {
        val appContext = context.applicationContext
        var copy: PickedFile? = null
        try {
            return withContext(dispatcher) { createBlocking(appContext, uri).also { copy = it } }
        } catch (e: CancellationException) {
            // The caller was cancelled while copying, so nothing will upload or delete the copy.
            delete(appContext, copy?.file)
            throw e
        }
    }

    private fun createBlocking(context: Context, uri: Uri): PickedFile? {
        val resolver = context.contentResolver
        var file: File? = null
        try {
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.let { ".$it" }.orEmpty()
            val name = toSafeFileName(displayName) ?: "file_${System.currentTimeMillis()}$extension"

            val dir = uploadDir(context)
            if (!dir.exists() && !dir.mkdirs()) return null
            // Copies run one at a time on this thread, so a partial copy here is left from a
            // process that was stopped while copying.
            dir.listFiles { f -> f.name.endsWith(PARTIAL_SUFFIX) }?.forEach { it.delete() }
            // A unique prefix keeps two picked files with the same name from overwriting each other.
            val target = File(dir, "${UUID.randomUUID()}_${name.truncateUtf8(MAX_NAME_BYTES)}")
            val partial = File(dir, target.name + PARTIAL_SUFFIX)
            file = partial

            val input = resolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
            input.use { source -> partial.outputStream().use { source.copyTo(it) } }
            // FileMessageCreateParams.fileSize is an Int.
            val size = partial.length()
            if (size > Int.MAX_VALUE) throw IOException("$size bytes is too large to send")
            if (!partial.renameTo(target)) throw IOException("Cannot rename $partial")
            file = target
            return PickedFile(target, name, mimeType, size.toInt())
        } catch (e: Exception) {
            Log.e(TAG, "Copying the picked file failed.", e)
            file?.delete()
            return null
        }
    }

    /**
     * Deletes a copy made by [create]. Call it only once no message can upload the file again:
     * the SDK keeps the file of a pending or failed message for its automatic resend and for
     * resendMessage().
     */
    fun delete(context: Context, file: File?) {
        if (file == null || uploadDir(context) != file.parentFile) return
        scope.launch { file.delete() }
    }

    /**
     * Deletes every copy made by [create]. Call it only after logout, which deletes the local cache
     * of the user. Until then, the local cache keeps pending and failed file messages with the path
     * of their copy across app restarts.
     */
    fun deleteAll(context: Context) {
        val dir = uploadDir(context)
        scope.launch { dir.listFiles()?.forEach { it.delete() } }
    }

    // Not in the cache directory, which the system may clear while a message still needs the file.
    private fun uploadDir(context: Context): File = File(context.applicationContext.filesDir, UPLOAD_DIR)
}

private val UNSAFE_FILE_NAME_CHARS = Regex("[\\x00-\\x1f:*?\"<>|]")

/**
 * File names come from other apps and other users, so they must not be used as paths as they are.
 * For example, "../../shared_prefs/x.xml" would write outside the target directory.
 *
 * @return The last path segment without separators or control characters, or null if nothing is left.
 */
fun toSafeFileName(name: String?): String? {
    if (name == null) return null
    val safeName = File(name.replace('\\', '/')).name
        .replace(UNSAFE_FILE_NAME_CHARS, "_")
        .trim()
    return safeName.takeUnless { it.isEmpty() || it == "." || it == ".." }
}

/** Shortens the name before its extension until it fits in [maxBytes] of UTF-8. */
private fun String.truncateUtf8(maxBytes: Int): String {
    if (toByteArray().size <= maxBytes) return this
    val extension = substringAfterLast('.', "").let { if (it.isEmpty() || it.length > 10) "" else ".$it" }
    var base = removeSuffix(extension)
    while (base.isNotEmpty() && (base + extension).toByteArray().size > maxBytes) {
        base = base.dropLast(if (base.length > 1 && base.last().isLowSurrogate()) 2 else 1)
    }
    return base + extension
}
