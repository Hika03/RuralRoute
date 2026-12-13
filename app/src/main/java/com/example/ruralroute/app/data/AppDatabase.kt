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
    version = 5,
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

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE addresses ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE addresses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE addresses ADD COLUMN deletedAt INTEGER DEFAULT NULL")
                db.execSQL("""
                    UPDATE addresses
                    SET syncId = lower(hex(randomblob(16))),
                        updatedAt = COALESCE(lastVisit, CAST(strftime('%s','now') AS INTEGER) * 1000)
                    WHERE syncId = ''
                """)
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE delivery_routes ADD COLUMN startLatitude REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE delivery_routes ADD COLUMN startLongitude REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE delivery_routes ADD COLUMN avoidTolls INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE route_stops SET deliveryOutcome = CASE WHEN isDelivered = 1 THEN 'Consegnato' ELSE '' END")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ruralroute_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
