package de.privat.kartenfach.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import de.privat.kartenfach.data.AppDatabase
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM, Schlüssel per PBKDF2 aus dem Passwort. */
object Vault {
    private val MAGIC = "BBUDDY1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 120_000

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val encrypted = cipher.doFinal(plain)
        return MAGIC + salt + iv + encrypted
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size > MAGIC.size + 28 && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            "Keine BonusBuddy-Sicherung"
        }
        var offset = MAGIC.size
        val salt = data.copyOfRange(offset, offset + 16); offset += 16
        val iv = data.copyOfRange(offset, offset + 12); offset += 12
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return cipher.doFinal(data, offset, data.size - offset)
    }
}

/** Verschlüsselte Sicherung aller Karten, Filialen und eigenen Bilder. */
object Backup {

    private const val MAX_SIZE = 30 * 1024 * 1024

    sealed class Result {
        data class Ok(val added: Int) : Result()
        data class Error(val message: String) : Result()
    }

    suspend fun export(context: Context, target: Uri, password: CharArray): Result = withContext(Dispatchers.IO) {
        try {
            val dao = AppDatabase.get(context).cardDao()
            val cards = dao.getAll()
            val places = dao.getAllPlaces()
            val root = JSONObject()
                .put("schema", 1)
                .put("app", "BonusBuddy")
                .put("cards", JSONArray(cards.map { cardToJson(it, places.filter { p -> p.cardId == it.id && !p.automatic }) }))
            val encrypted = Vault.encrypt(root.toString().toByteArray(Charsets.UTF_8), password)
            context.contentResolver.openOutputStream(target, "w")?.use { it.write(encrypted) }
                ?: return@withContext Result.Error("Die Sicherung konnte nicht geschrieben werden.")
            Result.Ok(cards.size)
        } catch (e: Exception) {
            Result.Error("Die Sicherung konnte nicht geschrieben werden.")
        }
    }

    /** Ergänzt fehlende Karten – vorhandene bleiben unverändert. */
    suspend fun import(context: Context, source: Uri, password: CharArray): Result = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(source)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_SIZE) return@withContext Result.Error("Sicherung zu groß.")
                }
                out.toByteArray()
            } ?: return@withContext Result.Error("Datei fehlt.")
        } catch (e: Exception) {
            return@withContext Result.Error("Die Datei konnte nicht gelesen werden.")
        }

        val json = try {
            JSONObject(String(Vault.decrypt(bytes, password), Charsets.UTF_8))
        } catch (e: Exception) {
            return@withContext Result.Error("Das Passwort ist falsch oder die Sicherung ist beschädigt.")
        }

        try {
            val dao = AppDatabase.get(context).cardDao()
            val existing = dao.getAll()
            var added = 0
            val arr = json.getJSONArray("cards")
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val card = cardFromJson(context, obj)
                val duplicate = existing.any {
                    it.storeName.equals(card.storeName, true) && it.number == card.number &&
                        it.label == card.label && it.packageName == card.packageName
                }
                if (duplicate) continue
                val newId = dao.insert(card.copy(id = 0))
                val places = obj.optJSONArray("places")
                if (places != null) {
                    dao.insertPlaces((0 until places.length()).map { j ->
                        val p = places.getJSONObject(j)
                        Place(cardId = newId, label = p.getString("label"), lat = p.getDouble("lat"), lon = p.getDouble("lon"))
                    })
                }
                added++
            }
            Result.Ok(added)
        } catch (e: Exception) {
            Result.Error("Die Sicherungsdatei ist ungültig oder beschädigt.")
        }
    }

    private fun fileToBase64(path: String?): String? =
        path?.let { File(it) }?.takeIf { it.exists() }?.let { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }

    private fun base64ToFile(context: Context, data: String?, folder: String): String? {
        if (data.isNullOrEmpty()) return null
        val dir = File(context.filesDir, folder).apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.png")
        file.writeBytes(Base64.decode(data, Base64.NO_WRAP))
        return file.absolutePath
    }

    private fun cardToJson(c: Card, places: List<Place>) = JSONObject()
        .put("storeName", c.storeName)
        .put("label", c.label)
        .put("number", c.number)
        .put("format", c.format)
        .put("color", c.color)
        .put("packageName", c.packageName ?: JSONObject.NULL)
        .put("favorite", c.favorite)
        .put("useCount", c.useCount)
        .put("lastUsed", c.lastUsed)
        .put("createdAt", c.createdAt)
        .put("type", c.type ?: JSONObject.NULL)
        .put("kind", c.kind ?: JSONObject.NULL)
        .put("expiresAt", c.expiresAt ?: JSONObject.NULL)
        .put("archived", c.archived == true)
        .put("position", c.position ?: JSONObject.NULL)
        .put("logo", fileToBase64(c.logoPath) ?: JSONObject.NULL)
        .put("image", fileToBase64(c.imagePath) ?: JSONObject.NULL)
        .put("totpSecret", c.totpSecret ?: JSONObject.NULL)
        .put("poiType", c.poiType ?: JSONObject.NULL)
        .put("storeQuery", c.storeQuery ?: JSONObject.NULL)
        .put("places", JSONArray(places.map { JSONObject().put("label", it.label).put("lat", it.lat).put("lon", it.lon) }))

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key) || !has(key)) null else optString(key)

    private fun cardFromJson(context: Context, o: JSONObject) = Card(
        storeName = o.getString("storeName"),
        label = o.optString("label"),
        number = o.optString("number"),
        format = o.optString("format", "CODE_128"),
        color = o.getInt("color"),
        packageName = o.optStringOrNull("packageName"),
        favorite = o.optBoolean("favorite"),
        useCount = o.optInt("useCount"),
        lastUsed = o.optLong("lastUsed"),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        type = o.optStringOrNull("type"),
        kind = o.optStringOrNull("kind"),
        expiresAt = if (o.isNull("expiresAt") || !o.has("expiresAt")) null else o.getLong("expiresAt"),
        archived = o.optBoolean("archived"),
        position = if (o.isNull("position") || !o.has("position")) null else o.getInt("position"),
        logoPath = base64ToFile(context, o.optStringOrNull("logo"), "logos"),
        imagePath = base64ToFile(context, o.optStringOrNull("image"), "codes"),
        totpSecret = o.optStringOrNull("totpSecret"),
        poiType = o.optStringOrNull("poiType"),
        storeQuery = o.optStringOrNull("storeQuery"),
    )
}
