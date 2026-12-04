package com.cap0.studio.domain

import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.db.SavedOutfitEntity
import com.cap0.studio.data.model.OutfitSlotRef

enum class PieceState { READY, IN_WASH, WISHLIST, RETIRED, REMOVED }

data class ResolvedPiece(val ref: OutfitSlotRef, val garment: GarmentEntity?, val state: PieceState)

data class ResolvedOutfit(val outfit: SavedOutfitEntity, val pieces: List<ResolvedPiece>) {
    val inWash get() = pieces.count { it.state == PieceState.IN_WASH }
    val retired get() = pieces.count { it.state == PieceState.RETIRED }
    val removed get() = pieces.count { it.state == PieceState.REMOVED }
    val wishlistTotal get() = pieces.filter { it.state == PieceState.WISHLIST }.sumOf { it.garment?.priceInr ?: 0 }
    val wishlistCount get() = pieces.count { it.state == PieceState.WISHLIST }
    val wearable get() = pieces.all { it.state == PieceState.READY }
}

/**
 * Saved fits keep loose garment ids + snapshots, so deleted or retired pieces degrade to a
 * "REMOVED PIECE" / "ITEM RETIRED" tag instead of breaking the lookbook.
 */
object OutfitResolver {
    fun resolve(o: SavedOutfitEntity, byId: Map<Long, GarmentEntity>): ResolvedOutfit =
        ResolvedOutfit(o, o.slots.map { ref ->
            val g = byId[ref.garmentId]
            val state = when {
                g == null -> PieceState.REMOVED
                g.isRetired -> PieceState.RETIRED
                g.isWishlist -> PieceState.WISHLIST
                g.inWash -> PieceState.IN_WASH
                else -> PieceState.READY
            }
            ResolvedPiece(ref, g, state)
        })
}
