package com.cura.medicalai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local medical history: conversations, flashcards + MCQ, lab/imaging/Rx
 * results and archived OpenFDA interaction checks.
 *
 * The database file itself is excluded from Android Auto Backup (see
 * res/xml/backup_rules.xml): the user exports an explicit JSON file instead.
 */
@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        FlashcardEntity::class,
        McqEntity::class,
        LabResultEntity::class,
        InteractionCheckEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CuraDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun mcqDao(): McqDao
    abstract fun labDao(): LabDao

    companion object {
        const val NAME = "cura.db"

        @Volatile
        private var instance: CuraDatabase? = null

        fun get(context: Context): CuraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CuraDatabase::class.java,
                    NAME,
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
