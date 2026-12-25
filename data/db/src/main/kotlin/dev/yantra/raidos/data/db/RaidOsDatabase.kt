package dev.yantra.raidos.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/** The app's single SQLite database. Schemas are exported to `data/db/schemas` for migrations. */
@Database(
    version = 1,
    exportSchema = true,
    entities = [
        TripEntity::class,
        ParkingSpotEntity::class,
        FuelEntryEntity::class,
        ServiceRecordEntity::class,
        ExpenseEntity::class,
        VehicleDocumentEntity::class,
        EmergencyContactEntity::class,
    ],
)
@TypeConverters(Converters::class)
abstract class RaidOsDatabase : RoomDatabase() {
    abstract fun trips(): TripDao

    abstract fun parking(): ParkingDao

    abstract fun garage(): GarageDao

    abstract fun contacts(): ContactDao

    companion object {
        private const val FILE_NAME = "raidos.db"

        @Volatile private var instance: RaidOsDatabase? = null

        /**
         * Returns the process-wide database, opening it on first use.
         *
         * Args:
         *     context: Any context; the application context is kept.
         */
        fun get(context: Context): RaidOsDatabase = instance ?: synchronized(this) {
            instance ?: Room
                .databaseBuilder(context.applicationContext, RaidOsDatabase::class.java, FILE_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
                .also { instance = it }
        }
    }
}
