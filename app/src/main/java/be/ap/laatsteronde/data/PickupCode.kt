package be.ap.laatsteronde.data

import kotlin.random.Random

/** No 0/O and 1/I: the merchant reads the code from the phone of the customer. */
const val PICKUP_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
const val PICKUP_CODE_LENGTH = 6

/** A new pick-up code of 6 characters (K9). */
fun newPickupCode(random: Random = Random.Default): String =
    (1..PICKUP_CODE_LENGTH).map { PICKUP_CODE_CHARS.random(random) }.joinToString("")
