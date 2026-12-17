package net.prototux.aare.ui.car

import net.prototux.aare.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardPhotosTest {
    @Test fun phoneEditsKeepParkedExclusionsAndForgetRemovedPhotos() {
        val original = setOf("a", "b", "c")
        val shared = setOf("b", "c", "d")
        val album = Settings.updatedAlbum(original, setOf("a", "c"), shared)
        assertEquals(setOf("c", "d"), album)
        assertEquals(album, Settings.updatedAlbum(shared, album, shared))
        assertEquals(emptySet<String>(), Settings.updatedAlbum(shared, album, emptySet()))
        val all = Settings.updatedAlbum(original, emptySet(), shared)
        assertEquals(shared.sorted(), DashboardPhotos(shared, all, "featured").album)
    }

    @Test fun choiceComesFirstWithoutChangingTheFeaturedGrid() {
        val photos = DashboardPhotos(setOf("c", "a", "b"), setOf("b", "c", "revoked"), "c")
        assertEquals(listOf("b", "c"), photos.album)
        assertEquals(listOf("c", "b"), photos.images)
    }

    @Test fun removedPhotosAndOldPresetsCannotOverrideFeatured() {
        for (choice in listOf(null, "content://old", "road", "silk", "featured")) {
            val stale = setOf("content://old")
            assertEquals(emptyList<String>(), DashboardPhotos(emptySet(), stale, choice).images)
            assertEquals(listOf("content://new"), DashboardPhotos(setOf("content://new"), stale, choice).images)
        }
    }
}
