package be.ap.laatsteronde.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on the emulator or a phone, with the real Room and SQLite: the migration from version 3 to 4 must keep what is
 * saved (K12), and the heart must switch in one transaction.
 */
@RunWith(AndroidJUnit4::class)
class FavoritesDatabaseTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val upgradeName = "favorites-upgrade-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(upgradeName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(upgradeName)
    }

    /** A database as the app of version 3 made it: the two tables of that version, with some data in them. */
    private fun createVersion3Database() {
        val callback = object : SupportSQLiteOpenHelper.Callback(3) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_address` (`locationKey` TEXT NOT NULL, `municipality` TEXT NOT NULL, " +
                        "`savedAtMillis` INTEGER NOT NULL, `street` TEXT NOT NULL, `houseNumber` TEXT NOT NULL, " +
                        "`postcode` TEXT NOT NULL, PRIMARY KEY(`locationKey`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_reservation` (`id` TEXT NOT NULL, `customerId` TEXT NOT NULL, " +
                        "`storeId` TEXT NOT NULL, `bagId` TEXT NOT NULL, `bagTitle` TEXT NOT NULL, `storeName` TEXT NOT NULL, " +
                        "`storeAddress` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `priceCents` INTEGER NOT NULL, " +
                        "`pickupCode` TEXT NOT NULL, `pickupDate` TEXT NOT NULL, `pickupFrom` TEXT NOT NULL, " +
                        "`pickupTo` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("INSERT INTO cached_address VALUES ('51.2302,4.4161', 'Antwerpen', 1000, '', '', '')")
                db.execSQL(
                    "INSERT INTO cached_reservation VALUES ('r1', 'customer-1', 'shop-1', 'bag-1', 'Broodmand', " +
                        "'Bakkerij De Korenaar', 'Straat 1', 2, 400, 'ABC123', '2026-12-09', '18:00', '19:30', 'reserved')"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(upgradeName).callback(callback).build()
        )
        helper.writableDatabase.close()
        helper.close()
    }

    @Test
    fun migrationFrom3To4_keepsWhatWasSaved_andAddsTheFavorites() = runBlocking {
        createVersion3Database()

        // No fallbackToDestructiveMigration here: when the migration is wrong, this fails instead of wiping.
        val database = Room.databaseBuilder(context, AppDatabase::class.java, upgradeName)
            .addMigrations(AppDatabase.MIGRATION_3_4)
            .build()
        try {
            val orders = database.reservationDao().ordersOf("customer-1").first()
            assertEquals(listOf("r1"), orders.map { it.id })
            assertEquals("ABC123", orders.single().pickupCode)

            val addresses = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM cached_address")
            addresses.moveToFirst()
            assertEquals(1, addresses.getInt(0))
            addresses.close()

            val favorite = FavoriteShop("customer-1", "shop-1", "Bakkerij De Korenaar", "bakker", "Straat", "1", "2000", "Antwerpen", 5)
            assertTrue(database.favoriteDao().toggle(favorite))
            assertEquals(listOf("shop-1"), database.favoriteDao().favoritesOf("customer-1").first().map { it.shopId })
        } finally {
            database.close()
        }
    }

    @Test
    fun favoritesSurviveClosingAndOpeningTheDatabase() = runBlocking {
        createVersion3Database()
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, upgradeName)
            .addMigrations(AppDatabase.MIGRATION_3_4)
            .build()

        val first = open()
        first.favoriteDao().toggle(FavoriteShop("customer-1", "shop-1", "Bakkerij", "bakker", "Straat", "1", "2000", "Antwerpen", 5))
        first.close()

        val second = open()
        try {
            assertEquals(listOf("shop-1"), second.favoriteDao().favoritesOf("customer-1").first().map { it.shopId })
        } finally {
            second.close()
        }
    }

    private fun inMemory() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    private fun favorite(customer: String, shop: String, savedAt: Long = 1) =
        FavoriteShop(customer, shop, "Winkel $shop", "bakker", "Straat", "1", "2000", "Antwerpen", savedAt)

    @Test
    fun toggle_switchesOnAndOff() = runBlocking {
        val database = inMemory()
        try {
            val dao = database.favoriteDao()
            assertTrue(dao.toggle(favorite("c1", "s1")))
            assertEquals(1, dao.favoritesOf("c1").first().size)
            assertFalse(dao.toggle(favorite("c1", "s1")))
            assertTrue(dao.favoritesOf("c1").first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun twoAccountsOnOnePhone_keepTheirOwnFavorites() = runBlocking {
        val database = inMemory()
        try {
            val dao = database.favoriteDao()
            dao.toggle(favorite("c1", "s1"))
            dao.toggle(favorite("c2", "s1"))
            dao.toggle(favorite("c2", "s2", savedAt = 2))

            assertEquals(listOf("s1"), dao.favoritesOf("c1").first().map { it.shopId })
            assertEquals(listOf("s2", "s1"), dao.favoritesOf("c2").first().map { it.shopId })

            dao.toggle(favorite("c2", "s1"))
            assertEquals("the other account keeps its heart", listOf("s1"), dao.favoritesOf("c1").first().map { it.shopId })
        } finally {
            database.close()
        }
    }

    @Test
    fun manyFastTaps_endInTheRightState() = runBlocking {
        val database = inMemory()
        try {
            val dao = database.favoriteDao()
            repeat(7) { dao.toggle(favorite("c1", "s1")) }
            assertEquals("seven taps is on", 1, dao.favoritesOf("c1").first().size)
            dao.toggle(favorite("c1", "s1"))
            assertEquals("eight taps is off", 0, dao.favoritesOf("c1").first().size)
        } finally {
            database.close()
        }
    }

    @Test
    fun savingAgain_replacesTheCopyOfTheShop() = runBlocking {
        val database = inMemory()
        try {
            val dao = database.favoriteDao()
            dao.save(favorite("c1", "s1"))
            dao.save(favorite("c1", "s1").copy(name = "Nieuwe naam"))

            val saved = dao.favoritesOf("c1").first()
            assertEquals(1, saved.size)
            assertEquals("Nieuwe naam", saved.single().name)
        } finally {
            database.close()
        }
    }
}
