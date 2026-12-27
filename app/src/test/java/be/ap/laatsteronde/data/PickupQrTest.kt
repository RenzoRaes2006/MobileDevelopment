package be.ap.laatsteronde.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupQrTest {

    @Test
    fun normalize_makesCapitals_andDropsWhatIsNeverInACode() {
        assertEquals("K7M3QX", normalizePickupCode("k7m3qx"))
        assertEquals("K7M3QX", normalizePickupCode(" k7-m3 qx "))
        // 0, O, 1 and I are not in the alphabet: dropped.
        assertEquals("K7M3Q", normalizePickupCode("K7M3Q0"))
        assertEquals("", normalizePickupCode("0O1I"))
    }

    @Test
    fun normalize_neverGivesMoreThanSixCharacters() {
        assertEquals("K7M3QX", normalizePickupCode("K7M3QXYZ23"))
    }

    @Test
    fun complete_needsSixCharactersOfTheAlphabet() {
        assertTrue(isCompletePickupCode("K7M3QX"))
        assertFalse(isCompletePickupCode("K7M3Q"))
        assertFalse(isCompletePickupCode("K7M3QXA"))
        assertFalse(isCompletePickupCode("K7M3Q0"))
        assertFalse(isCompletePickupCode("k7m3qx"))
        assertFalse(isCompletePickupCode(""))
    }

    @Test
    fun everyGeneratedCode_isComplete_andSurvivesTheQrRoundTrip() {
        repeat(200) {
            val code = newPickupCode()
            assertTrue(isCompletePickupCode(code))
            assertEquals(code, pickupCodeFromQr(pickupQrText(code)))
            assertEquals(code, normalizePickupCode(code))
        }
    }

    @Test
    fun qrText_hasThePrefix() {
        assertEquals("LR:K7M3QX", pickupQrText("K7M3QX"))
    }

    @Test
    fun scanned_acceptsOurQr_withOrWithoutPrefix_andSpacesAroundIt() {
        assertEquals("K7M3QX", pickupCodeFromQr("LR:K7M3QX"))
        assertEquals("K7M3QX", pickupCodeFromQr("lr:k7m3qx"))
        assertEquals("K7M3QX", pickupCodeFromQr("  LR:K7M3QX\n"))
        assertEquals("K7M3QX", pickupCodeFromQr("K7M3QX"))
    }

    @Test
    fun scanned_refusesEverythingElse() {
        assertNull(pickupCodeFromQr(null))
        assertNull(pickupCodeFromQr(""))
        assertNull(pickupCodeFromQr("https://example.com/K7M3QX"))
        assertNull(pickupCodeFromQr("LR:K7M3Q"))
        assertNull(pickupCodeFromQr("LR:K7M3QXA"))
        assertNull(pickupCodeFromQr("LR:K7-M3QX")) // not cleaned up: it is not one of our codes
        assertNull(pickupCodeFromQr("LR:K7M3Q0"))
        assertNull(pickupCodeFromQr("Hello world"))
    }
}
