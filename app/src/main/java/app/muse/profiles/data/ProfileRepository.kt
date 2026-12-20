package app.muse.profiles.data

import app.muse.profiles.util.START_URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class ProfileRepository @Inject constructor(private val dao: ProfileDao) {

    val profiles: Flow<List<ProfileEntity>> = dao.observeAll()

    suspend fun create(name: String, color: Int): ProfileEntity {
        val now = System.currentTimeMillis()
        val profile = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            color = color,
            createdAt = now,
            lastUsedAt = now,
            lastUrl = START_URL,
        )
        dao.insert(profile)
        return profile
    }

    suspend fun latest(): ProfileEntity? = dao.latest()

    suspend fun update(id: String, name: String, color: Int) = dao.update(id, name, color)

    suspend fun saveState(id: String, url: String, scrollY: Int) = dao.saveState(id, url, scrollY)

    suspend fun touch(id: String) = dao.touch(id, System.currentTimeMillis())

    suspend fun delete(id: String) = dao.delete(id)
}
