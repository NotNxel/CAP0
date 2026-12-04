package com.cap0.studio.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.FabricPattern
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.GarmentStatus
import com.cap0.studio.data.model.ItemSource
import com.cap0.studio.data.model.OutfitSlotRef
import com.cap0.studio.data.model.Silhouette

@Entity(
    tableName = "garments",
    indices = [Index("source"), Index("status")],
)
data class GarmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String = "",
    val category: Category,
    val source: ItemSource = ItemSource.OWNED,
    val status: GarmentStatus = GarmentStatus.READY,
    /** transparent PNG cut-outs (ML Kit subject segmentation) */
    val frontPath: String? = null,
    val backPath: String? = null,
    val primaryHex: String,
    val secondaryHex: String? = null,
    val accentHex: String? = null,
    val pattern: FabricPattern = FabricPattern.SOLID,
    val silhouette: Silhouette = Silhouette.REGULAR,
    val priceInr: Int? = null,
    val productUrl: String? = null,
    val store: String? = null,
    val wearCount: Int = 0,
    val wearsSinceLastWash: Int = 0,
    val washThreshold: Int = category.washThreshold,
    val lastWornAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val washStartedAt: Long? = null,
    val retiredAt: Long? = null,
    val purchasedAt: Long? = null,
    val uvFrontScale: Float = 1f,
    val uvFrontX: Float = 0f,
    val uvFrontY: Float = 0f,
    val uvBackScale: Float = 1f,
    val uvBackX: Float = 0f,
    val uvBackY: Float = 0f,
    val isSample: Boolean = false,
    val notes: String = "",
) {
    val isOwned get() = source == ItemSource.OWNED
    val isWishlist get() = source == ItemSource.WISHLIST
    val inWash get() = status == GarmentStatus.IN_WASH
    val isRetired get() = status == GarmentStatus.RETIRED
    val isWearable get() = status == GarmentStatus.READY
    val dueForWash get() = washThreshold > 0 && wearsSinceLastWash >= washThreshold && status == GarmentStatus.READY
    val textureKey: String
        get() = "$id:${frontPath.orEmpty()}:${backPath.orEmpty()}:$primaryHex:${secondaryHex.orEmpty()}:$pattern:" +
            "$uvFrontScale:$uvFrontX:$uvFrontY:$uvBackScale:$uvBackX:$uvBackY"
}

@Entity(tableName = "saved_outfits")
data class SavedOutfitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val occasion: String = "",
    val weatherTag: String = "",
    val synergyScore: Int = 0,
    /** Slot IDs are kept loosely (no FK) so deleted / retired garments degrade gracefully. */
    val slots: List<OutfitSlotRef> = emptyList(),
    val fit: FitState = FitState(),
    val cameraPreset: CameraPreset = CameraPreset.HERO,
    val cameraAzimuth: Float = 35f,
    val renderPath: String? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val timesWorn: Int = 0,
    val lastWornAt: Long? = null,
)

@Entity(tableName = "wear_log", indices = [Index("wornAt")])
data class WearLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outfitId: Long? = null,
    val garmentIds: List<Long>,
    val wornAt: Long = System.currentTimeMillis(),
)
