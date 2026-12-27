package be.ap.laatsteronde.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Reads and writes the reservations saved on this phone. */
@Dao
interface ReservationDao {
    /** The orders of one customer, newest pick-up day first. Room sends a new list after every change. */
    @Query("SELECT * FROM cached_reservation WHERE customerId = :customerId ORDER BY pickupDate DESC, pickupFrom DESC")
    fun ordersOf(customerId: String): Flow<List<CachedReservation>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(reservations: List<CachedReservation>)

    /** Changes the status of some saved reservations, for example after one was cancelled (K11). */
    @Query("UPDATE cached_reservation SET status = :status WHERE id IN (:ids)")
    suspend fun setStatus(ids: List<String>, status: String)

    @Query("DELETE FROM cached_reservation WHERE customerId = :customerId")
    suspend fun deleteOf(customerId: String)

    /** Makes the saved orders of a customer equal to [reservations], in one step so the screen never flickers empty. */
    @Transaction
    suspend fun replaceOf(customerId: String, reservations: List<CachedReservation>) {
        deleteOf(customerId)
        save(reservations)
    }
}
