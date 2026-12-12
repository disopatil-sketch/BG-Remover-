package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val originalPath: String,
    val cutoutPath: String,
    val editedPath: String,
    val mediaType: String = "IMAGE", // "IMAGE" or "VIDEO"
    val subjectLabel: String = "Subject",
    val templateId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorite_backgrounds")
data class FavoriteBackgroundEntity(
    @PrimaryKey val id: String,
    val label: String,
    val category: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long = primaryColorHex,
    val drawableResName: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun getAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC LIMIT 10")
    fun getRecentProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: Long)

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ProjectEntity?
}

@Dao
interface FavoriteBackgroundDao {
    @Query("SELECT * FROM favorite_backgrounds ORDER BY createdAt DESC")
    fun getAllFavorites(): Flow<List<FavoriteBackgroundEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(bg: FavoriteBackgroundEntity)

    @Query("DELETE FROM favorite_backgrounds WHERE id = :id")
    suspend fun removeFavorite(id: String)
}

@Database(
    entities = [ProjectEntity::class, FavoriteBackgroundEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun favoriteBackgroundDao(): FavoriteBackgroundDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bg_remover_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val favoriteDao: FavoriteBackgroundDao
) {
    val allProjects: Flow<List<ProjectEntity>> = projectDao.getAllProjects()
    val recentProjects: Flow<List<ProjectEntity>> = projectDao.getRecentProjects()
    val favoriteBackgrounds: Flow<List<FavoriteBackgroundEntity>> = favoriteDao.getAllFavorites()

    suspend fun saveProject(project: ProjectEntity): Long = projectDao.upsertProject(project)

    suspend fun deleteProject(id: Long) = projectDao.deleteProjectById(id)

    suspend fun getProject(id: Long): ProjectEntity? = projectDao.getProjectById(id)

    suspend fun toggleFavoriteBackground(bg: FavoriteBackgroundEntity, isCurrentlyFav: Boolean) {
        if (isCurrentlyFav) {
            favoriteDao.removeFavorite(bg.id)
        } else {
            favoriteDao.addFavorite(bg)
        }
    }
}
