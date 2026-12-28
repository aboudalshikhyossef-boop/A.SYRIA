package com.example.data.database

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Arrays
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Copies user-selected content into app-private storage and encrypts it as a stream
 * with AES-GCM. Plaintext is never written to a temporary file.
 */
class VaultFileRepository(
    context: Context,
    private val dao: VaultItemDao
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val vaultDirectory = File(appContext.filesDir, "vault_items")
    private val previewDirectory = File(appContext.cacheDir, "vault_preview")
    private val ioMutex = Mutex()

    val items: Flow<List<VaultItem>> = dao.observeAll()

    suspend fun importFromUri(uri: Uri): VaultItem = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val displayName = queryDisplayName(uri)
            val resolvedMime = runCatching { resolver.getType(uri) }.getOrNull()
            val mimeType = if (resolvedMime.isNullOrBlank() || resolvedMime == "application/octet-stream") {
                inferMimeTypeFromName(displayName)
            } else {
                resolvedMime
            }
            val input = try {
                resolver.openInputStream(uri)
            } catch (error: SecurityException) {
                Log.e("A.SYRIA.Vault", "Permission denied opening picked stream: $uri", error)
                throw SecurityException("Permission denied while reading the selected file.", error)
            } catch (error: IOException) {
                Log.e("A.SYRIA.Vault", "I/O error opening picked stream: $uri", error)
                throw IOException("The selected file could not be read: ${error.localizedMessage ?: error.javaClass.simpleName}", error)
            } ?: run {
                Log.e("A.SYRIA.Vault", "ContentResolver returned null InputStream for: $uri")
                throw IOException("The selected file could not be opened.")
            }
            input.use { storeEncrypted(it, displayName, mimeType) }
        }
    }

    private fun inferMimeTypeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic", "heif" -> "image/heic"
            "txt", "md", "log", "csv", "json" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    suspend fun saveText(displayName: String, text: String): VaultItem = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            require(displayName.isNotBlank()) { "Enter a name for this text." }
            require(text.isNotBlank()) { "The text is empty." }
            text.byteInputStream(Charsets.UTF_8).use {
                storeEncrypted(it, displayName.trim(), "text/plain; charset=utf-8")
            }
        }
    }

    suspend fun updateText(id: String, displayName: String, text: String): VaultItem = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            require(displayName.isNotBlank()) { "Enter a name for this text." }
            require(text.isNotBlank()) { "The text is empty." }
            val existing = dao.getById(id) ?: throw IOException("The vault item no longer exists.")
            val oldFile = resolveVaultFile(existing.storedFileName)
            val updated = text.byteInputStream(Charsets.UTF_8).use {
                storeEncrypted(it, displayName.trim(), "text/plain; charset=utf-8")
            }
            try {
                dao.deleteById(id)
                if (oldFile.exists()) oldFile.delete()
                updated
            } catch (error: Exception) {
                throw error
            }
        }
    }

    suspend fun exportToUri(id: String, destination: Uri) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val item = dao.getById(id) ?: throw IOException("The vault item no longer exists.")
            val encryptedFile = resolveVaultFile(item.storedFileName)
            if (!encryptedFile.isFile) throw IOException("The encrypted vault file is missing.")
            // Verify the authentication tag before any plaintext is written to an export destination.
            verifyEncryptedFile(encryptedFile)
            val output = resolver.openOutputStream(destination, "w")
                ?: throw IOException("The destination could not be opened.")
            output.use { decryptInto(encryptedFile, it) }
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val item = dao.getById(id) ?: return@withLock
            val file = resolveVaultFile(item.storedFileName)
            if (file.exists() && !file.delete()) {
                throw IOException("The encrypted file could not be removed.")
            }
            dao.deleteById(id)
        }
    }

    /**
     * Decrypts a vault item strictly into memory after verifying its AES-GCM tag.
     * Enforces [maxBytes] to guard against out-of-memory failures on large files.
     */
    suspend fun readDecryptedBytes(
        id: String,
        maxBytes: Long = MAX_PREVIEW_BYTES
    ): Pair<VaultItem, ByteArray> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val item = dao.getById(id) ?: throw IOException("The vault item no longer exists.")
            if (item.sizeBytes > maxBytes) {
                throw IOException("File is too large for in-app preview.")
            }
            val encryptedFile = resolveVaultFile(item.storedFileName)
            if (!encryptedFile.isFile) throw IOException("The encrypted vault file is missing.")
            verifyEncryptedFile(encryptedFile)
            val buffer = ByteArrayOutputStream(item.sizeBytes.coerceIn(0L, maxBytes).toInt())
            decryptInto(encryptedFile, buffer, maxBytes)
            item to buffer.toByteArray()
        }
    }

    /**
     * Android's [android.graphics.pdf.PdfRenderer] requires a seekable ParcelFileDescriptor
     * on API 33+, so PDF preview decrypts only after verifying the GCM tag into an
     * app-private cache file that the caller deletes immediately on close via [clearPreviewCache].
     */
    suspend fun decryptToTempPreviewFile(
        id: String,
        maxBytes: Long = MAX_PDF_PREVIEW_BYTES
    ): Pair<VaultItem, File> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            clearPreviewDirectoryLocked()
            val item = dao.getById(id) ?: throw IOException("The vault item no longer exists.")
            if (item.sizeBytes > maxBytes) {
                throw IOException("PDF is too large for in-app preview.")
            }
            val encryptedFile = resolveVaultFile(item.storedFileName)
            if (!encryptedFile.isFile) throw IOException("The encrypted vault file is missing.")
            verifyEncryptedFile(encryptedFile)
            if (!previewDirectory.exists() && !previewDirectory.mkdirs()) {
                throw IOException("The private preview directory could not be created.")
            }
            val tempFile = File.createTempFile("preview_", ".pdf", previewDirectory)
            try {
                FileOutputStream(tempFile).use { out ->
                    decryptInto(encryptedFile, out, maxBytes)
                }
                item to tempFile
            } catch (error: Exception) {
                tempFile.delete()
                throw error
            }
        }
    }

    fun clearPreviewCache() {
        clearPreviewDirectoryLocked()
    }

    private fun clearPreviewDirectoryLocked() {
        if (!previewDirectory.isDirectory) return
        previewDirectory.listFiles()?.forEach { file ->
            if (file.isFile) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            clearPreviewDirectoryLocked()
            val all = dao.getAll()
            all.forEach { item ->
                val file = resolveVaultFile(item.storedFileName)
                if (file.exists() && !file.delete()) {
                    throw IOException("Could not remove " + item.getDisplayName() + ".")
                }
                // Remove metadata as each file is deleted, so a partial failure stays consistent.
                dao.deleteById(item.id)
            }
            vaultDirectory.listFiles()?.forEach { file ->
                if ((file.name.endsWith(".asv") || file.name.endsWith(".tmp")) &&
                    file.isFile && !file.delete()
                ) {
                    throw IOException("A leftover encrypted vault file could not be removed.")
                }
            }
        }
    }

    private fun resolveVaultFile(storedFileName: String): File {
        require(storedFileName.matches(Regex("[0-9a-fA-F-]{36}\\.asv"))) {
            "Invalid encrypted vault file reference."
        }
        return File(vaultDirectory, storedFileName)
    }

    /** Remove abandoned temporary files and encrypted files without a metadata row. */
    suspend fun removeOrphanedFiles() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            clearPreviewDirectoryLocked()
            if (!vaultDirectory.isDirectory) return@withLock
            val referenced = dao.getAll().map { it.storedFileName }.toSet()
            vaultDirectory.listFiles()?.forEach { candidate ->
                val isTemporary = candidate.name.endsWith(".tmp")
                val isUnreferenced = candidate.name.endsWith(".asv") && candidate.name !in referenced
                if ((isTemporary || isUnreferenced) && candidate.isFile) candidate.delete()
            }
        }
    }

    private suspend fun storeEncrypted(
        input: InputStream,
        displayName: String,
        mimeType: String
    ): VaultItem {
        if (!vaultDirectory.exists() && !vaultDirectory.mkdirs()) {
            throw IOException("The private vault directory could not be created.")
        }

        val id = UUID.randomUUID().toString()
        val finalName = "$id.asv"
        val temporary = File(vaultDirectory, "$id.tmp")
        val destination = File(vaultDirectory, finalName)
        var plainBytes = 0L

        try {
            val cipher = SovereigntyCipher.newVaultFileEncryptCipher()
            FileOutputStream(temporary).use { rawOutput ->
                rawOutput.write(FILE_MAGIC)
                rawOutput.write(cipher.iv)
                CipherOutputStream(rawOutput, cipher).use { encryptedOutput ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        encryptedOutput.write(buffer, 0, count)
                        plainBytes += count
                    }
                }
            }

            // Read the entire ciphertext once before committing metadata. GCM validates its tag at EOF.
            verifyEncryptedFile(temporary)
            if (!temporary.renameTo(destination)) {
                throw IOException("The encrypted file could not be committed.")
            }

            val item = VaultItem(
                id = id,
                encryptedDisplayName = SovereigntyCipher.encrypt(displayName),
                encryptedMimeType = SovereigntyCipher.encrypt(mimeType),
                storedFileName = finalName,
                sizeBytes = plainBytes
            )
            try {
                dao.insert(item)
            } catch (error: Exception) {
                destination.delete()
                throw error
            }
            return item
        } catch (error: Exception) {
            temporary.delete()
            destination.delete()
            throw error
        }
    }

    private fun verifyEncryptedFile(file: File) {
        FileInputStream(file).use { fileInput ->
            val input = DataInputStream(BufferedInputStream(fileInput))
            val magic = ByteArray(FILE_MAGIC.size)
            input.readFully(magic)
            if (!magic.contentEquals(FILE_MAGIC)) throw IOException("Unknown vault file format.")
            val iv = ByteArray(IV_LENGTH_BYTES)
            input.readFully(iv)
            val cipher = SovereigntyCipher.newVaultFileDecryptCipher(iv)
            val buffer = ByteArray(COPY_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                // GCM may emit plaintext here; discard it until doFinal authenticates the tag.
                cipher.update(buffer, 0, count)
            }
            cipher.doFinal() // Throws on a truncated or modified authentication tag.
        }
    }

    /**
     * Exports all vault entries into a single portable archive encrypted with a key derived from [password]
     * via PBKDF2-HMAC-SHA256 + AES-256-GCM. Local .asv tags are verified before writing; [password] is wiped.
     */
    suspend fun exportEncryptedBackup(
        destination: Uri,
        password: CharArray
    ): Int = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            try {
                require(password.size >= MIN_BACKUP_PASSWORD_LEN) {
                    "Backup password must be at least $MIN_BACKUP_PASSWORD_LEN characters."
                }
                val items = dao.getAll()
                if (items.isEmpty()) {
                    throw IllegalStateException("Vault is empty; add at least one item before creating a backup.")
                }

                // Verify integrity of every local vault file before writing anything to the backup destination.
                val resolvedEntries = items.map { item ->
                    val file = resolveVaultFile(item.storedFileName)
                    if (!file.isFile) {
                        throw IOException("Encrypted file missing for ${item.getDisplayName()}.")
                    }
                    verifyEncryptedFile(file)
                    item to file
                }

                val rng = SecureRandom()
                val salt = ByteArray(BACKUP_SALT_BYTES).also { rng.nextBytes(it) }
                val iv = ByteArray(IV_LENGTH_BYTES).also { rng.nextBytes(it) }
                val iterations = BACKUP_PBKDF2_ITERATIONS
                val header = buildBackupHeader(salt, iv, iterations)
                val keySpec = deriveBackupKey(password, salt, iterations)

                val cipher = Cipher.getInstance(BACKUP_TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(BACKUP_TAG_BITS, iv))
                    updateAAD(header)
                }

                val rawOutput = resolver.openOutputStream(destination, "w")
                    ?: throw IOException("Could not open backup destination.")
                rawOutput.use { stream ->
                    val buffered = BufferedOutputStream(stream, COPY_BUFFER_SIZE)
                    buffered.write(header)
                    buffered.flush()
                    DataOutputStream(CipherOutputStream(buffered, cipher)).use { archiveOut ->
                        archiveOut.writeInt(resolvedEntries.size)
                        for ((item, file) in resolvedEntries) {
                            val nameBytes = item.getDisplayName().toByteArray(Charsets.UTF_8)
                            val mimeBytes = item.getMimeType().toByteArray(Charsets.UTF_8)
                            archiveOut.writeInt(nameBytes.size)
                            archiveOut.write(nameBytes)
                            archiveOut.writeInt(mimeBytes.size)
                            archiveOut.write(mimeBytes)
                            archiveOut.writeLong(item.sizeBytes)
                            val written = decryptInto(file, archiveOut)
                            if (written != item.sizeBytes) {
                                throw IOException("Size mismatch while archiving ${item.getDisplayName()}.")
                            }
                        }
                        archiveOut.flush()
                    }
                }
                resolvedEntries.size
            } finally {
                password.fill('\u0000')
            }
        }
    }

    /**
     * Imports a portable `.asvb` vault backup encrypted with [password].
     * Authenticates the entire GCM stream in Pass 1 before any local vault file or Room row is written or replaced.
     */
    suspend fun importEncryptedBackup(
        source: Uri,
        password: CharArray,
        replaceExisting: Boolean
    ): Int = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            try {
                require(password.isNotEmpty()) { "Enter the backup password." }
                clearPreviewDirectoryLocked()

                val headerInfo = readBackupHeader(source)
                val keySpec = deriveBackupKey(password, headerInfo.salt, headerInfo.iterations)

                // Pass 1: Authenticate ciphertext + AAD header before touching disk or Room DB.
                verifyBackupArchive(source, headerInfo, keySpec)

                // Pass 2: Stream authenticated plaintext entries into device-bound encrypted vault storage.
                val previousItems = if (replaceExisting) dao.getAll() else emptyList()
                val addedItems = mutableListOf<VaultItem>()

                try {
                    val rawInput = resolver.openInputStream(source)
                        ?: throw IOException("Could not open the selected backup file.")
                    rawInput.use { stream ->
                        val buffered = BufferedInputStream(stream, COPY_BUFFER_SIZE)
                        skipFully(buffered, BACKUP_HEADER_BYTES.toLong())
                        val cipher = Cipher.getInstance(BACKUP_TRANSFORMATION).apply {
                            init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(BACKUP_TAG_BITS, headerInfo.iv))
                            updateAAD(headerInfo.rawHeader)
                        }
                        val decryptStream = GcmDecryptingInputStream(buffered, cipher, COPY_BUFFER_SIZE)
                        val archiveIn = DataInputStream(decryptStream)
                        val count = archiveIn.readInt()
                        if (count < 0 || count > MAX_BACKUP_ITEM_COUNT) {
                            throw IOException("Backup archive contains an invalid entry count.")
                        }
                        repeat(count) {
                            val nameLen = archiveIn.readInt()
                            if (nameLen <= 0 || nameLen > MAX_METADATA_FIELD_BYTES) {
                                throw IOException("Backup entry name is invalid.")
                            }
                            val nameBytes = ByteArray(nameLen)
                            archiveIn.readFully(nameBytes)
                            val displayName = String(nameBytes, Charsets.UTF_8)
                                .takeIf { it.isNotBlank() }?.take(240)
                                ?: "restored-item"

                            val mimeLen = archiveIn.readInt()
                            if (mimeLen <= 0 || mimeLen > MAX_METADATA_FIELD_BYTES) {
                                throw IOException("Backup entry MIME type is invalid.")
                            }
                            val mimeBytes = ByteArray(mimeLen)
                            archiveIn.readFully(mimeBytes)
                            val mimeType = String(mimeBytes, Charsets.UTF_8)
                                .ifBlank { "application/octet-stream" }

                            val sizeBytes = archiveIn.readLong()
                            if (sizeBytes < 0L || sizeBytes > MAX_RESTORE_ITEM_BYTES) {
                                throw IOException("Backup entry exceeds supported size.")
                            }

                            val boundedInput = LimitedInputStream(archiveIn, sizeBytes)
                            val restored = storeEncrypted(boundedInput, displayName, mimeType)
                            addedItems += restored
                            if (boundedInput.remainingBytes() != 0L) {
                                throw EOFException("Backup entry $displayName was truncated.")
                            }
                        }
                        // Drain EOF to trigger final GCM tag verification on the decrypt stream.
                        val trailing = decryptStream.read()
                        if (trailing >= 0) {
                            throw IOException("Backup archive contains unexpected trailing data.")
                        }
                    }
                } catch (error: Exception) {
                    // Roll back partially restored entries if Pass 2 aborted mid-stream.
                    addedItems.forEach { partial ->
                        runCatching { resolveVaultFile(partial.storedFileName).delete() }
                        runCatching { dao.deleteById(partial.id) }
                    }
                    throw error
                }

                if (replaceExisting) {
                    previousItems.forEach { oldItem ->
                        runCatching { resolveVaultFile(oldItem.storedFileName).delete() }
                        dao.deleteById(oldItem.id)
                    }
                }

                addedItems.size
            } finally {
                password.fill('\u0000')
            }
        }
    }

    private fun buildBackupHeader(salt: ByteArray, iv: ByteArray, iterations: Int): ByteArray {
        val buf = ByteBuffer.allocate(BACKUP_HEADER_BYTES)
        buf.put(BACKUP_MAGIC)
        buf.put(BACKUP_FORMAT_VERSION)
        buf.put(salt)
        buf.put(iv)
        buf.putInt(iterations)
        return buf.array()
    }

    private fun readBackupHeader(source: Uri): BackupHeader {
        val raw = ByteArray(BACKUP_HEADER_BYTES)
        val input = resolver.openInputStream(source)
            ?: throw IOException("Could not open the selected backup file.")
        input.use { stream ->
            DataInputStream(BufferedInputStream(stream)).readFully(raw)
        }
        val buf = ByteBuffer.wrap(raw)
        val magic = ByteArray(BACKUP_MAGIC.size).also { buf.get(it) }
        if (!magic.contentEquals(BACKUP_MAGIC)) {
            throw IOException("Unrecognized vault backup file format.")
        }
        val version = buf.get()
        if (version != BACKUP_FORMAT_VERSION) {
            throw IOException("Unsupported backup version ($version).")
        }
        val salt = ByteArray(BACKUP_SALT_BYTES).also { buf.get(it) }
        val iv = ByteArray(IV_LENGTH_BYTES).also { buf.get(it) }
        val iterations = buf.getInt()
        if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
            throw IOException("Backup key-derivation parameters are invalid.")
        }
        return BackupHeader(raw, salt, iv, iterations)
    }

    private fun deriveBackupKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, BACKUP_KEY_BITS)
        var encoded: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance(BACKUP_KDF_ALGORITHM)
            encoded = factory.generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
            if (encoded != null) Arrays.fill(encoded, 0.toByte())
        }
    }

    private fun verifyBackupArchive(source: Uri, header: BackupHeader, keySpec: SecretKeySpec) {
        val input = resolver.openInputStream(source)
            ?: throw IOException("Could not open the selected backup file.")
        try {
            input.use { stream ->
                val buffered = BufferedInputStream(stream, COPY_BUFFER_SIZE)
                skipFully(buffered, BACKUP_HEADER_BYTES.toLong())
                val cipher = Cipher.getInstance(BACKUP_TRANSFORMATION).apply {
                    init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(BACKUP_TAG_BITS, header.iv))
                    updateAAD(header.rawHeader)
                }
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                while (true) {
                    val count = buffered.read(buffer)
                    if (count < 0) break
                    if (count > 0) cipher.update(buffer, 0, count)
                }
                cipher.doFinal()
            }
        } catch (badTag: AEADBadTagException) {
            throw IOException("Incorrect backup password or corrupted backup file.", badTag)
        }
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val sink = ByteArray(64)
        while (remaining > 0) {
            val read = stream.read(sink, 0, minOf(remaining, sink.size.toLong()).toInt())
            if (read < 0) throw EOFException("Unexpected end of backup file.")
            remaining -= read
        }
    }

    private fun decryptInto(file: File, destination: OutputStream, maxBytes: Long = Long.MAX_VALUE): Long {
        FileInputStream(file).use { fileInput ->
            val input = DataInputStream(BufferedInputStream(fileInput))
            val magic = ByteArray(FILE_MAGIC.size)
            input.readFully(magic)
            if (!magic.contentEquals(FILE_MAGIC)) throw IOException("Unknown vault file format.")
            val iv = ByteArray(IV_LENGTH_BYTES)
            input.readFully(iv)
            val cipher = SovereigntyCipher.newVaultFileDecryptCipher(iv)
            val buffer = ByteArray(COPY_BUFFER_SIZE)
            var totalWritten = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                cipher.update(buffer, 0, count)?.let { chunk ->
                    totalWritten += chunk.size
                    if (totalWritten > maxBytes) {
                        throw IOException("Decrypted content exceeds preview size limit.")
                    }
                    destination.write(chunk)
                }
            }
            val finalChunk = cipher.doFinal()
            totalWritten += finalChunk.size
            if (totalWritten > maxBytes) {
                throw IOException("Decrypted content exceeds preview size limit.")
            }
            destination.write(finalChunk)
            return totalWritten
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() }?.take(240)
            ?: "vault-item-" + System.currentTimeMillis()
    }

    private class BackupHeader(
        val rawHeader: ByteArray,
        val salt: ByteArray,
        val iv: ByteArray,
        val iterations: Int
    )

    private class GcmDecryptingInputStream(
        private val upstream: InputStream,
        private val cipher: Cipher,
        bufferSize: Int
    ) : InputStream() {
        private val encryptedBuffer = ByteArray(bufferSize)
        private var plainBuffer: ByteArray = ByteArray(0)
        private var plainPos: Int = 0
        private var eof: Boolean = false
        private val singleByte = ByteArray(1)

        override fun read(): Int {
            val n = read(singleByte, 0, 1)
            return if (n < 0) -1 else (singleByte[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (plainPos >= plainBuffer.size) {
                if (eof) return -1
                val readCount = upstream.read(encryptedBuffer)
                if (readCount < 0) {
                    eof = true
                    plainBuffer = cipher.doFinal() ?: ByteArray(0)
                    plainPos = 0
                    if (plainBuffer.isEmpty()) return -1
                } else if (readCount > 0) {
                    val chunk = cipher.update(encryptedBuffer, 0, readCount)
                    if (chunk != null && chunk.isNotEmpty()) {
                        plainBuffer = chunk
                        plainPos = 0
                    }
                }
            }
            val toCopy = minOf(len, plainBuffer.size - plainPos)
            System.arraycopy(plainBuffer, plainPos, b, off, toCopy)
            plainPos += toCopy
            return toCopy
        }
    }

    private class LimitedInputStream(
        private val upstream: InputStream,
        private var remaining: Long
    ) : InputStream() {
        fun remainingBytes(): Long = remaining

        override fun read(): Int {
            if (remaining <= 0L) return -1
            val value = upstream.read()
            if (value >= 0) remaining -= 1L
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val maxRead = minOf(len.toLong(), remaining).toInt()
            val count = upstream.read(b, off, maxRead)
            if (count > 0) remaining -= count.toLong()
            return count
        }

        override fun close() {
            // Do not close the outer DataInputStream archive stream between entries.
        }
    }

    private companion object {
        const val COPY_BUFFER_SIZE = 64 * 1024
        const val IV_LENGTH_BYTES = 12
        const val MAX_PREVIEW_BYTES = 20L * 1024 * 1024
        const val MAX_PDF_PREVIEW_BYTES = 40L * 1024 * 1024
        val FILE_MAGIC = byteArrayOf(0x41, 0x53, 0x56, 0x31) // ASV1

        val BACKUP_MAGIC = byteArrayOf(0x41, 0x53, 0x56, 0x42) // ASVB
        const val BACKUP_FORMAT_VERSION: Byte = 1
        const val BACKUP_SALT_BYTES = 16
        const val BACKUP_HEADER_BYTES = 4 + 1 + BACKUP_SALT_BYTES + IV_LENGTH_BYTES + 4
        const val BACKUP_KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val BACKUP_TRANSFORMATION = "AES/GCM/NoPadding"
        const val BACKUP_KEY_BITS = 256
        const val BACKUP_TAG_BITS = 128
        const val BACKUP_PBKDF2_ITERATIONS = 120_000
        const val MIN_PBKDF2_ITERATIONS = 50_000
        const val MAX_PBKDF2_ITERATIONS = 1_000_000
        const val MIN_BACKUP_PASSWORD_LEN = 6
        const val MAX_BACKUP_ITEM_COUNT = 10_000
        const val MAX_METADATA_FIELD_BYTES = 4096
        const val MAX_RESTORE_ITEM_BYTES = 100L * 1024 * 1024
    }
}
