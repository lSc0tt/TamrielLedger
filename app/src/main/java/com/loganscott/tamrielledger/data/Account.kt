package com.loganscott.tamrielledger.data

import com.google.firebase.firestore.DocumentSnapshot
import java.util.UUID

enum class GamePlatform(val label: String, val handleLabel: String) {
    PC("PC / Mac", "@Account name"),
    XBOX("Xbox", "Gamertag"),
    PLAYSTATION("PlayStation", "PSN ID");

    companion object {
        fun parse(v: Any?): GamePlatform = entries.firstOrNull { it.name == v } ?: PC
    }
}

enum class Megaserver(val label: String) {
    NA("North America"), EU("Europe");

    /** The Trade Centre price table for this megaserver (only meaningful on PC). */
    val ttcServer: Server get() = if (this == EU) Server.EU else Server.NA

    companion object {
        fun parse(v: Any?): Megaserver = entries.firstOrNull { it.name == v } ?: NA
    }
}

/**
 * A platform account the player plays ESO on, with the name they use there.
 * Microsoft/Sony/ZeniMax don't offer a way to verify these, so it's whatever the player types.
 */
data class LinkedPlatform(
    val id: String,
    val platform: GamePlatform,
    val megaserver: Megaserver,
    val gamertag: String,
) {
    val title: String get() = "${platform.label} · ${megaserver.name}"

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id, "platform" to platform.name, "megaserver" to megaserver.name, "gamertag" to gamertag,
    )

    companion object {
        fun new(platform: GamePlatform = GamePlatform.PC) =
            LinkedPlatform(UUID.randomUUID().toString().take(8), platform, Megaserver.NA, "")

        fun fromMap(m: Map<*, *>): LinkedPlatform? {
            val id = m["id"] as? String ?: return null
            return LinkedPlatform(
                id = id,
                platform = GamePlatform.parse(m["platform"]),
                megaserver = Megaserver.parse(m["megaserver"]),
                gamertag = m["gamertag"] as? String ?: "",
            )
        }
    }
}

data class Profile(val displayName: String, val platforms: List<LinkedPlatform>) {
    fun platform(id: String): LinkedPlatform? = platforms.firstOrNull { it.id == id }
}

/** One in-game character and the crafting materials it is carrying (resource id → quantity). */
data class GameCharacter(
    val id: String,
    val name: String,
    val platformId: String,
    val inventory: Map<String, Long>,
    val createdAt: Long,
)

sealed interface ProfileState {
    data object Loading : ProfileState
    data object SignedOut : ProfileState
    /** Signed in, but the profile hasn't been set up yet. */
    data object Missing : ProfileState
    data class Ready(val profile: Profile) : ProfileState
    data class Error(val message: String) : ProfileState
}

internal fun DocumentSnapshot.toProfile(): Profile = Profile(
    displayName = getString("displayName") ?: "",
    platforms = (get("platforms") as? List<*>).orEmpty()
        .mapNotNull { (it as? Map<*, *>)?.let(LinkedPlatform::fromMap) },
)

internal fun DocumentSnapshot.toCharacter(): GameCharacter = GameCharacter(
    id = id,
    name = getString("name") ?: "",
    platformId = getString("platformId") ?: "",
    inventory = (get("inventory") as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
        val key = k as? String ?: return@mapNotNull null
        val qty = (v as? Number)?.toLong() ?: return@mapNotNull null
        key to qty
    }.toMap(),
    createdAt = getLong("createdAt") ?: 0L,
)
