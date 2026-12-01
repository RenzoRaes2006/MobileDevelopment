package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.data.Coordinates
import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A package with the shop it comes from and how far that shop is from the customer. */
data class PackageOffer(
    val pack: FoodPackage,
    val shop: Shop,
    val distanceMeters: Double
)

/**
 * The packages of one shop: what the map shows as one marker. [fromPriceCents] is the lowest price
 * ("Vanaf €4"), [remaining] the number of packages left in all, and the window runs from the
 * earliest start to the latest end.
 */
data class ShopOffers(
    val shop: Shop,
    val offers: List<PackageOffer>,
    val distanceMeters: Double
) {
    val fromPriceCents: Int get() = offers.minOf { it.pack.details.priceCents }
    val remaining: Int get() = offers.sumOf { it.pack.details.quantity }
    val pickupFrom: String get() = offers.minOf { it.pack.details.pickupFrom }
    val pickupTo: String get() = offers.maxOf { it.pack.details.pickupTo }
}

private const val EARTH_RADIUS_METERS = 6_371_000.0

/** The distance over the earth between two places in meters (haversine formula). */
fun distanceBetween(from: Coordinates, to: Coordinates): Double {
    val latitudeDelta = Math.toRadians(to.latitude - from.latitude)
    val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
    val a = sin(latitudeDelta / 2).pow(2) +
        cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) * sin(longitudeDelta / 2).pow(2)
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
}

/** A distance as the customer reads it: "350 m" under a kilometer, "1,2 km" above (as in the Figma, with a comma). */
fun formatDistance(meters: Double): String {
    val roundedMeters = ((meters / 10).roundToInt() * 10).coerceAtLeast(10)
    if (roundedMeters < 1000) return "%d m".format(Locale.ROOT, roundedMeters)
    val kilometers = (meters / 100).roundToInt() / 10.0
    return if (kilometers < 10.0) {
        "%.1f km".format(Locale.ROOT, kilometers).replace('.', ',')
    } else {
        "%d km".format(Locale.ROOT, (meters / 1000).roundToInt())
    }
}

/** The discount in whole percent: 400 of 1200 is 67 (the "-67%" of the Figma). */
fun discountPercent(priceCents: Int, originalPriceCents: Int): Int {
    if (originalPriceCents <= 0) return 0
    return ((1.0 - priceCents.toDouble() / originalPriceCents) * 100).roundToInt().coerceIn(0, 100)
}

/**
 * True when a customer can still get this package (K3): at least one is left and the pick-up window is
 * not over yet. [currentTime] is the time now as "HH:mm"; times in that form sort in the right order as text.
 * A window that already started but did not end yet still counts.
 */
fun isStillAvailable(pack: FoodPackage, currentTime: String): Boolean =
    pack.details.quantity >= 1 && pack.details.pickupTo > currentTime

/**
 * Joins each package with its shop and sorts them by distance from [from], nearest first. A package
 * of a shop we do not know (for example a shop that is not complete) is left out, because the
 * customer could not see where it comes from. Packages at the same distance are sorted by the end of the pick-up window.
 */
fun buildOffers(packages: List<FoodPackage>, shops: List<Shop>, from: Coordinates): List<PackageOffer> {
    val shopsByOwner = shops.associateBy { it.ownerId }
    return packages
        .mapNotNull { pack ->
            val shop = shopsByOwner[pack.ownerId] ?: return@mapNotNull null
            PackageOffer(pack, shop, distanceBetween(from, shop.details.location))
        }
        .sortedWith(compareBy<PackageOffer> { it.distanceMeters }.thenBy { it.pack.details.pickupTo })
}

/** A price for a small label on the map: "€4" for whole euros and "€5,50" otherwise (as in the Figma). */
fun formatPriceShort(cents: Int): String =
    if (cents % 100 == 0) "€%d".format(Locale.ROOT, cents / 100)
    else "€%d,%02d".format(Locale.ROOT, cents / 100, cents % 100)

/** Groups the offers per shop, the nearest shop first. */
fun groupByShop(offers: List<PackageOffer>): List<ShopOffers> =
    offers.groupBy { it.shop.ownerId }
        .values
        .map { ShopOffers(shop = it.first().shop, offers = it, distanceMeters = it.first().distanceMeters) }
        .sortedBy { it.distanceMeters }

/** The distance filters on Ontdekken (K6): at most 1, 5 or 10 km away. */
val DISTANCE_FILTERS_KM = listOf(1, 5, 10)

/** The offers within [maxKm] kilometers (null: any distance) of the [category] (null: every kind of shop). */
fun filterOffers(offers: List<PackageOffer>, maxKm: Int?, category: ShopCategory?): List<PackageOffer> =
    offers.filter { offer ->
        val nearEnough = maxKm == null || offer.distanceMeters <= maxKm * METERS_PER_KILOMETER
        val rightKind = category == null || offer.shop.details.category == category
        nearEnough && rightKind
    }

private const val METERS_PER_KILOMETER = 1000.0
private const val MINUTES_PER_HOUR = 60

/** Minutes from [from] to [to], both "HH:mm" of the same day: from "18:05" to "18:30" is 25. */
fun minutesBetween(from: String, to: String): Int = minutesOfDay(to) - minutesOfDay(from)

private fun minutesOfDay(time: String): Int {
    val (hours, minutes) = time.split(":").map { it.toInt() }
    return hours * MINUTES_PER_HOUR + minutes
}

/** An offer in the row "Laatste ronde" with the minutes until its pick-up window closes. */
data class LastRoundOffer(val offer: PackageOffer, val minutesLeft: Int)

/** Only packages that close within this many minutes are in "Laatste ronde". */
const val LAST_ROUND_WINDOW_MINUTES = 120

/** At most this many cards in "Laatste ronde", so the row stays short. */
const val LAST_ROUND_MAX_OFFERS = 5

/**
 * The row "Laatste ronde" (Figma "4 - Ontdekken"): the offers whose pick-up window closes within
 * [LAST_ROUND_WINDOW_MINUTES] minutes from [currentTime], the one that closes first at the front.
 */
fun lastRound(offers: List<PackageOffer>, currentTime: String): List<LastRoundOffer> =
    offers.map { LastRoundOffer(it, minutesBetween(currentTime, it.pack.details.pickupTo)) }
        .filter { it.minutesLeft in 1..LAST_ROUND_WINDOW_MINUTES }
        .sortedBy { it.minutesLeft }
        .take(LAST_ROUND_MAX_OFFERS)
