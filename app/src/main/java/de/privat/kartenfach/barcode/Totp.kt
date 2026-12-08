package de.privat.kartenfach.barcode

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Zeitbasierte Einmalcodes (TOTP, RFC 6238) – wie bei Zwei-Faktor-Apps.
 *
 * Nur für den legitimen Fall gedacht, dass der Startwert (Seed) DIR gehört, z. B. weil
 * ein Programm dir selbst einen „Authenticator einrichten“-QR gibt. BonusBuddy rechnet
 * den Code dann live aus, sodass er an der Kasse immer aktuell ist.
 *
 * BonusBuddy liest kein Geheimnis aus fremden Apps aus und baut keinen Händler-Algorithmus nach.
 */
object Totp {

    /** otpauth://totp/Label?secret=XXXX&digits=6&period=30&algorithm=SHA1 */
    data class Config(
        val secret: ByteArray,
        val digits: Int = 6,
        val periodSeconds: Int = 30,
        val algorithm: String = "SHA1",
        val label: String = "",
    )

    /** Liest eine otpauth-URL (wie sie in Einrichtungs-QR-Codes steht). Gibt null zurück, wenn es keine ist. */
    fun parse(uri: String): Config? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith("otpauth://totp/", ignoreCase = true)) {
            // Auch ein nackter Base32-Seed ist erlaubt
            val secret = decodeBase32(trimmed) ?: return null
            return Config(secret)
        }
        return try {
            val afterScheme = trimmed.substringAfter("otpauth://totp/")
            val label = afterScheme.substringBefore('?', "").substringBefore('#')
            val query = afterScheme.substringAfter('?', "")
            val params = query.split('&').mapNotNull {
                val eq = it.indexOf('='); if (eq <= 0) null else it.substring(0, eq).lowercase() to it.substring(eq + 1)
            }.toMap()
            val secret = decodeBase32(params["secret"] ?: return null) ?: return null
            Config(
                secret = secret,
                digits = params["digits"]?.toIntOrNull()?.coerceIn(4, 10) ?: 6,
                periodSeconds = params["period"]?.toIntOrNull()?.coerceIn(5, 120) ?: 30,
                algorithm = (params["algorithm"] ?: "SHA1").uppercase(),
                label = java.net.URLDecoder.decode(label, "UTF-8"),
            )
        } catch (e: Exception) {
            null
        }
    }

    fun isTotp(uri: String): Boolean = parse(uri) != null

    /** Der aktuelle Code als Ziffernfolge. */
    fun code(config: Config, timeMillis: Long = System.currentTimeMillis()): String {
        val counter = timeMillis / 1000 / config.periodSeconds
        val mac = Mac.getInstance("Hmac${config.algorithm}")
        mac.init(SecretKeySpec(config.secret, "Hmac${config.algorithm}"))
        val hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val offset = (hash[hash.size - 1].toInt() and 0x0f)
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        val otp = binary % Math.pow(10.0, config.digits.toDouble()).toInt()
        return otp.toString().padStart(config.digits, '0')
    }

    /** Sekunden bis zum nächsten Codewechsel. */
    fun secondsRemaining(config: Config, timeMillis: Long = System.currentTimeMillis()): Int {
        val inPeriod = (timeMillis / 1000) % config.periodSeconds
        return (config.periodSeconds - inPeriod).toInt()
    }

    /** Base32 nach RFC 4648 (ohne Padding, Groß-/Kleinschreibung egal, Leerzeichen erlaubt). */
    private fun decodeBase32(input: String): ByteArray? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = input.trim().replace(" ", "").replace("-", "").trimEnd('=').uppercase()
        if (clean.isEmpty() || clean.any { it !in alphabet }) return null
        var buffer = 0
        var bitsLeft = 0
        val out = ArrayList<Byte>(clean.length * 5 / 8)
        for (c in clean) {
            buffer = (buffer shl 5) or alphabet.indexOf(c)
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer shr bitsLeft) and 0xff).toByte())
            }
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }
}
