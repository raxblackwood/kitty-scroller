package com.antiscroller.kitty

import com.antiscroller.kitty.billing.PromoKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromoKeyTest {

    // Minted by: python tools/promo_keygen.py 7K3M9QXR (cross-checks the Python and Kotlin encodings)
    private val key = "CLAW-R18A-ZFFH-FZA2-X7QK-0YC3-FDJD-Q7SC-1G2D-HEDK-RFKY-03JC-EQ4G-7QRY-JTJ0-3TDJ-PBRZ-NWKK-CSVT-R1S6-F4AN-ZHGB-K5DQ-BNEX-QHZF-W1GR-62G"

    @Test
    fun acceptsKeyForItsDevice() {
        assertTrue(PromoKey.isValid(key, "7K3M9QXR"))
    }

    @Test
    fun acceptsPastedVariants() {
        assertTrue(PromoKey.isValid("  " + key.lowercase().replace("-", " ") + "\n", "7K3M9QXR"))
    }

    @Test
    fun rejectsOtherDeviceAndTampering() {
        assertFalse(PromoKey.isValid(key, "7K3M9QXS"))
        assertFalse(PromoKey.isValid(key.replaceFirst("R18A", "R18B"), "7K3M9QXR"))
        assertFalse(PromoKey.isValid(key.dropLast(1), "7K3M9QXR"))
        assertFalse(PromoKey.isValid("", "7K3M9QXR"))
        assertFalse(PromoKey.isValid("CLAW-1234-5678-9ABC", "7K3M9QXR"))
    }

    @Test
    fun deviceIdIsStableEightCharsOfTheKeyAlphabet() {
        val id = PromoKey.deviceIdFrom("9774d56d682e549c")
        assertEquals(8, id.length)
        assertEquals(id, PromoKey.deviceIdFrom("9774d56d682e549c"))
        assertTrue(id.all { it in "0123456789ABCDEFGHJKMNPQRSTVWXYZ" })
    }
}
