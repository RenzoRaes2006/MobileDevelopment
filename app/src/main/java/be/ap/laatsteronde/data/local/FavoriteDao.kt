package be.ap.laatsteronde.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Reads and writes the favorite shops saved on this phone. */
@Dao
interface FavoriteDao {
    /** The favorites of one customer, the last saved first. Room sends a new list after every change. */
    @Query("SELECT * FROM favorite_shop WHERE customerId = :customerId ORDER BY savedAt DESC, name ASC")
    fun favoritesOf(customerId: String): Flow<List<FavoriteShop>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(favorite: FavoriteShop)

    @Query("DELETE FROM favorite_shop WHERE customerId = :customerId AND shopId = :shopId")
    suspend fun delete(customerId: String, shopId: String)

    @Query("SELECT COUNT(*) FROM favorite_shop WHERE customerId = :customerId AND shopId = :shopId")
    suspend fun count(customerId: String, shopId: String): Int

    /**
     * The heart was tapped: a favorite goes away, a shop that is no favorite becomes one. Looking and changing happen in
     * one transaction, so two fast taps give "on" and then "off", never two writes that cross each other.
     * Returns true when the shop is a favorite afterwards.
     */
    @Transaction
    suspend fun toggle(favorite: FavoriteShop): Boolean {
        return if (count(favorite.customerId, favorite.shopId) > 0) {
            delete(favorite.customerId, favorite.shopId)
            false
        } else {
            save(favorite)
            true
        }
    }
}
