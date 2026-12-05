package com.cap0.studio.data.db

import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.FabricPattern
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.GarmentStatus
import com.cap0.studio.data.model.ItemSource
import com.cap0.studio.data.model.OutfitSlotRef
import com.cap0.studio.data.model.Silhouette

/** First-launch closet so every screen has something real to show. */
object SeedData {
    private const val DAY = 24L * 60 * 60 * 1000

    /** v0.1.1: crewneck pullovers (oversized, no hood). Returns the id of the ash crew. */
    suspend fun seedCrewnecks(db: Cap0Database): Long {
        val now = System.currentTimeMillis()
        fun crew(name: String, brand: String, hex: String, pattern: FabricPattern, wears: Int, lastDays: Int) = GarmentEntity(
            name = name, brand = brand, category = Category.CREWNECK, source = ItemSource.OWNED, status = GarmentStatus.READY,
            primaryHex = hex, pattern = pattern, silhouette = Silhouette.RELAXED, wearCount = wears, wearsSinceLastWash = 1,
            lastWornAt = now - lastDays * DAY, createdAt = now - 40 * DAY, isSample = true,
        )
        val ash = db.garments().insert(crew("Ash Oversized Crewneck", "CAP0 Essentials", "#8F8D89", FabricPattern.MELANGE, 9, 3))
        db.garments().insert(crew("Washed Olive Crewneck", "Snitch", "#5D6A4C", FabricPattern.SOLID, 4, 12))
        db.garments().insert(crew("Bone Brushed Crewneck", "Uniqlo U", "#E7E1D4", FabricPattern.SOLID, 2, 20))
        db.garments().insert(
            GarmentEntity(
                name = "Men Lilac Oversized Sweatshirt", brand = "H&M", category = Category.CREWNECK, source = ItemSource.WISHLIST,
                primaryHex = "#8B86B8", pattern = FabricPattern.SOLID, priceInr = 1499, productUrl = "https://www.myntra.com/sweatshirts",
                store = "MYNTRA", silhouette = Silhouette.RELAXED, createdAt = now - 2 * DAY, isSample = true,
            ),
        )
        return ash
    }

