package com.loganscott.tamrielledger

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.loganscott.tamrielledger.data.Catalog
import com.loganscott.tamrielledger.data.GearVariant
import com.loganscott.tamrielledger.data.LedgerLine
import com.loganscott.tamrielledger.data.LedgerRepository
import com.loganscott.tamrielledger.data.MarketRepository
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.PriceSource
import com.loganscott.tamrielledger.data.Pt
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.data.Server
import com.loganscott.tamrielledger.data.Tradeable
import com.loganscott.tamrielledger.data.TtcClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data class Done(val count: Int) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

enum class Tab { CALCULATOR, PRICES, MARKET, CHARACTERS, PROFILE }

/** History for the Market tab, loaded from the cloud price series. */
sealed interface SeriesState {
    data object Loading : SeriesState
    data class Ready(val series: Map<String, List<Pt>>) : SeriesState
    data class Failed(val message: String) : SeriesState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = LedgerRepository(app)
    private val market = MarketRepository()
    val catalog: Catalog = repo.catalog
    val state: StateFlow<SavedState> = repo.state

    private val _sync = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val sync: StateFlow<SyncStatus> = _sync.asStateFlow()

    var tab by mutableStateOf(Tab.CALCULATOR)
    var selectedKey by mutableStateOf(
        state.value.lastSelected?.takeIf { catalog.tradeable(it) != null } ?: catalog.items.first().id
    )
        private set
    var quantityText by mutableStateOf("1")

    /** Item open in the Market tab's chart (a material id or a gear piece id). */
    var marketOpen by mutableStateOf<String?>(null)

    val selected: Tradeable get() = catalog.tradeable(selectedKey) ?: catalog.items.first()
    val quantity: Long? get() = Format.parseQuantity(quantityText)

    init {
        val s = state.value
        val stale = s.lastSyncAt == null || System.currentTimeMillis() - s.lastSyncAt > AUTO_SYNC_AFTER_MS
        if (s.autoSync && stale) syncNow()
    }

    fun record(key: String): PriceRecord = state.value.prices[key] ?: PriceRecord()

    fun select(key: String, goToCalculator: Boolean = false) {
        selectedKey = key
        repo.update { it.copy(lastSelected = key) }
        if (goToCalculator) tab = Tab.CALCULATOR
    }

    fun addToLedger() {
        val q = quantity?.takeIf { it > 0 } ?: return
        repo.update { s ->
            // Merge with an existing line for the same item instead of duplicating it.
            val existing = s.ledger.indexOfFirst { it.resourceId == selectedKey }
            val ledger = if (existing >= 0) {
                s.ledger.toMutableList().also {
                    val sum = (it[existing].quantity + q).coerceAtMost(Format.MAX_QUANTITY)
                    it[existing] = it[existing].copy(quantity = sum)
                }
            } else s.ledger + LedgerLine(selectedKey, q)
            s.copy(ledger = ledger)
        }
    }

    fun removeLine(index: Int) = repo.update { s ->
        s.copy(ledger = s.ledger.filterIndexed { i, _ -> i != index })
    }

    fun clearLedger() = repo.update { it.copy(ledger = emptyList()) }

    fun setMyPrice(key: String, price: Double?) = repo.setMyPrice(key, price)

    fun clearAllMyPrices() = repo.update { s ->
        s.copy(prices = s.prices.mapValues { (_, r) -> r.copy(myPrice = null, myAt = null) })
    }

    fun setServer(server: Server) {
        if (server == state.value.server) return
        repo.update { it.copy(server = server, lastSyncAt = null) }
        resourceSeries = SeriesState.Loading
        gearSeries.clear()
        syncNow()
    }

    fun setAutoSync(on: Boolean) = repo.update { it.copy(autoSync = on) }

    /**
     * Gets today's prices: first from the cloud recorder (materials and gear), and if that isn't
     * available (not signed in, recorder not deployed, offline) straight from the Trade Centre
     * download for materials.
     */
    fun syncNow() {
        if (_sync.value == SyncStatus.Running) return
        _sync.value = SyncStatus.Running
        viewModelScope.launch {
            val server = state.value.server
            try {
                val fromCloud = runCatching {
                    var latest = market.latest(server)
                    if (latest == null || latest.date < LocalDate.now(ZoneOffset.UTC).minusDays(1)) {
                        runCatching { market.requestRefresh() }
                        latest = market.latest(server, fromServer = true) ?: latest
                    }
                    latest
                }.getOrNull()

                val prices = fromCloud?.byKey() ?: run {
                    val byTtcId = catalog.items.filter { it.ttcId != null }.associateBy { it.ttcId!! }
                    TtcClient.fetchPrices(server, byTtcId.keys)
                        .mapKeys { (ttcId, _) -> byTtcId.getValue(ttcId).id }
                }
                _sync.value = SyncStatus.Done(repo.applyTtcPrices(prices))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sync.value = SyncStatus.Failed(
                    "Couldn't reach the Trade Centre. Check your connection and try again."
                )
            }
        }
    }

    fun ttcUrl(item: Tradeable): String = TtcClient.searchUrl(state.value.server, item)

    // --- Market history ---------------------------------------------------------------------

    var resourceSeries by mutableStateOf<SeriesState>(SeriesState.Loading)
        private set
    val gearSeries = mutableStateMapOf<String, SeriesState>()

    fun loadResourceSeries(force: Boolean = false) {
        if (!force && resourceSeries is SeriesState.Ready) return
        viewModelScope.launch {
            resourceSeries = try {
                SeriesState.Ready(withLocalHistory(market.resourceSeries(state.value.server)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Offline or not recorded yet: fall back to what this phone has seen.
                SeriesState.Ready(withLocalHistory(emptyMap()))
            }
        }
    }

    fun loadGearSeries(gearId: String) {
        if (gearSeries[gearId] is SeriesState.Ready) return
        gearSeries[gearId] = SeriesState.Loading
        viewModelScope.launch {
            gearSeries[gearId] = try {
                SeriesState.Ready(withLocalGear(gearId, market.gearSeries(state.value.server, gearId)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SeriesState.Ready(withLocalGear(gearId, emptyMap()))
            }
        }
    }

    /** Fills days the cloud doesn't have from this phone's own synced price history. */
    private fun withLocalHistory(cloud: Map<String, List<Pt>>): Map<String, List<Pt>> {
        val prices = state.value.prices
        return catalog.items.associate { r ->
            val byDay = sortedMapOf<LocalDate, Double>()
            prices[r.id]?.history?.filter { it.source == PriceSource.TTC }?.forEach { byDay[day(it.at)] = it.price }
            cloud[r.id]?.forEach { byDay[it.day] = it.price }
            r.id to byDay.map { (d, p) -> Pt(d, p) }
        }
    }

    private fun withLocalGear(gearId: String, cloud: Map<String, List<Pt>>): Map<String, List<Pt>> {
        val out = cloud.toMutableMap()
        val prefix = GearVariant.PREFIX + gearId + "|"
        for ((key, rec) in state.value.prices) {
            if (!key.startsWith(prefix)) continue
            val qt = key.removePrefix(prefix)
            val p = rec.ttcPrice ?: continue
            val d = day(rec.ttcAt ?: continue)
            val existing = out[qt].orEmpty()
            if (existing.none { it.day == d }) out[qt] = (existing + Pt(d, p)).sortedBy { it.day }
        }
        return out
    }

    private fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneOffset.UTC).toLocalDate()

    companion object {
        private const val AUTO_SYNC_AFTER_MS = 20L * 60 * 60 * 1000
    }
}
