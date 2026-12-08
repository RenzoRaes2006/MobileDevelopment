package be.ap.laatsteronde.data

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** No 0/O and 1/I: the merchant reads the code from the phone of the customer. */
const val PICKUP_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
const val PICKUP_CODE_LENGTH = 6

/** SecureRandom: the code proves who reserved, so nobody may be able to predict the next one. */
private val secureRandom = SecureRandom().asKotlinRandom()

/** A new pick-up code of 6 characters (K9). */
fun newPickupCode(random: Random = secureRandom): String =
    (1..PICKUP_CODE_LENGTH).map { PICKUP_CODE_CHARS.random(random) }.joinToString("")
