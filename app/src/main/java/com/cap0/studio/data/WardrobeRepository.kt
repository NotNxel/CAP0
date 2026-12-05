package com.cap0.studio.data

import kotlinx.coroutines.flow.first

import com.cap0.studio.data.model.Slot

import com.cap0.studio.data.model.FitType

import com.cap0.studio.data.model.Category

import androidx.room.withTransaction
import com.cap0.studio.data.db.Cap0Database
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.db.SavedOutfitEntity
import com.cap0.studio.data.db.SeedData
import com.cap0.studio.data.db.WearLogEntity
import com.cap0.studio.data.model.GarmentStatus
import com.cap0.studio.data.model.ItemSource
import kotlinx.coroutines.flow.Flow

class WardrobeRepository(
    private val db: Cap0Database,
    private val images: ImageStore,
    private val settings: SettingsStore,
) {
    val garments: Flow<List<GarmentEntity>> = db.garments().observeAll()
    val outfits: Flow<List<SavedOutfitEntity>> = db.outfits().observeAll()
    val wearLog: Flow<List<WearLogEntity>> = db.wearLog().observeAll()

    suspend fun ensureSeeded() {
        val s = settings.current()
        if (!s.seeded && db.garments().count() == 0) {
            SeedData.seed(db)
        }
        if (!s.seeded) settings.setSeeded(true)
        if (!s.seededV011) {
            // v0.1.1: every closet gets the new crewnecks, and the mannequin starts in the ash one
            val crew = db.garments().all().firstOrNull { it.category == Category.CREWNECK && it.isOwned }?.id ?: SeedData.seedCrewnecks(db)
            val base = s.equipped.ifEmpty {
                outfits.first().minByOrNull { it.createdAt }?.slots?.associate { it.slot to it.garmentId } ?: emptyMap()
            }
            settings.setEquipped(base - Slot.OUTER + (Slot.TOP to crew), s.fit.copy(fitType = FitType.OVERSIZED, tucked = false))
            settings.setSeededV011(true)
        }
    }

    suspend fun resetDemo() {
        val all = db.garments().all()
        images.delete(*all.flatMap { listOf(it.frontPath, it.backPath) }.toTypedArray())
        db.withTransaction {
            db.garments().clear(); db.outfits().clear(); db.wearLog().clear()
            SeedData.seed(db)
        }
    }

    suspend fun garment(id: Long) = db.garments().byId(id)
    suspend fun all() = db.garments().all()

    suspend fun add(g: GarmentEntity): Long = db.garments().insert(g)
    suspend fun update(g: GarmentEntity) = db.garments().update(g)

    suspend fun toggleWash(id: Long): GarmentEntity? {
        val g = db.garments().byId(id) ?: return null
        val next = if (g.inWash) g.copy(status = GarmentStatus.READY, wearsSinceLastWash = 0, washStartedAt = null)
        else g.copy(status = GarmentStatus.IN_WASH, washStartedAt = System.currentTimeMillis())
        db.garments().update(next)
        return next
    }

    suspend fun sendToWash(ids: List<Long>) {
        val now = System.currentTimeMillis()
        db.garments().updateAll(db.garments().byIds(ids).filter { it.status == GarmentStatus.READY }
            .map { it.copy(status = GarmentStatus.IN_WASH, washStartedAt = now) })
    }

    /** WASH COMPLETE // RETURN ALL TO CLOSET */
    suspend fun washComplete(): Int {
        val inWash = db.garments().all().filter { it.inWash }
        db.garments().updateAll(inWash.map { it.copy(status = GarmentStatus.READY, wearsSinceLastWash = 0, washStartedAt = null) })
        return inWash.size
    }

    suspend fun retire(ids: List<Long>) {
        val now = System.currentTimeMillis()
        db.garments().updateAll(db.garments().byIds(ids).map { it.copy(status = GarmentStatus.RETIRED, retiredAt = now) })
    }

    suspend fun restore(ids: List<Long>) {
        db.garments().updateAll(db.garments().byIds(ids).map { it.copy(status = GarmentStatus.READY, retiredAt = null) })
    }

    /** Removes rows now; returns the snapshot so the caller can UNDO before files are purged. */
    suspend fun deleteRows(ids: List<Long>): List<GarmentEntity> {
        val rows = db.garments().byIds(ids)
        db.garments().deleteIds(ids)
        return rows
    }

    suspend fun undoDelete(rows: List<GarmentEntity>) {
        db.garments().insertAll(rows)
    }

    suspend fun purgeFiles(rows: List<GarmentEntity>) {
        images.delete(*rows.flatMap { listOf(it.frontPath, it.backPath) }.toTypedArray())
    }

    suspend fun markPurchased(id: Long) {
        val g = db.garments().byId(id) ?: return
        db.garments().update(g.copy(source = ItemSource.OWNED, status = GarmentStatus.READY, purchasedAt = System.currentTimeMillis()))
    }

    /** LOG TODAY'S FIT: bumps wear + wash counters for every READY piece. Returns pieces now due for wash. */
    suspend fun logWear(garmentIds: List<Long>, outfitId: Long?): List<GarmentEntity> {
        val now = System.currentTimeMillis()
        val pieces = db.garments().byIds(garmentIds).filter { it.isOwned && it.status == GarmentStatus.READY }
        val updated = pieces.map { it.copy(wearCount = it.wearCount + 1, wearsSinceLastWash = it.wearsSinceLastWash + 1, lastWornAt = now) }
        db.withTransaction {
            db.garments().updateAll(updated)
            db.wearLog().insert(WearLogEntity(outfitId = outfitId, garmentIds = pieces.map { it.id }, wornAt = now))
            if (outfitId != null) {
                db.outfits().byId(outfitId)?.let { db.outfits().update(it.copy(timesWorn = it.timesWorn + 1, lastWornAt = now)) }
            }
        }
        return updated.filter { it.dueForWash }
    }

    suspend fun saveOutfit(o: SavedOutfitEntity): Long = db.outfits().insert(o)
    suspend fun updateOutfit(o: SavedOutfitEntity) = db.outfits().update(o)
    suspend fun deleteOutfit(o: SavedOutfitEntity) {
        db.outfits().delete(o)
        images.delete(o.renderPath)
    }
    suspend fun outfit(id: Long) = db.outfits().byId(id)
}
