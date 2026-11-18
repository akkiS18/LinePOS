package uz.pos.electro.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.pos.electro.data.sync.ProductImageSync.Action
import uz.pos.electro.data.sync.ProductImageSync.Base

class ProductImageSyncDecideTest {
    private fun d(local: String?, remote: String?, base: Base?, lt: Long = 0, rt: Long = 0) =
        ProductImageSync.decide(local, remote, base, lt, rt)

    @Test fun nothing_anywhere() = assertEquals(Action.NONE, d(null, null, null))
    @Test fun unchanged_both_sides() = assertEquals(Action.NONE, d("p1", "d1", Base("p1", "d1")))

    @Test fun first_sync_takes_the_only_image() {
        assertEquals(Action.DOWNLOAD, d(null, "d1", null))
        assertEquals(Action.UPLOAD, d("p1", null, null))
    }

    @Test fun first_sync_both_have_images_newer_wins() {
        assertEquals(Action.DOWNLOAD, d("p1", "d1", null, lt = 100, rt = 200))
        assertEquals(Action.UPLOAD, d("p1", "d1", null, lt = 300, rt = 200))
        // Re-pair after a previous download: equal times → take desktop copy, no upload loop
        assertEquals(Action.DOWNLOAD, d("p1", "d1", null, lt = 200, rt = 200))
    }

    @Test fun desktop_changed_only() {
        assertEquals(Action.DOWNLOAD, d("p1", "d2", Base("p1", "d1")))
        assertEquals(Action.DELETE_LOCAL, d("p1", null, Base("p1", "d1")))
        assertEquals(Action.DOWNLOAD, d(null, "d1", Base(null, null)))
    }

    @Test fun phone_changed_only() {
        assertEquals(Action.UPLOAD, d("p2", "d1", Base("p1", "d1")))
        assertEquals(Action.DELETE_REMOTE, d(null, "d1", Base("p1", "d1")))
    }

    @Test fun both_changed_newer_wins_and_image_beats_deletion() {
        assertEquals(Action.UPLOAD, d("p2", "d2", Base("p1", "d1"), lt = 500, rt = 400))
        assertEquals(Action.DOWNLOAD, d("p2", "d2", Base("p1", "d1"), lt = 400, rt = 500))
        assertEquals(Action.DOWNLOAD, d(null, "d2", Base("p1", "d1")))
        assertEquals(Action.UPLOAD, d("p2", null, Base("p1", "d1")))
    }
}
