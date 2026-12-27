package be.ap.laatsteronde.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The local database of the app: the address cache, the saved reservations and the favorite shops.
 * Version 4 added the favorites, with a real migration ([MIGRATION_3_4]): the favorites are not a copy of data from the
 * internet, so they must survive an update of the app.
 */
@Database(
    entities = [CachedAddress::class, CachedReservation::class, FavoriteShop::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun addressDao(): AddressDao
    abstract fun reservationDao(): ReservationDao
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        /** Version 3 to 4: only adds the table of the favorites; nothing that is saved already is touched. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_shop` (" +
                        "`customerId` TEXT NOT NULL, `shopId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, `street` TEXT NOT NULL, `houseNumber` TEXT NOT NULL, " +
                        "`postcode` TEXT NOT NULL, `municipality` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`customerId`, `shopId`))"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        /** One database for the whole app. */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "laatste_ronde.db"
                )
                    // The address cache and the saved reservations are only a copy of data from the internet, so
                    // after an old version (before 3) they may simply start empty. The favorites (K12) are not a
                    // copy: from version 3 on every step has a real migration, so nothing is wiped.
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
