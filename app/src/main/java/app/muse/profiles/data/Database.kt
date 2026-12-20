package app.muse.profiles.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: String): ProfileEntity?

    @Query("SELECT * FROM profiles ORDER BY lastUsedAt DESC LIMIT 1")
    suspend fun latest(): ProfileEntity?

    @Insert
    suspend fun insert(profile: ProfileEntity)

    @Query("UPDATE profiles SET name = :name, color = :color WHERE id = :id")
    suspend fun update(id: String, name: String, color: Int)

    @Query("UPDATE profiles SET lastUrl = :url, scrollY = :scrollY WHERE id = :id")
    suspend fun saveState(id: String, url: String, scrollY: Int)

    @Query("UPDATE profiles SET lastUsedAt = :time WHERE id = :id")
    suspend fun touch(id: String, time: Long)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ProfileEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
}
