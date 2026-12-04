package com.cap0.studio.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.OutfitSlotRef
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

class Converters {
    @TypeConverter
    fun slotsToJson(v: List<OutfitSlotRef>): String = json.encodeToString(ListSerializer(OutfitSlotRef.serializer()), v)

    @TypeConverter
    fun slotsFromJson(v: String): List<OutfitSlotRef> =
        runCatching { json.decodeFromString(ListSerializer(OutfitSlotRef.serializer()), v) }.getOrDefault(emptyList())

    @TypeConverter
    fun fitToJson(v: FitState): String = json.encodeToString(FitState.serializer(), v)

    @TypeConverter
    fun fitFromJson(v: String): FitState = runCatching { json.decodeFromString(FitState.serializer(), v) }.getOrDefault(FitState())

    @TypeConverter
    fun idsToJson(v: List<Long>): String = json.encodeToString(ListSerializer(Long.serializer()), v)

    @TypeConverter
    fun idsFromJson(v: String): List<Long> =
        runCatching { json.decodeFromString(ListSerializer(Long.serializer()), v) }.getOrDefault(emptyList())
}

@Dao
interface GarmentDao {
    @Query("SELECT * FROM garments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GarmentEntity>>

    @Query("SELECT * FROM garments")
    suspend fun all(): List<GarmentEntity>

    @Query("SELECT * FROM garments WHERE id = :id")
    suspend fun byId(id: Long): GarmentEntity?

    @Query("SELECT * FROM garments WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<GarmentEntity>

    @Query("SELECT COUNT(*) FROM garments")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(g: GarmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(g: List<GarmentEntity>): List<Long>

    @Update
    suspend fun update(g: GarmentEntity)

    @Update
    suspend fun updateAll(g: List<GarmentEntity>)

    @Delete
    suspend fun delete(g: GarmentEntity)

    @Query("DELETE FROM garments WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)

    @Query("DELETE FROM garments")
    suspend fun clear()
}

@Dao
interface OutfitDao {
    @Query("SELECT * FROM saved_outfits ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedOutfitEntity>>

    @Query("SELECT * FROM saved_outfits WHERE id = :id")
    suspend fun byId(id: Long): SavedOutfitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(o: SavedOutfitEntity): Long

    @Update
    suspend fun update(o: SavedOutfitEntity)

    @Delete
    suspend fun delete(o: SavedOutfitEntity)

    @Query("DELETE FROM saved_outfits")
    suspend fun clear()
}

@Dao
interface WearLogDao {
    @Query("SELECT * FROM wear_log ORDER BY wornAt DESC")
    fun observeAll(): Flow<List<WearLogEntity>>

    @Insert
    suspend fun insert(w: WearLogEntity): Long

    @Query("DELETE FROM wear_log")
    suspend fun clear()
}

@Database(
    entities = [GarmentEntity::class, SavedOutfitEntity::class, WearLogEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class Cap0Database : RoomDatabase() {
    abstract fun garments(): GarmentDao
    abstract fun outfits(): OutfitDao
    abstract fun wearLog(): WearLogDao

    companion object {
        fun build(context: Context): Cap0Database =
            Room.databaseBuilder(context, Cap0Database::class.java, "cap0.db")
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
