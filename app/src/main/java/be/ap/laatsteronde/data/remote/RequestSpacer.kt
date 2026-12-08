package be.ap.laatsteronde.data.remote

/**
 * Keeps requests at least [intervalMillis] apart: Nominatim allows at most one request per second.
 * [now] and [pause] are parameters so a unit test does not have to wait.
 */
class RequestSpacer(
    private val intervalMillis: Long = 1_000,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = { Thread.sleep(it) }
) {
    private var nextAllowed = 0L

    /** Waits until the next request may start. @Synchronized: two requests cannot take the same turn. */
    @Synchronized
    fun waitForTurn() {
        val wait = nextAllowed - now()
        if (wait > 0) pause(wait)
        nextAllowed = now() + intervalMillis
    }
}
