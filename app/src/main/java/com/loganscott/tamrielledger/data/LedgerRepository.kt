package com.loganscott.tamrielledger.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/** Holds the app state in memory and mirrors it to filesDir/ledger.json. */
class LedgerRepository(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val file = File(context.filesDir, "ledger.json")
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    val catalog: Catalog = Catalog.load(context.assets, json)

    private val _state = MutableStateFlow(seedMissing(load()))
    val state: StateFlow<SavedState> = _state.asStateFlow()

    fun update(transform: (SavedState) -> SavedState): SavedState {
        val next = _state.updateAndGet(transform)
        persist()
        return next
    }

    fun record(id: String): PriceRecord = _state.value.prices[id] ?: PriceRecord()

    fun setMyPrice(id: String, price: Double?, now: Long = System.currentTimeMillis()) = update { s ->
        val old = s.prices[id] ?: PriceRecord()
        val rec = if (price == null) {
            old.copy(myPrice = null, myAt = null).let { r ->
                r.ttcPrice?.let { r.withPoint(PricePoint(now, it, PriceSource.TTC)) } ?: r
            }
        } else {
            old.copy(myPrice = price, myAt = now).withPoint(PricePoint(now, price, PriceSource.MINE))
        }
        s.copy(prices = s.prices + (id to rec))
    }

    /** Applies freshly downloaded TTC prices; returns how many resources got a price. */
    fun applyTtcPrices(byResource: Map<String, Double>, now: Long = System.currentTimeMillis()): Int {
        update { s ->
            val prices = s.prices.toMutableMap()
            for ((id, price) in byResource) {
                val old = prices[id] ?: PriceRecord()
                var rec = old.copy(ttcPrice = price, ttcAt = now)
                // Only log history when the price actually moved (and Dad isn't overriding it).
                // Gear history lives in the cloud price series instead, to keep this file small.
                if (old.myPrice == null && old.ttcPrice != price && !GearVariant.isGearKey(id)) {
                    rec = rec.withPoint(PricePoint(now, price, PriceSource.TTC))
                }
                prices[id] = rec
            }
            s.copy(prices = prices, lastSyncAt = now)
        }
        return byResource.size
    }

    private fun load(): SavedState = runCatching {
        if (file.exists()) json.decodeFromString<SavedState>(file.readText()) else SavedState()
    }.getOrElse { SavedState() }

    /** Give every catalog item the bundled starting price if we have nothing for it yet. */
    private fun seedMissing(s: SavedState): SavedState {
        val seeded = HashMap<String, PriceRecord>()
        for (r in catalog.items) {
            if (r.id in s.prices || r.seedPrice == null) continue
            seeded[r.id] = PriceRecord(
                ttcPrice = r.seedPrice,
                ttcAt = catalog.seededAt,
                history = listOf(PricePoint(catalog.seededAt, r.seedPrice, PriceSource.TTC)),
            )
        }
        for (g in catalog.gear) {
            for ((qt, price) in g.seedPrices) {
                val key = GearVariant.key(g.id, qt)
                if (key !in s.prices) seeded[key] = PriceRecord(ttcPrice = price, ttcAt = catalog.seededAt)
            }
        }
        return if (seeded.isEmpty()) s else s.copy(prices = s.prices + seeded)
    }

    private fun persist() {
        io.launch {
            writeLock.withLock {
                // Always write the newest state, so out-of-order launches can't save stale data.
                val text = json.encodeToString(SavedState.serializer(), _state.value)
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            }
        }
    }
}
