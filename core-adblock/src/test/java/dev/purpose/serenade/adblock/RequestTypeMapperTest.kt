package dev.purpose.serenade.adblock

import org.junit.Assert.assertEquals
import org.junit.Test

class RequestTypeMapperTest {
    @Test
    fun mapsMainFrameAndSecFetchDest() {
        assertEquals("main_frame", RequestTypeMapper.resolve("https://github.com", true))
        assertEquals(
            "script",
            RequestTypeMapper.resolve(
                "https://cdn.example.com/app",
                false,
                mapOf("Sec-Fetch-Dest" to "script"),
            ),
        )
        assertEquals(
            "stylesheet",
            RequestTypeMapper.resolve(
                "https://cdn.example.com/theme",
                false,
                mapOf("Sec-Fetch-Dest" to "style"),
            ),
        )
        assertEquals(
            "media",
            RequestTypeMapper.resolve("https://example.com/video.m3u8", false),
        )
    }
}
