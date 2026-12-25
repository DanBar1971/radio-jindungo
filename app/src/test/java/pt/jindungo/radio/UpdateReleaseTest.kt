package pt.jindungo.radio
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class UpdateReleaseTest {
    private val digest = "a".repeat(64)
    private fun release() = JSONObject("""{"tag_name":"v0.3.11","draft":false,"prerelease":false,"assets":[{"name":"RadioJindungo-0.3.11.apk","state":"uploaded","size":1000,"digest":"sha256:$digest","browser_download_url":"https://github.com/DanBar1971/radio-jindungo/releases/download/v0.3.11/RadioJindungo-0.3.11.apk"}]}""")
    @Test fun numericComparison() {
        assertTrue(UpdateRelease.newer("v0.3.10","0.3.9"))
        assertFalse(UpdateRelease.newer("0.3.9","0.3.10"))
        assertFalse(UpdateRelease.newer("0.3.10","0.3.10"))
    }
    @Test fun validRelease() {
        assertEquals(digest,UpdateRelease.parse(release(),"0.3.10")?.sha256)
        assertNull(UpdateRelease.parse(release(),"0.3.11"))
    }
    @Test fun invalidRelease() {
        val a = release(); a.put("prerelease",true)
        assertTrue(runCatching { UpdateRelease.parse(a,"0.3.10") }.isFailure)
        val b = release(); b.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://example.com/fake.apk")
        assertTrue(runCatching { UpdateRelease.parse(b,"0.3.10") }.isFailure)
        val c = release(); c.getJSONArray("assets").getJSONObject(0).put("digest","")
        assertTrue(runCatching { UpdateRelease.parse(c,"0.3.10") }.isFailure)
    }
}
