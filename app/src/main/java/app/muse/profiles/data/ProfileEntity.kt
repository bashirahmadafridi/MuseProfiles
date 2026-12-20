package app.muse.profiles.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.room.Entity
import androidx.room.PrimaryKey

val ProfileColors: List<Int> = listOf(
    Color(0xFF6750A4), Color(0xFF1E88E5), Color(0xFF00897B),
    Color(0xFFF4511E), Color(0xFFD81B60), Color(0xFF546E7A),
).map { it.toArgb() }

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    val createdAt: Long,
    val lastUsedAt: Long,
    val lastUrl: String,
    val scrollY: Int = 0,
) {
    val initial: String
        get() = name.trim().firstOrNull()?.uppercase() ?: "?"

    /** Name used for the androidx.webkit Profile. Alphanumeric only. */
    val webProfileName: String
        get() = "p" + id.replace("-", "")
}
