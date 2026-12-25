package com.example.mediscanai.data.backup

import com.example.mediscanai.core.AppError
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-encrypted container.
 *
 * Header: magic, format version, PBKDF2 iterations, salt, nonce prefix. Then AES-256-GCM chunks, so that a large
 * backup never has to fit in memory. Each nonce holds the chunk number and whether it is the last chunk, and every
 * chunk authenticates the header: changing, reordering or cutting off the file makes decryption fail.
 */
internal class BackupHeader(val iterations: Int, val salt: ByteArray, val noncePrefix: ByteArray) {

    val bytes: ByteArray = ByteBuffer.allocate(SIZE)
        .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(noncePrefix).array()

    fun cipher(password: String): ChunkCipher {
        // The same password can be typed as different characters on different keyboards.
        val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return ChunkCipher(SecretKeySpec(key, "AES"), this)
    }

    companion object {
        private val MAGIC = "MEDISCAN".toByteArray(Charsets.US_ASCII)
        private const val VERSION: Byte = 1
        private const val SALT_BYTES = 16
        private const val PREFIX_BYTES = 7
        private val SIZE = MAGIC.size + 1 + Int.SIZE_BYTES + SALT_BYTES + PREFIX_BYTES
        const val DEFAULT_ITERATIONS = 600_000
        /** The header is read before it can be authenticated, so a bad file must not be able to ask for hours of work. */
        private val ALLOWED_ITERATIONS = 100_000..5_000_000

        fun create(iterations: Int = DEFAULT_ITERATIONS): BackupHeader {
            val random = SecureRandom()
            return BackupHeader(
                iterations, ByteArray(SALT_BYTES).also(random::nextBytes), ByteArray(PREFIX_BYTES).also(random::nextBytes),
            )
        }

        fun read(input: InputStream): BackupHeader {
            val bytes = ByteArray(SIZE)
            if (input.readUpTo(bytes) < SIZE) throw AppError.NotABackup()
            val buffer = ByteBuffer.wrap(bytes)
            if (!ByteArray(MAGIC.size).also(buffer::get).contentEquals(MAGIC)) throw AppError.NotABackup()
            if (buffer.get() != VERSION) throw AppError.BackupTooNew()
            val iterations = buffer.getInt()
            if (iterations !in ALLOWED_ITERATIONS) throw AppError.BackupDamaged()
            return BackupHeader(
                iterations, ByteArray(SALT_BYTES).also(buffer::get), ByteArray(PREFIX_BYTES).also(buffer::get),
            )
        }
    }
}

internal class ChunkCipher(private val key: SecretKeySpec, private val header: BackupHeader) {
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private var chunk = 0

    /** Chunks must be passed in order. */
    fun next(mode: Int, data: ByteArray, size: Int, last: Boolean): ByteArray {
        val nonce = ByteBuffer.allocate(12).put(header.noncePrefix).putInt(chunk).put(if (last) 1 else 0).array()
        cipher.init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(header.bytes)
        chunk = Math.incrementExact(chunk) // A nonce must never repeat.
        return cipher.doFinal(data, 0, size)
    }

    companion object {
        const val CHUNK_BYTES = 64 * 1024
        const val TAG_BYTES = 16
    }
}

/** Call [finish] at the end. Without it the file is incomplete and can't be read, which is what a failed backup should be. */
internal class EncryptingStream(private val out: OutputStream, password: String, header: BackupHeader = BackupHeader.create()) : OutputStream() {
    private val cipher = header.cipher(password)
    private val buffer = ByteArray(ChunkCipher.CHUNK_BYTES)
    private var size = 0

    init { out.write(header.bytes) }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var from = off
        while (from < off + len) {
            if (size == buffer.size) flushChunk(last = false)
            val n = minOf(buffer.size - size, off + len - from)
            b.copyInto(buffer, size, from, from + n)
            size += n
            from += n
        }
    }

    fun finish() {
        flushChunk(last = true)
        out.flush()
    }

    private fun flushChunk(last: Boolean) {
        out.write(cipher.next(Cipher.ENCRYPT_MODE, buffer, size, last))
        size = 0
    }
}

/** Only ever returns authenticated data. */
internal class DecryptingStream(private val input: InputStream, password: String) : InputStream() {
    private val cipher = BackupHeader.read(input).cipher(password)
    // One byte more than a chunk, to see whether another chunk follows.
    private val buffer = ByteArray(ChunkCipher.CHUNK_BYTES + ChunkCipher.TAG_BYTES + 1)
    private var buffered = 0
    private var plain = ByteArray(0)
    private var position = 0
    private var first = true
    private var finished = false

    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (position == plain.size) {
            if (finished) return -1
            nextChunk()
        }
        val n = minOf(len, plain.size - position)
        plain.copyInto(b, off, position, position + n)
        position += n
        return n
    }

    private fun nextChunk() {
        buffered += input.readUpTo(buffer, buffered)
        val last = buffered < buffer.size
        val size = if (last) buffered else buffer.size - 1
        plain = try {
            cipher.next(Cipher.DECRYPT_MODE, buffer, size, last)
        } catch (_: GeneralSecurityException) {
            throw if (first) AppError.BackupLocked() else AppError.BackupDamaged()
        }
        position = 0
        first = false
        finished = last
        if (!last) buffer[0] = buffer[buffer.size - 1]
        buffered = if (last) 0 else 1
    }
}

/** Reads until the array is full or the input ends. @return number of bytes read */
private fun InputStream.readUpTo(target: ByteArray, offset: Int = 0): Int {
    var total = 0
    while (offset + total < target.size) {
        val n = read(target, offset + total, target.size - offset - total)
        if (n < 0) break
        total += n
    }
    return total
}

internal fun DataOutputStream.writeBlock(bytes: ByteArray) {
    writeInt(bytes.size)
    write(bytes)
}

internal fun DataInputStream.readBlock(): ByteArray {
    val size = readInt()
    if (size !in 0..MAX_BLOCK_BYTES) throw EOFException()
    return ByteArray(size).also(::readFully)
}

private const val MAX_BLOCK_BYTES = 128 * 1024 * 1024
