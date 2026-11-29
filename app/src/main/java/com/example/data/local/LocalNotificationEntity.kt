package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_notifications")
data class LocalNotificationEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val message: String,
    val category: String,
    val imageUrl: String = "",
    val releaseVersion: String = "",
    val updateInfo: String = "",
    val updateUrl: String = "",
    val targetTopic: String = "icf_music_all_users",
    val deliveryStatus: String = "SENT",
    val createdAtMs: Long = 0L,
    val receivedAtMs: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val isCleared: Boolean = false
)

@Dao
interface NotificationDao {

    @Query(
        "SELECT * FROM local_notifications WHERE isCleared = 0 ORDER BY createdAtMs DESC, receivedAtMs DESC"
    )
    fun observeAllVisible(): Flow<List<LocalNotificationEntity>>

    @Query(
        "SELECT COUNT(*) FROM local_notifications WHERE isCleared = 0 AND isRead = 0"
    )
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM local_notifications WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LocalNotificationEntity?

    @Query("SELECT * FROM local_notifications WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<LocalNotificationEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: LocalNotificationEntity): Long

    @Query(
        """
        UPDATE local_notifications
        SET title = :title,
            message = :message,
            category = :category,
            imageUrl = :imageUrl,
            releaseVersion = :releaseVersion,
            updateInfo = :updateInfo,
            updateUrl = :updateUrl,
            deliveryStatus = :deliveryStatus,
            createdAtMs = CASE WHEN :createdAtMs > 0 THEN :createdAtMs ELSE createdAtMs END
        WHERE id = :id
        """
    )
    suspend fun updateMetadata(
        id: String,
        title: String,
        message: String,
        category: String,
        imageUrl: String,
        releaseVersion: String,
        updateInfo: String,
        updateUrl: String,
        deliveryStatus: String,
        createdAtMs: Long
    )

    @Query("UPDATE local_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: String)

    @Query("UPDATE local_notifications SET isRead = 1 WHERE isCleared = 0 AND isRead = 0")
    suspend fun markAllAsRead()

    @Query("UPDATE local_notifications SET isCleared = 1, isRead = 1 WHERE isCleared = 0")
    suspend fun clearAllHistory()

    @Query("DELETE FROM local_notifications WHERE id = :id")
    suspend fun deleteById(id: String)
}