    suspend fun seed(db: Cap0Database) {
        seedCrewnecks(db)
        val now = System.currentTimeMillis()
        fun owned(
            name: String, brand: String, cat: Category, hex: String, pattern: FabricPattern = FabricPattern.SOLID,
            secondary: String? = null, accent: String? = null, sil: Silhouette = Silhouette.REGULAR,
            wears: Int = 0, sinceWash: Int = 0, lastWornDaysAgo: Int? = null, status: GarmentStatus = GarmentStatus.READY,
            createdDaysAgo: Int = 200,
        ) = GarmentEntity(
            name = name, brand = brand, category = cat, source = ItemSource.OWNED, status = status,
            primaryHex = hex, secondaryHex = secondary, accentHex = accent, pattern = pattern, silhouette = sil,
            wearCount = wears, wearsSinceLastWash = sinceWash,
            lastWornAt = lastWornDaysAgo?.let { now - it * DAY },
            createdAt = now - createdDaysAgo * DAY,
            washStartedAt = if (status == GarmentStatus.IN_WASH) now - DAY else null,
            isSample = true,
        )

        val tee = owned("Obsidian Heavyweight Tee", "CAP0 Essentials", Category.TEE, "#141417", sil = Silhouette.RELAXED, wears = 41, sinceWash = 1, lastWornDaysAgo = 2)
        val boneTee = owned("Bone Boxy Tee", "Uniqlo U", Category.TEE, "#E9E3D6", sil = Silhouette.RELAXED, wears = 28, sinceWash = 2, lastWornDaysAgo = 1, status = GarmentStatus.IN_WASH)
        val graphic = owned("Studio Graphic Tee", "CAP0 Lab", Category.TEE, "#2A2C31", FabricPattern.GRAPHIC, secondary = "#F4F4F6", accent = "#FF3B1D", wears = 17, sinceWash = 0, lastWornDaysAgo = 6)
        val oxford = owned("Sky Oxford Shirt", "Bombay Shirt Co.", Category.SHIRT, "#A9C3E2", FabricPattern.STRIPE, secondary = "#F2F5FA", wears = 22, sinceWash = 1, lastWornDaysAgo = 4)
        val knit = owned("Olive Merino Crew", "Muji", Category.KNIT, "#5B6248", FabricPattern.KNIT, wears = 6, sinceWash = 0, lastWornDaysAgo = 131)
        val denimJacket = owned("Selvedge Denim Jacket", "Levi's", Category.JACKET, "#2D4868", FabricPattern.DENIM, secondary = "#C9A66B", wears = 19, sinceWash = 2, lastWornDaysAgo = 9)
        val bomber = owned("Black Nylon Bomber", "Alpha Industries", Category.JACKET, "#17181B", FabricPattern.TWILL, accent = "#FF3B1D", sil = Silhouette.RELAXED, wears = 33, sinceWash = 3, lastWornDaysAgo = 3)
        val rawDenim = owned("Raw Indigo Jeans", "Levi's", Category.JEANS, "#22314A", FabricPattern.DENIM, secondary = "#C9A66B", sil = Silhouette.SLIM, wears = 58, sinceWash = 3, lastWornDaysAgo = 2)
        val stone = owned("Stone Pleated Trousers", "COS", Category.PANTS, "#C8BBA2", FabricPattern.TWILL, sil = Silhouette.RELAXED, wears = 14, sinceWash = 4, lastWornDaysAgo = 1, status = GarmentStatus.IN_WASH)
        val cargo = owned("Charcoal Cargo Pants", "Snitch", Category.CARGOS, "#3A3B40", FabricPattern.TWILL, sil = Silhouette.RELAXED, wears = 25, sinceWash = 2, lastWornDaysAgo = 5)
        val shorts = owned("Navy Linen Shorts", "H&M", Category.SHORTS, "#2D3A55", FabricPattern.MELANGE, wears = 4, sinceWash = 0, lastWornDaysAgo = 104)
        val runners = owned("Volt Trail Runners", "Nike", Category.SNEAKERS, "#ECECEA", secondary = "#F7F7F5", accent = "#E2FF00", wears = 70, lastWornDaysAgo = 2)
        val chelsea = owned("Black Chelsea Boots", "Clarks", Category.BOOTS, "#141414", FabricPattern.LEATHER, secondary = "#1E1E1E", wears = 21, lastWornDaysAgo = 9)
        val watch = owned("Steel Field Watch", "Hamilton", Category.WATCH, "#C3C7CC", secondary = "#1C2430", wears = 88, lastWornDaysAgo = 1)
        val cap = owned("Black Six-Panel Cap", "New Era", Category.CAP, "#1A1A1D", wears = 12, lastWornDaysAgo = 15)
        val chain = owned("Silver Rope Chain", "Salty", Category.CHAIN, "#D7DADF", wears = 40, lastWornDaysAgo = 3)
        val belt = owned("Black Leather Belt", "Tommy Hilfiger", Category.BELT, "#1B1714", FabricPattern.LEATHER, wears = 30, lastWornDaysAgo = 4)
        val shades = owned("Tortoise Wayfarers", "Ray-Ban", Category.SUNGLASSES, "#5A3A22", secondary = "#111111", wears = 9, lastWornDaysAgo = 20)

        fun wish(name: String, brand: String, cat: Category, hex: String, price: Int, url: String, pattern: FabricPattern = FabricPattern.SOLID, secondary: String? = null, sil: Silhouette = Silhouette.REGULAR) =
            GarmentEntity(
                name = name, brand = brand, category = cat, source = ItemSource.WISHLIST, primaryHex = hex,
                secondaryHex = secondary, pattern = pattern, priceInr = price, productUrl = url, store = "MYNTRA",
                silhouette = sil, createdAt = now - 3 * DAY, isSample = true,
            )

        val overshirt = wish("Men Relaxed Fit Overshirt", "Mango", Category.OVERSHIRT, "#6B6A4E", 3990,
            "https://www.myntra.com/shirts/mango/mango-men-relaxed-fit-overshirt/31170512/buy", FabricPattern.TWILL, sil = Silhouette.RELAXED)
        val levis501 = wish("Men 501 Original Straight Fit Jeans", "Levis", Category.JEANS, "#7E9BB8", 4299,
            "https://www.myntra.com/jeans/levis/levis-men-501-original-straight-fit-jeans/29845017/buy", FabricPattern.DENIM, secondary = "#D9B77A")
        val af1 = wish("Men Air Force 1 '07 Sneakers", "Nike", Category.SNEAKERS, "#F5F5F2", 7495,
            "https://www.myntra.com/casual-shoes/nike/nike-men-air-force-1-07-sneakers/11530120/buy", secondary = "#FFFFFF")
        val casio = wish("Vintage A168 Digital Watch", "CASIO", Category.WATCH, "#D4B36A", 4795,
            "https://www.myntra.com/watches/casio/casio-vintage-a168-gold-digital-watch/24517756/buy", secondary = "#1E1F1C")
        val hoodie = wish("Relaxed Fit Cotton Hoodie", "H&M", Category.HOODIE, "#9C9EA2", 1999,
            "https://www.myntra.com/sweatshirts/hm/hm-men-relaxed-fit-cotton-hoodie/26718234/buy", FabricPattern.MELANGE, sil = Silhouette.RELAXED)

        val all = listOf(tee, boneTee, graphic, oxford, knit, denimJacket, bomber, rawDenim, stone, cargo, shorts,
            runners, chelsea, watch, cap, chain, belt, shades, overshirt, levis501, af1, casio, hoodie)
        val ids = db.garments().insertAll(all)
        val byName = all.zip(ids).associate { (g, id) -> g.name to g.copy(id = id) }

        fun ref(g: GarmentEntity): OutfitSlotRef {
            val e = byName.getValue(g.name)
            return OutfitSlotRef(e.category.slot, e.id, e.name, e.primaryHex, e.category)
        }

        db.outfits().insert(
            SavedOutfitEntity(
                name = "BENGALURU NIGHT OUT // 01", occasion = "LATE DINNER", weatherTag = "19°C // CLEAR", synergyScore = 92,
                slots = listOf(ref(bomber), ref(tee), ref(rawDenim), ref(chelsea), ref(chain), ref(watch)),
                fit = FitState(tucked = false, fitType = FitType.REGULAR, zipped = false, cuffed = true),
                cameraPreset = CameraPreset.HERO, cameraAzimuth = 35f, createdAt = now - 6 * DAY, timesWorn = 3, lastWornAt = now - 10 * DAY,
            ),
        )
        db.outfits().insert(
            SavedOutfitEntity(
                name = "MINIMAL GALLERY // 02", occasion = "GALLERY", weatherTag = "26°C // SUNNY", synergyScore = 88,
                slots = listOf(ref(boneTee), ref(stone), ref(runners), ref(shades)),
                fit = FitState(tucked = true, fitType = FitType.OVERSIZED),
                cameraPreset = CameraPreset.FRONT, cameraAzimuth = 0f, createdAt = now - 4 * DAY, timesWorn = 1, lastWornAt = now - 1 * DAY,
            ),
        )
        db.outfits().insert(
            SavedOutfitEntity(
                name = "MONSOON OFFICE // 03", occasion = "OFFICE", weatherTag = "23°C // RAIN", synergyScore = 85,
                slots = listOf(ref(overshirt), ref(oxford), ref(cargo), ref(runners), ref(watch), ref(belt)),
                fit = FitState(tucked = true, fitType = FitType.REGULAR, zipped = false),
                cameraPreset = CameraPreset.HERO, cameraAzimuth = -30f, createdAt = now - 2 * DAY,
            ),
        )
        db.wearLog().insert(WearLogEntity(garmentIds = listOf(ref(tee).garmentId, ref(rawDenim).garmentId, ref(runners).garmentId), wornAt = now - 2 * DAY))
        db.wearLog().insert(WearLogEntity(garmentIds = listOf(ref(boneTee).garmentId, ref(stone).garmentId, ref(runners).garmentId), wornAt = now - 1 * DAY))
    }
}
