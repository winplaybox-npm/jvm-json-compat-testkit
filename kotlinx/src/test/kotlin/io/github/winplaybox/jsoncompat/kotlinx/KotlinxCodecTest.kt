package io.github.winplaybox.jsoncompat.kotlinx

import io.github.winplaybox.jsoncompat.CompatPolicy
import io.github.winplaybox.jsoncompat.Fixture
import io.github.winplaybox.jsoncompat.Fixtures
import io.github.winplaybox.jsoncompat.JsonCompat
import io.github.winplaybox.jsoncompat.JsonCompatFailure
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Serializable
enum class Plan { FREE, PRO }

@Serializable
sealed interface Event

@Serializable
@SerialName("signup")
data class Signup(val user: String, val plan: Plan = Plan.FREE, val referrer: String? = null) : Event

@Serializable
@SerialName("cancel")
data class Cancel(val user: String, val reason: String) : Event

class KotlinxCodecTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val codec = kotlinxCodec<Event>(json)

    @AfterTest
    fun clear() {
        System.clearProperty(Fixtures.DIR_PROPERTY)
    }

    @Test
    fun readsHistoricalPolymorphicFixturesWithDefaults() {
        val history = Fixtures.of(
            Fixture("v1", """{"type":"signup","user":"a"}"""),
            Fixture("v2", """{"type":"signup","user":"b","plan":"PRO","referrer":"x"}"""),
            Fixture("v3", """{"type":"cancel","user":"c","reason":"price \u00e9"}"""),
        )
        val seen = mutableListOf<Event>()
        JsonCompat.assertBackwardReadable("event", history, codec, null, { seen += it }, CompatPolicy.defaults())
        assertEquals(Signup("a"), seen[0])
        assertEquals(Plan.PRO, (seen[1] as Signup).plan)
    }

    @Test
    fun losslessReadFlagsDefaultsThatAreNotWrittenBack() {
        val lossless = kotlinxCodec<Event>(Json(json) { encodeDefaults = true })
        val fixtures = Fixtures.of(Fixture("v1", """{"type":"signup","user":"a","legacy":1}"""))
        val f = assertFailsWith<JsonCompatFailure> {
            JsonCompat.assertBackwardReadable("event", fixtures, lossless, lossless, null, CompatPolicy.defaults())
        }
        assertEquals(listOf("JCT001 $.legacy"), f.diagnostics().map { "${it.code().id()} ${it.path()}" })
    }

    @Test
    fun removedEnumConstantFailsDecode() {
        val f = assertFailsWith<JsonCompatFailure> {
            JsonCompat.assertBackwardReadable("event", Fixtures.of(Fixture("v0", """{"type":"signup","user":"a","plan":"TRIAL"}""")), codec)
        }
        assertEquals("JCT008", f.diagnostics().single().code().id())
    }

    @Test
    fun stableEncodingAndDiscriminatorChange(@org.junit.jupiter.api.io.TempDir root: Path) {
        System.setProperty(Fixtures.DIR_PROPERTY, root.toString())
        Files.createDirectories(root.resolve("event"))
        root.resolve("event/snapshot.json").writeText("""{"user":"a","type":"signup"}""")
        JsonCompat.assertStableEncoding("event", Signup("a") as Event, codec)

        val renamed = kotlinxCodec<Event>(Json(json) { classDiscriminator = "kind" })
        val f = assertFailsWith<JsonCompatFailure> { JsonCompat.assertStableEncoding("event", Signup("a") as Event, renamed) }
        assertEquals(listOf("JCT002 $.kind", "JCT001 $.type"), f.diagnostics().map { "${it.code().id()} ${it.path()}" }.sorted().reversed())

        val defaults = kotlinxCodec<Event>(Json(json) { encodeDefaults = true })
        val g = assertFailsWith<JsonCompatFailure> { JsonCompat.assertStableEncoding("event", Signup("a") as Event, defaults) }
        assertEquals(listOf("JCT002 $.plan"), g.diagnostics().map { "${it.code().id()} ${it.path()}" })
    }

    @Test
    fun forwardRead() {
        val legacy = kotlinxCodec<Event>(Json)
        JsonCompat.assertForwardReadable("event", Signup("a") as Event, codec, legacy)
    }
}
