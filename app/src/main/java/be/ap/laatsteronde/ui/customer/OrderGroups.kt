package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.data.local.CachedReservation

/** One kind of package in an order: all reservations of the same package are added up. */
data class OrderLine(
    val bagId: String,
    val title: String,
    val quantity: Int,
    /** The price of one, in cents. */
    val priceCents: Int,
    val pickupDate: String,
    val pickupFrom: String,
    val pickupTo: String,
    /** The reservations that make this line: cancelling the line cancels all of them. */
    val reservationIds: List<String>
)

/**
 * The orders of one customer at one shop that are handed over together: they share one pick-up code. Reserving a second
 * package at a shop, while the first was not collected yet, gives the second reservation the code of the first, so the
 * customer shows one ticket and the merchant hands everything over in one go.
 */
data class OrderGroup(
    val storeId: String,
    val storeName: String,
    val storeAddress: String,
    val pickupCode: String,
    val pickupDate: String,
    val lines: List<OrderLine>,
    /** The ids of all reservations in the group. */
    val reservationIds: List<String>
) {
    /** How many packages the customer gets in all. */
    val totalQuantity: Int get() = lines.sumOf { it.quantity }

    /** What the customer pays in the shop, in cents. */
    val totalCents: Int get() = lines.sumOf { it.priceCents * it.quantity }

    /** The first start and the last end of the pick-up windows of the lines. */
    val pickupFrom: String get() = lines.minOf { it.pickupFrom }
    val pickupTo: String get() = lines.maxOf { it.pickupTo }
}

/** The lines of some reservations: the same package is one line, with the numbers added up; in the order of the first one. */
fun orderLines(reservations: List<CachedReservation>): List<OrderLine> =
    reservations.groupBy { it.bagId }.values.map { sameBag ->
        val first = sameBag.first()
        OrderLine(
            bagId = first.bagId,
            title = first.bagTitle,
            quantity = sameBag.sumOf { it.quantity },
            priceCents = first.priceCents,
            pickupDate = first.pickupDate,
            pickupFrom = sameBag.minOf { it.pickupFrom },
            pickupTo = sameBag.maxOf { it.pickupTo },
            reservationIds = sameBag.map { it.id }
        )
    }

/**
 * Puts the [orders] that belong together in one group: the same shop and the same pick-up code. The groups come in the
 * order of the first order of each, so a list that was sorted stays sorted.
 */
fun groupOrders(orders: List<CachedReservation>): List<OrderGroup> =
    orders.groupBy { it.storeId to it.pickupCode }.values.map { members ->
        val first = members.first()
        OrderGroup(
            storeId = first.storeId,
            storeName = first.storeName,
            storeAddress = first.storeAddress,
            pickupCode = first.pickupCode,
            pickupDate = first.pickupDate,
            lines = orderLines(members),
            reservationIds = members.map { it.id }
        )
    }

/**
 * The pick-up code a new reservation gets: the code of an order of the same customer at the same shop and on the same
 * day that is still waiting ([waiting]), so the two are one order; otherwise [newCode]. When there are several waiting
 * codes (orders from before this existed), the smallest one is taken, so the choice does not depend on the order.
 */
fun pickupCodeForNewReservation(waiting: List<String>, newCode: () -> String): String =
    waiting.filter { it.isNotBlank() }.minOrNull() ?: newCode()

/** The pick-up window of an order as text: "Vandaag 18:00 – 19:30", or the day for another day: "za 15 jun · 18:00 – 19:30". */
@androidx.compose.runtime.Composable
fun pickupWindowText(date: String, from: String, to: String): String =
    if (date == be.ap.laatsteronde.ui.merchant.todayAsText()) {
        androidx.compose.ui.res.stringResource(be.ap.laatsteronde.R.string.customer_package_window, from, to)
    } else {
        androidx.compose.ui.res.stringResource(be.ap.laatsteronde.R.string.order_window_other_day, formatOrderDate(date), from, to)
    }

/**
 * True while a customer may still cancel this line (K11): the pick-up window has not begun. [today] is "yyyy-MM-dd" and
 * [now] "HH:mm", which sort in the right order as text. From the start of the window on the merchant counts on the package.
 */
fun canCancel(line: OrderLine, today: String, now: String): Boolean =
    line.pickupDate > today || (line.pickupDate == today && line.pickupFrom > now)
