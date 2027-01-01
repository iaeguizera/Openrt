package app.openrt.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Gerenciador de backup versionado do Prismind (compatível com formato v1 e v2).
 * Inclui verificação de integridade SHA-256 em tempo constante e criptografia opcional por senha (PBKDF2 + AES-GCM).
 * Chaves de API nunca são incluídas.
 */
internal const val MAX_BACKUP_FILE_BYTES = 32L * 1024L * 1024L

/** Reads a backup stream with a hard byte ceiling to avoid unbounded memory use on restore. */
internal fun readBackupBytes(input: InputStream, maxBytes: Long = MAX_BACKUP_FILE_BYTES): ByteArray {
    require(maxBytes > 0L) { "Limite de leitura inválido." }
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) {
            // Some custom InputStreams may temporarily return zero for a non-empty buffer.
            // Fall back to a single-byte read so restore cannot spin forever.
            val singleByte = input.read()
            if (singleByte < 0) break
            total += 1L
            require(total <= maxBytes) {
                "Backup maior que o limite permitido (${maxBytes / (1024L * 1024L)} MB)."
            }
            output.write(singleByte)
            continue
        }
        total += count.toLong()
        require(total <= maxBytes) {
            "Backup maior que o limite permitido (${maxBytes / (1024L * 1024L)} MB)."
        }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

internal object BackupManager {
    const val FORMAT_PLAIN = "openrt-backup"
    const val FORMAT_ENCRYPTED = "openrt-backup-encrypted"
    const val CURRENT_VERSION = 2
    const val SCHEMA_VERSION = 4

    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun buildEnvelope(
        conversations: JSONArray,
        memories: JSONArray,
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val payload = JSONObject()
            .put("conversations", conversations)
            .put("memories", memories)
        val payloadString = payload.toString()
        val envelope = JSONObject()
            .put("format", FORMAT_PLAIN)
            .put("version", CURRENT_VERSION)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("exportedAt", exportedAt)
            .put("conversationCount", conversations.length())
            .put("memoryCount", memories.length())
            .put("sha256", sha256Hex(payloadString))
            .put("payload", payloadString)
        return envelope.toString()
    }

    /**
     * Valida um JSON de backup (v1 ou v2, plano ou criptografado) e retorna o objeto verificado
     * contendo `conversations` e `memories`.
     */
    fun parseAndVerify(json: String, passphrase: String? = null): JSONObject {
        val root = JSONObject(json)
        val format = root.optString("format")
        val plainJson = when (format) {
            FORMAT_ENCRYPTED -> {
                require(!passphrase.isNullOrBlank()) { "Backup criptografado: informe a senha." }
                decrypt(json, passphrase)
            }
            FORMAT_PLAIN -> json
            else -> error("Formato de backup desconhecido.")
        }

        val doc = JSONObject(plainJson)
        require(doc.optString("format") == FORMAT_PLAIN) { "Formato de backup inválido." }
        val version = doc.optInt("version", 0)
        require(version == 1 || version == 2) { "Versão de backup não suportada: $version" }

        val dataSource: JSONObject = if (version >= 2) {
            val expectedHash = doc.optString("sha256", "")
            val payloadStr = doc.optString("payload", "")
            require(expectedHash.isNotBlank() && payloadStr.isNotBlank()) {
                "Backup v2 inválido: checksum SHA-256 ou payload ausente."
            }
            val actualHash = sha256Hex(payloadStr)
            require(
                MessageDigest.isEqual(
                    actualHash.toByteArray(Charsets.UTF_8),
                    expectedHash.lowercase().toByteArray(Charsets.UTF_8)
                )
            ) {
                "Integridade do backup comprometida (checksum SHA-256 inválido)."
            }
            JSONObject(payloadStr)
        } else {
            doc
        }

        val conversations = dataSource.optJSONArray("conversations")
            ?: error("Lista de conversas ausente no backup.")
        val memories = dataSource.optJSONArray("memories") ?: JSONArray()

        if (version >= 2) {
            if (doc.has("conversationCount")) {
                require(conversations.length() == doc.getInt("conversationCount")) {
                    "Contagem de conversas divergente no backup."
                }
            }
            if (doc.has("memoryCount")) {
                require(memories.length() == doc.getInt("memoryCount")) {
                    "Contagem de memórias divergente no backup."
                }
            }
        }

        return JSONObject()
            .put("conversations", conversations)
            .put("memories", memories)
    }

    fun encrypt(plainJson: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "A senha de criptografia não pode ser vazia." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return JSONObject()
            .put("format", FORMAT_ENCRYPTED)
            .put("version", 1)
            .put("iterations", PBKDF2_ITERATIONS)
            .put("salt", enc.encodeToString(salt))
            .put("iv", enc.encodeToString(iv))
            .put("data", enc.encodeToString(ciphertext))
            .toString()
    }

    fun decrypt(encryptedJson: String, passphrase: String): String {
        val root = JSONObject(encryptedJson)
        require(root.optString("format") == FORMAT_ENCRYPTED) { "Backup não está criptografado." }
        val iterations = root.optInt("iterations", PBKDF2_ITERATIONS)
        require(iterations in 10_000..1_000_000) { "Parâmetro de iterações PBKDF2 inválido." }
        val dec = Base64.getDecoder()
        val salt = dec.decode(root.getString("salt"))
        val iv = dec.decode(root.getString("iv"))
        val ciphertext = dec.decode(root.getString("data"))
        require(salt.size == SALT_BYTES) { "Salt de backup inválido." }
        require(iv.size == IV_BYTES) { "IV de backup inválido." }
        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            SecretKeySpec(secret, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
