package be.ap.laatsteronde.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** The local database of the app: the address cache and the saved reservations. */
@Database(entities = [CachedAddress::class, CachedReservation::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun addressDao(): AddressDao
    abstract fun reservationDao(): ReservationDao

    companion object {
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
                    // Both tables are only a copy of data from the internet, so after a new version they may
                    // simply start empty. The favorites (K12) are not a copy: they need a real migration.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
