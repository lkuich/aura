package net.prototux.aare.ui.car

import androidx.compose.runtime.Composable

// Stock builds never enter Aura and don't link the Mapbox SDK.
@Composable
internal fun rememberNavigationPane(settings: net.prototux.aare.Settings, preview: Boolean): NavigationPane = {}
