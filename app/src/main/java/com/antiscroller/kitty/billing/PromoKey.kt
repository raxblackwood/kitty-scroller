package com.antiscroller.kitty.billing

import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.security.MessageDigest

/**
 * Offline, device-locked promo keys: an Ed25519 signature of "CLAW:<deviceId>" in base32.
 * Only the public key ships, so keys can't be forged from a decompiled APK.
 * Keys are minted by tools/promo_keygen.py. Pure logic, no Android state, so it is unit-tested.
 */
object PromoKey {
    const val PREFIX = "CLAW"
    // Crockford base32 (no I, L, O, U), must match tools/promo_keygen.py
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val PUBLIC_KEY: ByteArray =
        java.util.Base64.getDecoder().decode("PWkiO4o9ElCsjTnO30gHrO34TKmeozwXoI6oJatOn7U=")

    /** Short, stable 8-character ID derived from the app-scoped ANDROID_ID. */
    fun deviceIdFrom(androidId: String): String =
        encode(MessageDigest.getInstance("SHA-256").digest(androidId.toByteArray()).copyOf(5))

    fun isValid(key: String, deviceId: String): Boolean {
        // Users paste keys, so ignore case, spaces, dashes and the easily confused letters
        val clean = key.uppercase().filter { it.isLetterOrDigit() }
        if (!clean.startsWith(PREFIX)) return false
        val body = clean.removePrefix(PREFIX).replace('O', '0').replace('I', '1').replace('L', '1')
        val sig = decode(body) ?: return false
        if (sig.size != Ed25519.SIGNATURE_SIZE) return false
        val msg = "$PREFIX:$deviceId".toByteArray()
        return try {
            Ed25519.verify(sig, 0, PUBLIC_KEY, 0, msg, 0, msg.size)
        } catch (e: Exception) {
            false
        }
    }

    private fun encode(data: ByteArray): String {
        val n = (data.size * 8 + 4) / 5
        var bits = java.math.BigInteger(1, data).shiftLeft(n * 5 - data.size * 8)
        val out = CharArray(n)
        for (i in n - 1 downTo 0) {
            out[i] = ALPHABET[bits.toInt() and 31]
            bits = bits.shiftRight(5)
        }
        return String(out)
    }

    private fun decode(text: String): ByteArray? {
        var bits = java.math.BigInteger.ZERO
        for (c in text) {
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            bits = bits.shiftLeft(5).or(java.math.BigInteger.valueOf(v.toLong()))
        }
        val pad = text.length * 5 % 8
        val bytes = bits.shiftRight(pad).toByteArray()
        val size = text.length * 5 / 8
        // BigInteger drops leading zero bytes and may add a sign byte, so right-align into a fixed buffer
        return ByteArray(size).also { out ->
            val src = bytes.takeLast(size)
            src.toByteArray().copyInto(out, size - src.size)
        }
    }
}
