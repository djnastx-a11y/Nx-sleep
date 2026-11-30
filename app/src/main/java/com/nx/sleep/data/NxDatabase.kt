package com.nx.sleep.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [NightEntity::class, EpochEntity::class, EventEntity::class], version = 1, exportSchema = false)
abstract class NxDatabase : RoomDatabase() {
    abstract fun nights(): NightDao
    abstract fun epochs(): EpochDao
    abstract fun events(): EventDao

    companion object {
        const val NAME = "nxsleep.db"
        fun create(context: Context): NxDatabase =
            Room.databaseBuilder(context, NxDatabase::class.java, NAME).build()
    }
}
