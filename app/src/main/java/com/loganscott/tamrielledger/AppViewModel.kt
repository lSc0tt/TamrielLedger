package com.loganscott.tamrielledger

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.loganscott.tamrielledger.data.Catalog
import com.loganscott.tamrielledger.data.LedgerLine
import com.loganscott.tamrielledger.data.LedgerRepository
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.Resource
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.data.Server
import com.loganscott.tamrielledger.data.TtcClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data class Done(val count: Int) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

enum class Tab { CALCULATOR, PRICES, SETTINGS }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = LedgerRepository(app)
    val catalog: Catalog = repo.catalog
    val state: StateFlow<SavedState> = repo.state

    private val _sync = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val sync: StateFlow<SyncStatus> = _sync.asStateFlow()

    var tab by mutableStateOf(Tab.CALCULATOR)
    var selectedId by mutableStateOf(
        state.value.lastSelected?.takeIf { it in catalog.byId } ?: catalog.items.first().id
    )
        private set
    var quantityText by mutableStateOf("1")

    val selected: Resource get() = catalog.byId.getValue(selectedId)
    val quantity: Long? get() = Format.parseQuantity(quantityText)

    init {
        val s = state.value
        val stale = s.lastSyncAt == null || System.currentTimeMillis() - s.lastSyncAt > AUTO_SYNC_AFTER_MS
        if (s.autoSync && stale) syncNow()
    }

    fun record(id: String): PriceRecord = state.value.prices[id] ?: PriceRecord()

    fun select(id: String, goToCalculator: Boolean = false) {
        selectedId = id
        repo.update { it.copy(lastSelected = id) }
        if (goToCalculator) tab = Tab.CALCULATOR
    }

    fun addToLedger() {
        val q = quantity?.takeIf { it > 0 } ?: return
        repo.update { s ->
            // Merge with an existing line for the same resource instead of duplicating it.
            val existing = s.ledger.indexOfFirst { it.resourceId == selectedId }
            val ledger = if (existing >= 0) {
                s.ledger.toMutableList().also {
                    val sum = (it[existing].quantity + q).coerceAtMost(Format.MAX_QUANTITY)
                    it[existing] = it[existing].copy(quantity = sum)
                }
            } else s.ledger + LedgerLine(selectedId, q)
            s.copy(ledger = ledger)
        }
    }

    fun removeLine(index: Int) = repo.update { s ->
        s.copy(ledger = s.ledger.filterIndexed { i, _ -> i != index })
    }

    fun clearLedger() = repo.update { it.copy(ledger = emptyList()) }

    fun setMyPrice(id: String, price: Double?) = repo.setMyPrice(id, price)

    fun clearAllMyPrices() = repo.update { s ->
        s.copy(prices = s.prices.mapValues { (_, r) -> r.copy(myPrice = null, myAt = null) })
    }

    fun setServer(server: Server) {
        if (server == state.value.server) return
        repo.update { it.copy(server = server, lastSyncAt = null) }
        syncNow()
    }

    fun setAutoSync(on: Boolean) = repo.update { it.copy(autoSync = on) }

    fun syncNow() {
        if (_sync.value == SyncStatus.Running) return
        _sync.value = SyncStatus.Running
        viewModelScope.launch {
            try {
                val byTtcId = catalog.items.filter { it.ttcId != null }.associateBy { it.ttcId!! }
                val prices = TtcClient.fetchPrices(state.value.server, byTtcId.keys)
                val byResource = prices.mapKeys { (ttcId, _) -> byTtcId.getValue(ttcId).id }
                _sync.value = SyncStatus.Done(repo.applyTtcPrices(byResource))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sync.value = SyncStatus.Failed(
                    "Couldn't reach the Trade Centre. Check your connection and try again."
                )
            }
        }
    }

    fun ttcUrl(resource: Resource): String = TtcClient.searchUrl(state.value.server, resource)

    companion object {
        private const val AUTO_SYNC_AFTER_MS = 20L * 60 * 60 * 1000
    }
}
