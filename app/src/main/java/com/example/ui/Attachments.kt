package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.R
import com.example.crypto.VaultCryptoManager
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey

/** Archivo adjunto. Viaja dentro del mensaje cifrado como texto. */
data class Attachment(val fileId: String, val chunks: Int, val mime: String, val name: String) {
    fun toMessage() = "$PREFIX$fileId|$chunks|$mime|$name"

    companion object {
        private const val PREFIX = "📎|"
        fun parse(text: String): Attachment? {
            if (!text.startsWith(PREFIX)) return null
            val p = text.removePrefix(PREFIX).split("|", limit = 4)
            if (p.size != 4 || !p[0].matches(Regex("f_[a-f0-9]{20}"))) return null
            val chunks = p[1].toIntOrNull()?.takeIf { it in 1..MAX_CHUNKS } ?: return null
            return Attachment(p[0], chunks, p[2], safeName(p[3]))
        }
    }
}

private const val CHUNK_BYTES = 400_000
private const val MAX_BYTES = 8 * 1024 * 1024
private const val MAX_CHUNKS = MAX_BYTES / CHUNK_BYTES + 1

private fun safeName(name: String) =
    name.replace(Regex("[\\\\/|]"), "_").takeLast(80).ifBlank { "archivo" }.let { if (it == "." || it == "..") "archivo" else it }

/** Sube y baja archivos cifrados en pedazos dentro de Firestore (sin plan de pago). */
object FileTransfer {
    private fun chunks(context: Context, conversationId: String, fileId: String) =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            .collection("conversations").document(conversationId)
            .collection("files").document(fileId).collection("chunks")

    suspend fun upload(
        context: Context, uri: Uri, conversationId: String, ownerId: String,
        key: SecretKey, crypto: VaultCryptoManager
    ): Attachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "archivo"
        val bytes = resolver.openInputStream(uri)!!.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                require(out.size() <= MAX_BYTES) { "El archivo supera los 8 MB." }
            }
            out.toByteArray()
        }
        require(bytes.isNotEmpty()) { "El archivo está vacío." }
        val fileId = "f_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val total = (bytes.size + CHUNK_BYTES - 1) / CHUNK_BYTES
        for (i in 0 until total) {
            val part = bytes.copyOfRange(i * CHUNK_BYTES, minOf((i + 1) * CHUNK_BYTES, bytes.size))
            val encrypted = crypto.encryptMessage(Base64.encodeToString(part, Base64.NO_WRAP), key)
            chunks(context, conversationId, fileId).document(i.toString()).set(
                mapOf("ownerId" to ownerId, "data" to encrypted.ciphertextBase64, "iv" to encrypted.ivBase64)
            ).await()
        }
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        Attachment(fileId, total, mime, safeName(name))
    }

    suspend fun download(
        context: Context, conversationId: String, file: Attachment,
        key: SecretKey, crypto: VaultCryptoManager
    ): File = withContext(Dispatchers.IO) {
        val target = File(context.cacheDir, "adjuntos/${file.fileId}/${file.name}")
        if (target.exists()) return@withContext target
        val out = ByteArrayOutputStream()
        for (i in 0 until file.chunks) {
            val doc = chunks(context, conversationId, file.fileId).document(i.toString()).get().await()
            val text = crypto.decryptMessage(doc.getString("data")!!, doc.getString("iv")!!, key).getOrThrow()
            out.write(Base64.decode(text, Base64.NO_WRAP))
        }
        target.parentFile?.mkdirs()
        target.writeBytes(out.toByteArray())
        target
    }

    suspend fun delete(context: Context, conversationId: String, file: Attachment) {
        for (i in 0 until file.chunks) {
            chunks(context, conversationId, file.fileId).document(i.toString()).delete().await()
        }
    }
}
