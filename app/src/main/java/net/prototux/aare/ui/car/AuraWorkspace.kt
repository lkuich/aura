package net.prototux.aare.ui.car

// Aura, 2026-12-16. These are local destinations, never installed app IDs.
internal enum class AuraApp { Navigation, Music, Messages, Phone, YouTube }

/** The preferred side is independent of which pane currently has more room. */
internal data class AuraWorkspace(
    val preferred: AuraApp = AuraApp.Navigation,
    val companion: AuraApp = AuraApp.Music,
    val preferredRight: Boolean = false,
    val large: AuraApp = preferred,
    val expanded: Boolean = false,
) {
    init {
        require(preferred != companion && (large == preferred || large == companion))
    }

    val left get() = if (preferredRight) companion else preferred
    val right get() = if (preferredRight) preferred else companion
    val small get() = if (large == preferred) companion else preferred

    fun select(app: AuraApp): AuraWorkspace = when (app) {
        preferred, companion -> copy(large = app, expanded = false)
        else -> copy(companion = app, large = if (large == preferred) preferred else app, expanded = false)
    }

    fun tapPane(app: AuraApp): AuraWorkspace? = when {
        app == small -> select(app)
        expansionEnabled && !expanded -> copy(expanded = true)
        else -> null
    }

    fun prefer(app: AuraApp) = AuraWorkspace(
        preferred = app,
        companion = if (app == companion) preferred else companion,
        preferredRight = preferredRight,
    )

    fun swap() = copy(preferredRight = !preferredRight)

    // Persist only the layout, never an open overlay, notification, or transient focus.
    fun encode() = listOf(preferred, companion, preferredRight, large, expanded).joinToString("|")

    companion object {
        // 2026-12-16. Keep 90/10 dormant so the large pane owns its taps.
        private const val expansionEnabled = false

        fun restore(value: String?): AuraWorkspace {
            val parts = value?.split('|') ?: return AuraWorkspace()
            if (parts.size != 5) return AuraWorkspace()
            return try {
                AuraWorkspace(
                    AuraApp.valueOf(parts[0]), AuraApp.valueOf(parts[1]), parts[2].toBooleanStrict(),
                    AuraApp.valueOf(parts[3]), parts[4].toBooleanStrict() && expansionEnabled,
                )
            } catch (_: IllegalArgumentException) {
                AuraWorkspace()
            }
        }
    }
}
