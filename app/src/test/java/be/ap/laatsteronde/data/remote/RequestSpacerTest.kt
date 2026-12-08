package be.ap.laatsteronde.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class RequestSpacerTest {
    @Test
    fun requestsAreAtLeastOneSecondApart() {
        var clock = 10_000L
        val pauses = mutableListOf<Long>()
        val spacer = RequestSpacer(now = { clock }, pause = { pauses += it; clock += it })

        spacer.waitForTurn() // the first one starts at once
        clock += 300
        spacer.waitForTurn() // 300 ms later: waits the other 700
        clock += 5_000
        spacer.waitForTurn() // long after: no waiting

        assertEquals(listOf(700L), pauses)
    }
}
