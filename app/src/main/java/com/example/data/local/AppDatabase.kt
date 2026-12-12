package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind

class DownloadConverters {
  @TypeConverter fun fromPlatform(value: MediaPlatform): String = value.name

  @TypeConverter
  fun toPlatform(value: String): MediaPlatform =
    runCatching { MediaPlatform.valueOf(value) }.getOrDefault(MediaPlatform.YOUTUBE)

  @TypeConverter fun fromKind(value: MediaStreamKind): String = value.name

  @TypeConverter
  fun toKind(value: String): MediaStreamKind =
    runCatching { MediaStreamKind.valueOf(value) }.getOrDefault(MediaStreamKind.VIDEO_WITH_AUDIO)

  @TypeConverter fun fromStatus(value: DownloadStatus): String = value.name

  @TypeConverter
  fun toStatus(value: String): DownloadStatus =
    runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.QUEUED)
}

@Database(entities = [DownloadRecordEntity::class], version = 2, exportSchema = false)
@TypeConverters(DownloadConverters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun downloadRecordDao(): DownloadRecordDao

  companion object {
    @Volatile private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "dr_downloader.db",
              )
              .fallbackToDestructiveMigration(true)
              .build()
              .also { instance = it }
        }
    }
  }
}
