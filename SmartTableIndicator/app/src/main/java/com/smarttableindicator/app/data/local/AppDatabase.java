package com.smarttableindicator.app.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/**
 * Room Database for the Smart Table Indicator app.
 * 
 * This database serves as the single source of truth for table status data,
 * receiving updates from both the UDP path (fast local) and Firebase path
 * (reliable cloud) through the SyncManager.
 * 
 * Uses a singleton pattern to ensure only one instance exists throughout
 * the application lifecycle.
 */
@Database(entities = {TableEntity.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    /**
     * Returns the DAO for table operations
     */
    public abstract TableDao tableDao();

    /**
     * Singleton instance of the database
     */
    private static volatile AppDatabase INSTANCE;

    /**
     * Database name constant
     */
    private static final String DATABASE_NAME = "smart_table_db";

    /**
     * Gets the singleton instance of the database.
     * Uses double-checked locking for thread safety.
     * 
     * @param context Application context (will be converted to application context internally)
     * @return The singleton AppDatabase instance
     */
    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            AppDatabase.class,
                            DATABASE_NAME
                    )
                    // Allow destructive migration for development
                    // TODO: Implement proper migrations for production
                    .fallbackToDestructiveMigration()
                    .build();
                }
            }
        }
        return INSTANCE;
    }

    /**
     * Closes the database and clears the singleton instance.
     * Should only be called when the application is terminating
     * or during testing.
     */
    public static void destroyInstance() {
        if (INSTANCE != null) {
            if (INSTANCE.isOpen()) {
                INSTANCE.close();
            }
            INSTANCE = null;
        }
    }
}