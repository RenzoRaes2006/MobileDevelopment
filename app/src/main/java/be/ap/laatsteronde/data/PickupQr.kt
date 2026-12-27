package be.ap.laatsteronde.data

/** The text in the QR code of a ticket starts with this, so the scanner can tell our codes from any other QR code. */
const val PICKUP_QR_PREFIX = "LR:"

/**
 * What a customer types or a scanner reads, made into a code: capitals only, and only the characters a code can have
 * (so spaces and dashes do not matter), at most [PICKUP_CODE_LENGTH] of them. A typed "o" or "1" is dropped: those
 * are never in a code.
 */
fun normalizePickupCode(raw: String): String =
    raw.uppercase().filter { it in PICKUP_CODE_CHARS }.take(PICKUP_CODE_LENGTH)

/** True when [code] is complete: 6 characters of the alphabet of the codes. */
fun isCompletePickupCode(code: String): Boolean =
    code.length == PICKUP_CODE_LENGTH && code.all { it in PICKUP_CODE_CHARS }

/** The text for the QR code of a ticket: "LR:" and the code. */
fun pickupQrText(code: String): String = PICKUP_QR_PREFIX + code

/**
 * The pick-up code in a scanned QR code, or null when it is something else: another QR code, or a code that is not
 * complete. The plain code (without "LR:") is accepted too, for a QR code made by hand.
 */
fun pickupCodeFromQr(scanned: String?): String? {
    val text = scanned?.trim() ?: return null
    val body = if (text.startsWith(PICKUP_QR_PREFIX, ignoreCase = true)) text.drop(PICKUP_QR_PREFIX.length) else text
    // No cleaning here: "LR:ABC-123 and more" must not become a code by throwing characters away.
    val code = body.trim().uppercase()
    return code.takeIf { isCompletePickupCode(it) }
}
