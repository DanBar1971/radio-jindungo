package pt.jindungo.radio

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Test
import org.junit.Assert.*

class SunoPublicProfileTest {
    private fun song(id: Int, public: Boolean = true, handle: String = "test") =
        JSONObject().put("id","00000000-0000-0000-0000-"+id.toString().padStart(12,'0'))
            .put("title","Song "+id).put("status","complete").put("handle",handle).put("is_public",public)
            .put("audio_url","https://example.org/ignored.mp3")
    private fun page(n: Int,total: Int,vararg songs: JSONObject) =
        JSONObject().put("handle","test").put("current_page",n).put("num_total_clips",total)
            .put("clips",JSONArray(songs.toList())).put("playlists",JSONArray())
    @Test fun allPagesAndPublicOnly() {
        val calls = mutableListOf<String>()
        val r = SunoPublicProfile.load("@test",0,fetch={ url ->
            calls.add(url)
            if(calls.size == 1) page(1,4,song(1),song(2,false))
            else page(2,4,song(3),song(4,true,"someoneelse"))
        })
        assertEquals(2,calls.size)
        assertTrue(calls[0].contains("/api/profiles/test?"))
        assertTrue(calls[1].endsWith("page=2"))
        assertEquals(listOf("Song 1","Song 3"),r.entries.map { it.title })
        assertTrue(r.entries.all { it.tracks.single().audio == null })
    }
    @Test fun rejectsMismatchedProfile() {
        assertThrows(IllegalStateException::class.java) {
            SunoPublicProfile.load("@other",0,fetch={ page(1,1,song(1)) })
        }
    }
    @Test fun rejectsRepeatedPage() {
        assertThrows(IllegalStateException::class.java) {
            SunoPublicProfile.load("@test",0,fetch={ url -> page(if(url.endsWith("page=1")) 1 else 2,3,song(1)) })
        }
    }
    @Test fun reportsProgressAndSortsActualDates() {
        val updates = mutableListOf<SunoPublicProfile.Progress>()
        val r = SunoPublicProfile.load("test",0,fetch={ url ->
            if(url.endsWith("page=1")) page(1,2,song(1).put("created_at","2026-12-20T08:00:00Z"))
            else page(2,2,song(2).put("created_at","2026-12-24T16:53:19Z"))
        },progress={ updates.add(it) })
        assertEquals(listOf(1,2),updates.map { it.loaded })
        assertEquals(listOf("Song 2","Song 1"),r.entries.map { it.title })
    }
    @Test fun freshRequestsReflectNewTrack() {
        val first = SunoPublicProfile.load("test",0,fetch={ page(1,1,song(1)) })
        val second = SunoPublicProfile.load("test",0,fetch={ page(1,2,song(2),song(1)) })
        assertEquals(1,first.entries.size)
        assertEquals("Song 2",second.entries.first().title)
    }
}
