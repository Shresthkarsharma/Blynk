package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset

@Database(
    entities = [DeviceProfile::class, GifAnimationAsset::class],
    version = 6,
    exportSchema = true
)
abstract class AuraPodDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun gifAnimationDao(): GifAnimationDao

    companion object {
        @Volatile
        private var instance: AuraPodDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE device_profiles ADD COLUMN cardLookName TEXT NOT NULL DEFAULT 'OBSIDIAN_MATTE'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE device_profiles ADD COLUMN batteryUpdatedAt INTEGER")
                // Remove any duplicate MAC rows keeping the most recently synced entry before adding unique index.
                db.execSQL(
                    """
                    DELETE FROM device_profiles
                    WHERE macAddress IS NOT NULL
                      AND id NOT IN (
                          SELECT id FROM (
                              SELECT id, macAddress, MAX(lastSyncedAt)
                              FROM device_profiles
                              WHERE macAddress IS NOT NULL
                              GROUP BY macAddress
                          )
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_device_profiles_macAddress ON device_profiles(macAddress)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE device_profiles SET cardLookName = 'CLEAN_SHEET' WHERE cardLookName = 'OBSIDIAN_MATTE'"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gif_animations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `modelKeyword` TEXT NOT NULL,
                        `formFactorName` TEXT NOT NULL,
                        `fileUri` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE device_profiles ADD COLUMN autoPopupEnabled INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        fun getInstance(context: Context): AuraPodDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuraPodDatabase::class.java,
                    "aurapod_devices.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
