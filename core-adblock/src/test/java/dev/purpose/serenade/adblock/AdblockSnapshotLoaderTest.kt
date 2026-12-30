package dev.purpose.serenade.adblock

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class AdblockSnapshotLoaderTest {
    @Test
    fun cachesFailureUntilFileChanges() {
        val tmp = File.createTempFile("serenade_snap_", ".dat")
        try {
            tmp.writeBytes(byteArrayOf(1, 2, 3))
            var calls = 0
            val loader = AdblockSnapshotLoader { _, _ ->
                calls++
                PreloadResult.BAD_HEADER
            }
            assertEquals(PreloadResult.BAD_HEADER, loader.ensureLoaded(tmp, null))
            assertEquals(PreloadResult.BAD_HEADER, loader.ensureLoaded(tmp, null))
            assertEquals(1, calls)

            loader.invalidate()
            assertEquals(PreloadResult.BAD_HEADER, loader.ensureLoaded(tmp, null))
            assertEquals(2, calls)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun returnsNoDatabaseWhenMissing() {
        val missing = File("/nonexistent_serenade_snap.dat")
        val loader = AdblockSnapshotLoader { _, _ -> PreloadResult.LOADED }
        assertEquals(PreloadResult.NO_DATABASE, loader.ensureLoaded(missing, null))
    }
}
