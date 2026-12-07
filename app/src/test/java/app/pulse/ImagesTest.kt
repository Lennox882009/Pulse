package app.pulse

import app.pulse.data.ChatMessage
import app.pulse.data.GeminiClient
import app.pulse.data.ImageUtil
import app.pulse.data.ModelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagesTest {
    @Test fun fitKeepsSmallImages() {
        assertEquals(800 to 600, ImageUtil.fit(800, 600, 1000))
    }

    @Test fun fitShrinksLongSideKeepingRatio() {
        assertEquals(1000 to 750, ImageUtil.fit(4000, 3000, 1000))
        assertEquals(750 to 1000, ImageUtil.fit(3000, 4000, 1000))
        assertEquals(1000 to 1, ImageUtil.fit(5000, 1, 1000))
    }

    @Test fun gemmaDoesNotReadImages() {
        assertFalse(ModelCatalog.readsImages("gemma-4-31b-it"))
        assertTrue(ModelCatalog.readsImages("gemini-3.5-flash-lite"))
    }

    @Test fun onlyLastUserMessageSendsRealPhotos() {
        val history = listOf(
            ChatMessage("user", "Guarda", images = listOf("AAA"), thumbs = listOf("t1")),
            ChatMessage("model", "Bella"),
            ChatMessage("user", "E questa?", images = listOf("BBB", "CCC"), thumbs = listOf("t2", "t3")),
        )
        val c = GeminiClient.buildContents(history)
        val first = c.getJSONObject(0).getJSONArray("parts")
        assertEquals(1, first.length())
        assertTrue(first.getJSONObject(0).getString("text").contains("foto allegata"))
        val last = c.getJSONObject(2).getJSONArray("parts")
        assertEquals(3, last.length())
        assertEquals("BBB", last.getJSONObject(0).getJSONObject("inlineData").getString("data"))
        assertEquals("image/jpeg", last.getJSONObject(1).getJSONObject("inlineData").getString("mimeType"))
        assertEquals("E questa?", last.getJSONObject(2).getString("text"))
    }

    @Test fun photoOnlyMessageHasNoEmptyText() {
        val c = GeminiClient.buildContents(listOf(ChatMessage("user", "", images = listOf("AAA"), thumbs = listOf("t"))))
        val parts = c.getJSONObject(0).getJSONArray("parts")
        assertEquals(1, parts.length())
        assertTrue(parts.getJSONObject(0).has("inlineData"))
    }

    @Test fun reloadedPhotosBecomeANote() {
        val c = GeminiClient.buildContents(listOf(ChatMessage("user", "Cena", thumbs = listOf("t1", "t2"))))
        assertEquals("Cena\n[2 foto allegate, non più visibili]", c.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
    }
}
