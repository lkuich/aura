package net.prototux.aare.ui.car

import net.prototux.aare.ui.car.AuraApp.*
import org.junit.Assert.*
import org.junit.Test

class AuraWorkspaceTest {
    private val initial = AuraWorkspace()

    @Test fun dockKeepsThePreferredSideForEveryPair() {
        for (preferred in AuraApp.entries) for (onRight in listOf(false, true)) {
            val pair = initial.prefer(preferred).copy(preferredRight = onRight)
            for (focus in listOf(pair.left, pair.right)) for (app in AuraApp.entries) {
                val next = pair.select(focus).select(app)
                assertFalse(next.expanded)
                assertEquals(preferred, if (onRight) next.right else next.left)
                assertEquals(app, if (app == preferred) next.preferred else next.companion)
                assertNotEquals(next.left, next.right)
            }
        }
    }

    @Test fun onlyTheSmallerPaneHasAResizeAction() {
        val music = initial.select(Music)
        assertNull(initial.tapPane(Navigation))
        assertEquals(music, initial.tapPane(Music))
        assertNull(music.tapPane(Music))
        assertEquals(initial, music.tapPane(Navigation))
        assertEquals(music, music.select(Music))
        assertEquals(Navigation, music.left)
        assertEquals(Music, music.right)
        assertEquals(Music, music.large)
        assertEquals(Messages, music.select(Messages).large)
        assertEquals(Navigation, initial.select(Messages).large)
    }

    @Test fun previouslyExpandedLayoutsKeepTheirAppsAndSidesInTheNormalSplit() {
        val pair = initial.prefer(Music).swap().select(Navigation)
        assertEquals(pair, AuraWorkspace.restore(pair.copy(expanded = true).encode()))
    }

    @Test fun swapAndPreferenceChangesPersistWithoutDuplicates() {
        val pair = initial.prefer(Music).swap()
        assertEquals(Navigation, pair.left)
        assertEquals(Music, pair.right)
        assertEquals(pair, AuraWorkspace.restore(pair.encode()))
        assertEquals(pair, pair.swap().swap())
    }

    @Test fun invalidStoredPairsFallBackToDefaults() {
        for (value in listOf(null, "old", "Music|Music|true|Music|false", "Music|Phone|true|YouTube|false",
            "Music|Other|false|Music|true", "Music|Phone|bad|Music|true", "Music|Phone|true|Music|bad")) {
            assertEquals(initial, AuraWorkspace.restore(value))
        }
    }
}
