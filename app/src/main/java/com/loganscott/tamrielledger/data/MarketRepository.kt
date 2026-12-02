package com.loganscott.tamrielledger.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/** One day's price. */
data class Pt(val day: LocalDate, val price: Double)

/** Today's Trade Centre prices as recorded by the recordMarket cloud function. */
data class MarketLatest(
    val date: LocalDate,
    /** Resource id → price. */
    val res: Map<String, Double>,
    /** Gear id → ("quality|trait" → price). */
    val gear: Map<String, Map<String, Double>>,
) {
    /** Flattened to price-book keys. */
    fun byKey(): Map<String, Double> = buildMap {
        putAll(res)
        for ((id, prices) in gear) for ((qt, p) in prices) put(GearVariant.key(id, qt), p)
    }
}

/**
 * Reads the market data written by the cloud functions (see functions/index.js):
 *   market/{server}                       latest prices
 *   market/{server}/series/res-{year}     daily material prices
 *   market/{server}/gear/{id}-{year}      daily prices for one gear piece
 */
class MarketRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance(),
) {
    private fun root(server: Server) = db.collection("market").document(server.name)

    suspend fun latest(server: Server, fromServer: Boolean = false): MarketLatest? {
        val snap = root(server).get(if (fromServer) Source.SERVER else Source.DEFAULT).await()
        if (!snap.exists()) return null
        val date = snap.getString("date")?.let(LocalDate::parse) ?: return null
        @Suppress("UNCHECKED_CAST")
        val gear = (snap.get("gear") as? Map<String, Map<String, Any?>>).orEmpty()
            .mapValues { (_, m) -> m.numbers() }
        return MarketLatest(date, (snap.get("res") as? Map<*, *>).numbers(), gear)
    }

    /** Asks the cloud to record today's prices now if it hasn't yet. Safe to call often. */
    suspend fun requestRefresh() {
        functions.getHttpsCallable("refreshMarket").call().await()
    }

    /** Daily material prices: resource id → points, oldest first. */
    suspend fun resourceSeries(server: Server): Map<String, List<Pt>> {
        val out = HashMap<String, MutableList<Pt>>()
        for (year in years()) {
            val snap = root(server).collection("series").document("res-$year").get().await()
            forEachDay(snap.get("p")) { day, values ->
                for ((id, p) in values.numbers()) out.getOrPut(id) { mutableListOf() } += Pt(day, p)
            }
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.day } }
    }

    /** Daily prices for one gear piece: "quality|trait" → points, oldest first. */
    suspend fun gearSeries(server: Server, gearId: String): Map<String, List<Pt>> {
        val out = HashMap<String, MutableList<Pt>>()
        for (year in years()) {
            val snap = root(server).collection("gear").document("$gearId-$year").get().await()
            forEachDay(snap.get("p")) { day, values ->
                for ((qt, p) in values.numbers()) out.getOrPut(qt) { mutableListOf() } += Pt(day, p)
            }
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.day } }
    }

    private fun years(): IntRange = FIRST_YEAR..LocalDate.now().year

    private inline fun forEachDay(p: Any?, block: (LocalDate, Map<*, *>) -> Unit) {
        (p as? Map<*, *>)?.forEach { (k, v) ->
            val day = (k as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@forEach
            (v as? Map<*, *>)?.let { block(day, it) }
        }
    }

    private fun Map<*, *>?.numbers(): Map<String, Double> =
        this.orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toDouble()?.let { key to it } } }.toMap()

    companion object {
        /** Recording started in December 2026. */
        const val FIRST_YEAR = 2026
    }
}
