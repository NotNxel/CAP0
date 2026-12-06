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

enum class FocusTarget { BODY, HEAD, WRIST, WAIST, FEET, PORTRAIT, EDITOR_BODY }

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
    /** legacy (pre-0.2) girth slider, kept so old saves decode */
    val build: Float = 0.5f,
    val shoulders: Float = 0.5f,
    /** legacy finish index; superseded by [mannequin] + [skinArgb] */
    val skinTone: Int = -1,
    val weightKg: Float = 74f,
    val muscle: Float = 0.5f,
    val armLength: Float = 0.5f,
    val armSize: Float = 0.5f,
    val headSize: Float = 0.5f,
    /** true = smooth theme-finish mannequin; false = your skin, eyes and hair */
    val mannequin: Boolean = false,
    val skinArgb: Long = 0xFFC29A82,
    val eyeArgb: Long = 0xFF5A3A22,
    val hairArgb: Long = 0xFF2B2019,
    /** 0 = same as hair */
    val beardArgb: Long = 0L,
    val hairStyle: String = "crop",
    val beardStyle: String = "none",
    val moustacheStyle: String = "none",
    val browThickness: Float = 0.5f,
    /** face-shape morphs (jaw, chin, faceLength, cheeks, noseWidth, noseSize, lips, eyeSize, earSize) in -1..1 */
    val face: Map<String, Float> = emptyMap(),
) {
    val beardColor: Long get() = if (beardArgb == 0L) hairArgb else beardArgb
    fun faceValue(key: String) = face[key] ?: 0f
    val bmi: Float get() = weightKg / ((heightCm / 100f) * (heightCm / 100f))

    companion object {
        /** legacy mannequin finishes (pre-0.2 saves) */
        val skinTones = listOf(
            0xFFF1D3BC, 0xFFDDB592, 0xFFC99A74, 0xFFA87452, 0xFF7E5236, 0xFF4F3121, 0xFFB9B6B0, 0xFF2A2A2E,
        )
        val skinNames = listOf("PORCELAIN", "SAND", "HONEY", "CARAMEL", "CHESTNUT", "ESPRESSO", "GALLERY GREY", "OBSIDIAN")

        val SKIN_PALETTE = listOf(
            0xFFF6DCC8, 0xFFF1D0B5, 0xFFE8C2A8, 0xFFEBC4A5, 0xFFE3B48F, 0xFFD9A57F, 0xFFD4A285, 0xFFCF9A73,
            0xFFC68C64, 0xFFB78A64, 0xFFBB7E58, 0xFFAE7250, 0xFFA06446, 0xFF92583D, 0xFF844C34, 0xFF76412C,
            0xFF673726, 0xFF5A2F21, 0xFF4C281C, 0xFF3F2118,
        )
        val EYE_PALETTE = listOf(
            "Dark brown" to 0xFF3B2416, "Brown" to 0xFF5A3A22, "Amber" to 0xFF8A5A2B, "Hazel" to 0xFF7D6A3A,
            "Green" to 0xFF4F6B3C, "Grey green" to 0xFF6E7C6A, "Blue" to 0xFF4E7096, "Light blue" to 0xFF7FA3C6,
            "Grey" to 0xFF7E8A94, "Black" to 0xFF1A1412,
        )
        val HAIR_PALETTE = listOf(
            "Jet black" to 0xFF141110, "Soft black" to 0xFF221B17, "Dark brown" to 0xFF3A2A20, "Brown" to 0xFF5A3F2B,
            "Chestnut" to 0xFF6E4127, "Light brown" to 0xFF8A6544, "Dark blonde" to 0xFFA6844F, "Blonde" to 0xFFD1B27A,
            "Platinum" to 0xFFE8DCC2, "Auburn" to 0xFF7E3A22, "Copper" to 0xFFA54F2A, "Grey" to 0xFF8E8C88,
            "White" to 0xFFDCDAD6, "Blue" to 0xFF2E4B8F, "Pink" to 0xFFC2447A, "Green" to 0xFF3E7A5A,
        )
        val HAIR_NAMES = mapOf(
            "bald" to "Bald", "buzz" to "Buzz cut", "crop" to "Crop", "fringe" to "Textured fringe", "quiff" to "Quiff",
            "side_part" to "Side part", "slick_back" to "Slick back", "curly" to "Short curls", "afro" to "Afro",
            "straight_medium" to "Straight medium", "wavy_medium" to "Wavy medium", "curly_medium" to "Curly medium",
            "long" to "Long", "man_bun" to "Man bun",
        )
        val BEARD_NAMES = mapOf(
            "none" to "Clean shaven", "light_stubble" to "Light stubble", "stubble" to "Stubble", "goatee" to "Goatee",
            "chin_strap" to "Chin strap", "short_beard" to "Short beard", "circle_beard" to "Circle beard", "full_beard" to "Full beard",
        )
        val MOUSTACHE_NAMES = mapOf(
            "none" to "None", "light" to "Light", "pencil" to "Pencil", "chevron" to "Chevron",
            "horseshoe" to "Horseshoe", "handlebar" to "Handlebar", "walrus" to "Walrus",
        )
        val FACE_SLIDERS = listOf(
            "faceLength" to "Face length", "jaw" to "Jaw width", "chin" to "Chin", "cheeks" to "Cheeks",
            "noseWidth" to "Nose width", "noseSize" to "Nose size", "lips" to "Lips", "eyeSize" to "Eye size", "earSize" to "Ears",
        )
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
