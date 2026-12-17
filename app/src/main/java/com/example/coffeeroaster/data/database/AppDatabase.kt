package com.example.coffeeroaster.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.coffeeroaster.data.database.converter.Converters
import com.example.coffeeroaster.data.database.dao.CoffeeBeanDao
import com.example.coffeeroaster.data.database.dao.RoastProfileDao
import com.example.coffeeroaster.data.database.dao.RoastSessionDao
import com.example.coffeeroaster.data.database.dao.TastingNoteDao
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE profile_steps ADD COLUMN timing_reference TEXT NOT NULL DEFAULT 'ROAST_START'")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE roast_sessions ADD COLUMN planned_steps_json TEXT DEFAULT NULL")
    }
}

@Database(
    entities = [
        CoffeeBeanEntity::class,
        RoastProfileEntity::class,
        ProfileStepEntity::class,
        RoastSessionEntity::class,
        SessionEventEntity::class,
        TastingNoteEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun coffeeBeanDao(): CoffeeBeanDao
    abstract fun roastProfileDao(): RoastProfileDao
    abstract fun roastSessionDao(): RoastSessionDao
    abstract fun tastingNoteDao(): TastingNoteDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "coffee_roaster.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
