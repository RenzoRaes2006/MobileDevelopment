package be.ap.laatsteronde.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PickupCodeTest {
    @Test
    fun code_hasSixAllowedCharacters() {
        val random = Random(1)
        repeat(200) {
            val code = newPickupCode(random)
            assertEquals(6, code.length)
            assertTrue(code.all { it in PICKUP_CODE_CHARS })
        }
    }
}
