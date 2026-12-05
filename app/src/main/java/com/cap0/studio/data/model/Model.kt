package com.cap0.studio.data.model

import kotlinx.serialization.Serializable

/** Body sockets / layers on the avatar. */
@Serializable
enum class Slot(val label: String, val isAccessory: Boolean) {
    OUTER("OUTER", false),
    TOP("TOP", false),
    BOTTOM("BOTTOM", false),
    FOOTWEAR("FOOTWEAR", false),
    HEAD("HEAD", true),
    EYES("EYES", true),
    NECK("NECK", true),
    WRIST("WRIST", true),
    WAIST("WAIST", true);

    companion object {
        val garmentLayers = listOf(OUTER, TOP, BOTTOM, FOOTWEAR)
        val accessorySockets = listOf(HEAD, EYES, NECK, WRIST, WAIST)
    }
}

enum class CategoryGroup { TOPS, OUTERWEAR, BOTTOMS, FOOTWEAR, ACCESSORIES }

@Serializable
enum class Category(
    val label: String,
    val slot: Slot,
    val group: CategoryGroup,
    /** wears before CAP0 flags the piece as DUE FOR WASH (0 = never) */
    val washThreshold: Int,
    /** 0 = loungewear, 1 = black tie */
    val formality: Float,
    /** warmth contribution, 0..1 */
    val warmth: Float,
    val twoAngleScan: Boolean,
) {
    TEE("TEE", Slot.TOP, CategoryGroup.TOPS, 2, 0.20f, 0.15f, true),
    SHIRT("SHIRT", Slot.TOP, CategoryGroup.TOPS, 2, 0.70f, 0.30f, true),
    KNIT("KNIT", Slot.TOP, CategoryGroup.TOPS, 3, 0.60f, 0.65f, true),
    HOODIE("HOODIE", Slot.TOP, CategoryGroup.TOPS, 3, 0.15f, 0.60f, true),
    CREWNECK("CREWNECK", Slot.TOP, CategoryGroup.TOPS, 3, 0.25f, 0.55f, true),
    JACKET("JACKET", Slot.OUTER, CategoryGroup.OUTERWEAR, 8, 0.50f, 0.70f, true),
    OVERSHIRT("OVERSHIRT", Slot.OUTER, CategoryGroup.OUTERWEAR, 4, 0.45f, 0.45f, true),
    COAT("COAT", Slot.OUTER, CategoryGroup.OUTERWEAR, 10, 0.80f, 0.90f, true),
    JEANS("JEANS", Slot.BOTTOM, CategoryGroup.BOTTOMS, 6, 0.40f, 0.40f, true),
    PANTS("TROUSERS", Slot.BOTTOM, CategoryGroup.BOTTOMS, 4, 0.70f, 0.35f, true),
    CARGOS("CARGOS", Slot.BOTTOM, CategoryGroup.BOTTOMS, 4, 0.25f, 0.40f, true),
    SHORTS("SHORTS", Slot.BOTTOM, CategoryGroup.BOTTOMS, 2, 0.10f, 0.05f, true),
    SNEAKERS("SNEAKERS", Slot.FOOTWEAR, CategoryGroup.FOOTWEAR, 0, 0.30f, 0.20f, false),
    BOOTS("BOOTS", Slot.FOOTWEAR, CategoryGroup.FOOTWEAR, 0, 0.65f, 0.50f, false),
    CAP("CAP", Slot.HEAD, CategoryGroup.ACCESSORIES, 0, 0.10f, 0.05f, false),
    BEANIE("BEANIE", Slot.HEAD, CategoryGroup.ACCESSORIES, 0, 0.15f, 0.30f, false),
    SUNGLASSES("SUNGLASSES", Slot.EYES, CategoryGroup.ACCESSORIES, 0, 0.40f, 0.0f, false),
    CHAIN("CHAIN", Slot.NECK, CategoryGroup.ACCESSORIES, 0, 0.35f, 0.0f, false),
    PENDANT("PENDANT", Slot.NECK, CategoryGroup.ACCESSORIES, 0, 0.45f, 0.0f, false),
    WATCH("WATCH", Slot.WRIST, CategoryGroup.ACCESSORIES, 0, 0.65f, 0.0f, false),
    BRACELET("BRACELET", Slot.WRIST, CategoryGroup.ACCESSORIES, 0, 0.40f, 0.0f, false),
    BELT("BELT", Slot.WAIST, CategoryGroup.ACCESSORIES, 0, 0.60f, 0.0f, false),
    BAG("CROSSBODY", Slot.WAIST, CategoryGroup.ACCESSORIES, 0, 0.30f, 0.0f, false);

    val isMetalHardware: Boolean
        get() = this == CHAIN || this == PENDANT || this == WATCH || this == BRACELET

    companion object {
        fun forSlot(slot: Slot) = entries.filter { it.slot == slot }
    }
}

enum class ItemSource { OWNED, WISHLIST }

/** App-wide visual style, switchable in Settings. */
enum class StyleId(val label: String, val tagline: String, val isDark: Boolean) {
    MONO("MONO GALLERY", "Black, white and grey. Nothing else.", true),
    GLASS("LIQUID GLASS", "Frosted panels with a lilac glow.", true),
    ATELIER("ATELIER", "Warm bone, serif type, walnut finish.", false);

    companion object {
        fun parse(v: String?) = entries.firstOrNull { it.name.equals(v, ignoreCase = true) } ?: MONO
    }
}

enum class GarmentStatus { READY, IN_WASH, RETIRED }

enum class FabricPattern { SOLID, STRIPE, DENIM, CHECK, KNIT, GRAPHIC, TWILL, LEATHER, MELANGE, PHOTO }

enum class Silhouette { SLIM, REGULAR, RELAXED }

@Serializable
enum class FitType(val label: String, val scale: Float) {
    SLIM("SLIM", 0.975f), REGULAR("REGULAR", 1.0f), OVERSIZED("OVERSIZED", 1.085f)
}

enum class CameraPreset(val label: String, val telemetry: String) {
    FRONT("FRONT", "0°"),
    BACK("BACK", "180°"),
    HERO("3/4 HERO", "35°"),
    ACCESSORY("ACC ZOOM", "ZOOM"),
}

enum class FocusTarget { BODY, HEAD, WRIST, WAIST, FEET }

@Serializable
data class FitState(
    val tucked: Boolean = false,
    val fitType: FitType = FitType.REGULAR,
    val zipped: Boolean = false,
    val cuffed: Boolean = false,
)

@Serializable
data class BodyProfile(
    val heightCm: Float = 178f,
    val build: Float = 0.5f,
    val shoulders: Float = 0.5f,
    /** index into [skinTones]; -1 = follow the active theme's mannequin finish */
    val skinTone: Int = -1,
) {
    companion object {
        /** Mannequin finishes rather than "realistic" skin: an atelier palette. */
        val skinTones = listOf(
            0xFFF1D3BC, 0xFFDDB592, 0xFFC99A74, 0xFFA87452, 0xFF7E5236, 0xFF4F3121, 0xFFB9B6B0, 0xFF2A2A2E,
        )
        val skinNames = listOf("PORCELAIN", "SAND", "HONEY", "CARAMEL", "CHESTNUT", "ESPRESSO", "GALLERY GREY", "OBSIDIAN")
    }
}

@Serializable
data class OutfitSlotRef(
    val slot: Slot,
    val garmentId: Long,
    val nameSnapshot: String,
    val hexSnapshot: String,
    val categorySnapshot: Category,
)
