package com.ultimatejw.mjcn.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ultimatejw.mjcn.data.local.dao.ChatDao
import com.ultimatejw.mjcn.data.local.dao.InfoDao
import com.ultimatejw.mjcn.data.local.dao.NoticeDao
import com.ultimatejw.mjcn.data.local.dao.UserDao
import com.ultimatejw.mjcn.data.local.entity.ChatSessionEntity
import com.ultimatejw.mjcn.data.local.entity.InfoEntity
import com.ultimatejw.mjcn.data.local.entity.NoticeEntity
import com.ultimatejw.mjcn.data.local.entity.UserEntity

@Database(
    entities = [UserEntity::class, NoticeEntity::class, ChatSessionEntity::class, InfoEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class MjcnDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun noticeDao(): NoticeDao
    abstract fun chatDao(): ChatDao
    abstract fun infoDao(): InfoDao

    companion object {
        @Volatile
        private var INSTANCE: MjcnDatabase? = null

        fun getInstance(context: Context): MjcnDatabase =
            INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    MjcnDatabase::class.java,
                    "mjcn_database"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }

        /** 북마크 정렬용 bookmarkedAt 컬럼 추가 (기존 북마크 유지) */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notices ADD COLUMN bookmarkedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE infos ADD COLUMN bookmarkedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
