package com.example.ruralroute.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AddressEntity::class,
        DeliveryRouteEntity::class,
        RouteStopEntity::class,
        PriorityCircleEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun addressDao(): AddressDao
    abstract fun routeDao(): RouteDao

    companion object {

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS delivery_routes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        isOptimized INTEGER NOT NULL,
                        isConfirmed INTEGER NOT NULL,
                        optimizedAt INTEGER
                    )
                """)

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS route_stops (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        routeId INTEGER NOT NULL,
                        addressId INTEGER,
                        recipientName TEXT NOT NULL,
                        street TEXT NOT NULL,
                        houseNumber TEXT NOT NULL,
                        municipality TEXT NOT NULL,
                        latitude REAL,
                        longitude REAL,
                        notes TEXT NOT NULL,
                        packageCount INTEGER NOT NULL,
                        insertionNumber INTEGER NOT NULL,
                        navigationNumber INTEGER,
                        priorityCircleId INTEGER,
                        isDelivered INTEGER NOT NULL,
                        deliveryOutcome TEXT NOT NULL,
                        FOREIGN KEY(routeId)
                            REFERENCES delivery_routes(id)
                            ON UPDATE NO ACTION
                            ON DELETE CASCADE
                    )
                """)

                db.execSQL("""
                    CREATE INDEX IF NOT EXISTS index_route_stops_routeId
                    ON route_stops(routeId)
                """)

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS priority_circles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        routeId INTEGER NOT NULL,
                        priority INTEGER NOT NULL,
                        centerLatitude REAL NOT NULL,
                        centerLongitude REAL NOT NULL,
                        radiusMeters REAL NOT NULL,
                        FOREIGN KEY(routeId)
                            REFERENCES delivery_routes(id)
                            ON UPDATE NO ACTION
                            ON DELETE CASCADE
                    )
                """)

                db.execSQL("""
                    CREATE INDEX IF NOT EXISTS index_priority_circles_routeId
                    ON priority_circles(routeId)
                """)
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE addresses ADD COLUMN gpsAccuracyMeters REAL"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ruralroute_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
