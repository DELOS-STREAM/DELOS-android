package com.limelight.xbox

/**
 * Whether the player may choose the cloud's server at all (decisions 24 and 35). The login says that no region may be chosen, so whether another one than the
 * service's default really plays is still to be seen; false hides the setting, and the default always plays.
 */
internal const val XBOX_SERVER_CHOICE = true

/**
 * Which region of the cloud plays: the service's default, or the one the player chose ([XboxStore.server]) among those his login lists. One that refuses a
 * start is left alone for [REFUSED_MS], and the default plays; that is known for this run of the app only.
 */
internal object XboxRegions {
    const val REFUSED_MS = 30 * 60_000L

    private val refused = HashMap<String, Long>()

    fun of(regions: List<XboxRegion>, chosen: String?, now: Long): XboxRegion {
        val default = regions.firstOrNull { it.default } ?: regions.first()
        if (!XBOX_SERVER_CHOICE) return default
        return regions.firstOrNull { it.name == chosen }?.takeUnless { rests(it.name, now) } ?: default
    }

    fun refuse(region: XboxRegion, now: Long) = synchronized(refused) { refused[region.name] = now }

    /** Whether [name] refused a start a short while ago. */
    fun rests(name: String, now: Long): Boolean = synchronized(refused) { refused[name]?.let { now < it + REFUSED_MS } == true }

    /** The player chose anew: every region may be tried again. */
    fun rested() = synchronized(refused) { refused.clear() }
}
