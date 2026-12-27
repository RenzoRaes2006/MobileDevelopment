package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.data.local.CachedReservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderGroupsTest {

    private fun order(
        id: String,
        bagId: String = "bag-1",
        title: String = "Brood",
        quantity: Int = 1,
        priceCents: Int = 400,
        store: String = "shop-1",
        code: String = "ABC234",
        from: String = "18:00",
        to: String = "19:30"
    ) = CachedReservation(
        id, "customer", store, bagId, title, "Bakkerij $store", "Straat 1", quantity, priceCents,
        code, "2026-11-25", from, to, CachedReservation.RESERVED
    )

    @Test
    fun oneOrder_isOneGroupWithOneLine() {
        val groups = groupOrders(listOf(order("a", quantity = 2)))

        assertEquals(1, groups.size)
        assertEquals(listOf("a"), groups.single().reservationIds)
        assertEquals(1, groups.single().lines.size)
        assertEquals(2, groups.single().totalQuantity)
        assertEquals(800, groups.single().totalCents)
    }

    @Test
    fun twoOrdersWithTheSameCodeAtTheSameShop_areOneGroup() {
        val groups = groupOrders(
            listOf(
                order("a", bagId = "bread", title = "Brood", priceCents = 400),
                order("b", bagId = "cake", title = "Taart", priceCents = 700, from = "17:00", to = "20:00")
            )
        )

        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals(listOf("a", "b"), group.reservationIds)
        assertEquals(listOf("Brood", "Taart"), group.lines.map { it.title })
        assertEquals(2, group.totalQuantity)
        assertEquals(1100, group.totalCents)
        assertEquals("the earliest start of the windows", "17:00", group.pickupFrom)
        assertEquals("the latest end of the windows", "20:00", group.pickupTo)
    }

    @Test
    fun theSamePackageTwice_isOneLineWithTheNumbersAddedUp() {
        val group = groupOrders(listOf(order("a", quantity = 1), order("b", quantity = 2))).single()

        assertEquals(1, group.lines.size)
        assertEquals(3, group.lines.single().quantity)
        assertEquals(1200, group.totalCents)
        assertEquals(listOf("a", "b"), group.reservationIds)
    }

    @Test
    fun differentShops_areDifferentGroups_evenWithTheSameCode() {
        val groups = groupOrders(listOf(order("a", store = "shop-1"), order("b", store = "shop-2")))

        assertEquals(2, groups.size)
    }

    @Test
    fun differentCodesAtTheSameShop_areDifferentGroups() {
        // Orders from before the codes were shared stay as they were.
        val groups = groupOrders(listOf(order("a", code = "ABC234"), order("b", code = "XYZ789")))

        assertEquals(listOf("ABC234", "XYZ789"), groups.map { it.pickupCode })
    }

    @Test
    fun theGroups_keepTheOrderOfTheFirstOrderOfEach() {
        val groups = groupOrders(
            listOf(
                order("a", store = "shop-1", code = "AAAAAA"),
                order("b", store = "shop-2", code = "BBBBBB"),
                order("c", store = "shop-1", code = "AAAAAA")
            )
        )

        assertEquals(listOf("AAAAAA", "BBBBBB"), groups.map { it.pickupCode })
        assertEquals(listOf("a", "c"), groups.first().reservationIds)
    }

    @Test
    fun noOrders_noGroups() {
        assertTrue(groupOrders(emptyList()).isEmpty())
    }

    @Test
    fun aNewReservation_takesTheCodeOfAWaitingOrder() {
        assertEquals("ABC234", pickupCodeForNewReservation(listOf("ABC234")) { error("not needed") })
    }

    @Test
    fun aNewReservation_withoutAWaitingOrder_getsANewCode() {
        assertEquals("NEW234", pickupCodeForNewReservation(emptyList()) { "NEW234" })
        assertEquals("NEW234", pickupCodeForNewReservation(listOf("")) { "NEW234" })
    }

    @Test
    fun withSeveralWaitingCodes_theSmallestIsTaken_whateverTheOrder() {
        assertEquals("ABC234", pickupCodeForNewReservation(listOf("XYZ789", "ABC234")) { "NEW234" })
        assertEquals("ABC234", pickupCodeForNewReservation(listOf("ABC234", "XYZ789")) { "NEW234" })
    }

    // --- canCancel (K11) ---

    private fun line(date: String = "2026-11-25", from: String = "18:00") = OrderLine(
        bagId = "bag-1", title = "Brood", quantity = 1, priceCents = 400, pickupDate = date,
        pickupFrom = from, pickupTo = "19:30", reservationIds = listOf("a")
    )

    @Test
    fun canCancel_untilTheWindowBegins() {
        assertTrue(canCancel(line(), today = "2026-11-25", now = "12:00"))
        assertTrue(canCancel(line(), today = "2026-11-25", now = "17:59"))
    }

    @Test
    fun canCancel_notFromTheStartOfTheWindow() {
        assertEquals(false, canCancel(line(), today = "2026-11-25", now = "18:00"))
        assertEquals(false, canCancel(line(), today = "2026-11-25", now = "18:30"))
        assertEquals(false, canCancel(line(), today = "2026-11-25", now = "23:59"))
    }

    @Test
    fun canCancel_aDayInTheFuture_isAlwaysPossible() {
        assertTrue(canCancel(line(date = "2026-11-26", from = "00:00"), today = "2026-11-25", now = "23:59"))
    }

    @Test
    fun canCancel_aDayInThePast_isNotPossible() {
        assertEquals(false, canCancel(line(date = "2026-11-24", from = "23:00"), today = "2026-11-25", now = "00:01"))
    }

    @Test
    fun theLines_knowTheirReservations_soCancellingTouchesAllOfThem() {
        val group = groupOrders(listOf(order("a", quantity = 1), order("b", quantity = 2))).single()

        assertEquals(listOf("a", "b"), group.lines.single().reservationIds)
        assertEquals("2026-11-25", group.lines.single().pickupDate)
    }
}
