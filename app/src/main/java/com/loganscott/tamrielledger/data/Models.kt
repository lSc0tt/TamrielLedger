package com.loganscott.tamrielledger.data

import kotlinx.serialization.Serializable

/**
 * In-game item quality. Drives the coloured frame around each icon, like the ESO inventory.
 * The ordinal matches Tamriel Trade Centre's quality index (0 = Normal … 4 = Legendary).
 */
enum class Quality(val label: String) {
    NORMAL("Normal"), FINE("Fine"), SUPERIOR("Superior"), EPIC("Epic"), LEGENDARY("Legendary");

    companion object {
        fun parse(s: String?): Quality = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: NORMAL
        fun fromIndex(i: Int): Quality = entries.getOrElse(i) { NORMAL }
    }
}

/** Gear traits, indexed the way Tamriel Trade Centre numbers them. */
object Traits {
    private val NAMES = listOf(
        "Powered", "Charged", "Precise", "Infused", "Defending", "Training", "Sharpened", "Decisive",
        "Sturdy", "Impenetrable", "Reinforced", "Well-Fitted", "Invigorating", "Divines", "Nirnhoned",
        "Intricate", "Ornate", "Arcane", "Healthy", "Robust", "Special", "Bloodthirsty", "Harmony",
        "Protective", "Swift", "Triune", "Aggressive", "Augmented", "Bolstered", "Focused", "Prolific",
        "Quickened", "Shattering", "Soothing", "Vigorous",
    )
    fun name(index: Int): String = NAMES.getOrElse(index) { "Trait $index" }
}

/** Anything with a price: a crafting material, or one quality+trait of a gear piece. */
sealed interface Tradeable {
    /** Key into the price book, ledger and character inventories. */
    val key: String
    val title: String
    val subtitle: String
    /** Asset file name (without .png) under assets/icons, or null when no icon exists. */
    val icon: String?
    val quality: Quality
    val ttcId: Int?
}

/** A tradeable crafting material from the bundled catalog. */
data class Resource(
    val id: String,
    val name: String,
    val category: String,
    override val ttcId: Int?,
    override val quality: Quality,
    val seedPrice: Double?,
    override val icon: String?,
) : Tradeable {
    override val key: String get() = id
    override val title: String get() = name
    override val subtitle: String get() = category
}

/** One piece of set gear, e.g. "Dagger of the Order's Wrath". Its price depends on quality and trait. */
data class GearPiece(
    val id: String,
    val name: String,
    val set: String,
    val type: String,
    /** Weapons, Armor or Jewelry. */
    val slot: String,
    val ttcId: Int,
    val icon: String,
    /** Bundled starting prices, "quality|trait" → gold. */
    val seedPrices: Map<String, Double>,
) {
    fun variant(quality: Int, trait: Int) = GearVariant(this, quality, trait)
}

/** A gear piece at a specific quality and trait — the thing that actually has a price. */
data class GearVariant(val piece: GearPiece, val qualityIndex: Int, val trait: Int) : Tradeable {
    override val key: String get() = "$PREFIX${piece.id}|$qualityIndex|$trait"
    override val title: String get() = piece.name
    override val subtitle: String get() = "${quality.label} · ${Traits.name(trait)}"
    override val icon: String get() = piece.icon
    override val quality: Quality get() = Quality.fromIndex(qualityIndex)
    override val ttcId: Int get() = piece.ttcId

    companion object {
        const val PREFIX = "g|"
        fun isGearKey(key: String) = key.startsWith(PREFIX)
        fun key(gearId: String, qualityTrait: String) = "$PREFIX$gearId|$qualityTrait"
    }
}

@Serializable
enum class PriceSource { TTC, MINE }

@Serializable
data class PricePoint(val at: Long, val price: Double, val source: PriceSource)

/**
 * Everything we know about one resource's price.
 * Dad's own price (if set) always wins over the Trade Centre average.
 */
@Serializable
data class PriceRecord(
    val ttcPrice: Double? = null,
    val ttcAt: Long? = null,
    val myPrice: Double? = null,
    val myAt: Long? = null,
    val history: List<PricePoint> = emptyList(),
) {
    val price: Double? get() = myPrice ?: ttcPrice
    val source: PriceSource? get() = when {
        myPrice != null -> PriceSource.MINE
        ttcPrice != null -> PriceSource.TTC
        else -> null
    }
    val updatedAt: Long? get() = if (myPrice != null) myAt else ttcAt

    /** Change versus the previous recorded price, as a fraction (0.1 = +10%). */
    val trend: Double? get() {
        val current = price ?: return null
        val previous = history.dropLast(1).lastOrNull()?.price ?: return null
        if (previous <= 0.0 || history.last().price != current) return null
        return (current - previous) / previous
    }

    fun withPoint(point: PricePoint): PriceRecord =
        copy(history = (history + point).takeLast(MAX_HISTORY))

    companion object { const val MAX_HISTORY = 30 }
}

@Serializable
enum class Server(val label: String, val host: String) {
    NA("PC – North America", "us.tamrieltradecentre.com"),
    EU("PC – Europe", "eu.tamrieltradecentre.com"),
}

@Serializable
data class LedgerLine(val resourceId: String, val quantity: Long)

/** The whole persisted app state, saved as one small JSON file. */
@Serializable
data class SavedState(
    val prices: Map<String, PriceRecord> = emptyMap(),
    val ledger: List<LedgerLine> = emptyList(),
    val server: Server = Server.NA,
    val autoSync: Boolean = true,
    val lastSyncAt: Long? = null,
    val lastSelected: String? = null,
)
