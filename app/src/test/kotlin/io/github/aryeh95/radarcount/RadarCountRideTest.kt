package io.github.aryeh95.radarcount

import fi.nikosavola.karooext.testing.robolectric.FakeKarooRule
import fi.nikosavola.karooext.testing.robolectric.RobolectricPump
import io.github.aryeh95.radarcount.data.RideHistory
import io.github.aryeh95.radarcount.engine.RideStats
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.RideState
import io.hammerhead.karooext.models.ViewConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

// The extension package is instrumented too so the ride-time ticker reads the Robolectric clock
// and a test advances it instead of waiting in real time.
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    instrumentedPackages = [
        "io.github.aryeh95.radarcount",
        "io.github.aryeh95.radarcount.engine",
        "io.hammerhead.karooext.internal",
    ],
)
class RadarCountRideTest {

    @get:Rule
    val karoo = FakeKarooRule()

    private val extension: RadarCountExtension get() = requireNotNull(RadarCountExtension.running)

    private val config = ViewConfig(gridSize = 30 to 15, viewSize = 240 to 120, textSize = 40)

    @Test
    fun `ride time accrues while recording and is cleared on idle`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)

        karoo.system.setRideState(RideState.Recording)
        RobolectricPump.advanceBy(3.seconds)
        val recorded = extension.rideTimeMs.value
        assertTrue("ride time after 3s: $recorded", recorded >= 2_000)

        karoo.system.setRideState(RideState.Idle)
        assertEquals(0L, extension.rideTimeMs.value)
    }

    @Test
    fun `ride time stops while paused and resumes on recording`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        RobolectricPump.advanceBy(3.seconds)
        val recorded = extension.rideTimeMs.value

        karoo.system.setRideState(RideState.Paused(auto = false))
        RobolectricPump.advanceBy(3.seconds)
        assertTrue(
            "paused time must not grow: recorded=$recorded, now=${extension.rideTimeMs.value}",
            extension.rideTimeMs.value in recorded..(recorded + 300),
        )

        karoo.system.setRideState(RideState.Recording)
        RobolectricPump.advanceBy(2.seconds)
        assertTrue(
            "resumed time must grow: ${extension.rideTimeMs.value}",
            extension.rideTimeMs.value >= recorded + 1_500,
        )
    }

    @Test
    fun `pausing keeps the radar stream open but idle releases it`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        assertTrue(karoo.system.hasStreamConsumer(DataType.Type.RADAR))

        karoo.system.setRideState(RideState.Paused(auto = false))
        assertTrue(
            "a paused ride keeps streaming, it only stops counting",
            karoo.system.hasStreamConsumer(DataType.Type.RADAR),
        )

        karoo.system.setRideState(RideState.Idle)
        assertFalse(karoo.system.hasStreamConsumer(DataType.Type.RADAR))
    }

    @Test
    fun `the radar stream stays open until the last session releases it`() {
        val host = karoo.host<RadarCountExtension>()

        val view = host.startView("vehicle-count", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        val fit = host.startFit()
        assertTrue(karoo.system.hasStreamConsumer(DataType.Type.RADAR))

        host.stopView(view)
        assertTrue(
            "the FIT writer still holds the stream",
            karoo.system.hasStreamConsumer(DataType.Type.RADAR),
        )

        host.stopFit(fit)
        assertFalse(karoo.system.hasStreamConsumer(DataType.Type.RADAR))
    }

    @Test
    fun `restarting mid-ride reopens the streams and counts again`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        karoo.carOvertakes()
        karoo.awaitValue { extension.radarFeed.passCount.value == 1 }

        karoo.restart<RadarCountExtension>()

        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        val before = extension.radarFeed.passCount.value
        karoo.carOvertakes()
        karoo.awaitValue { extension.radarFeed.passCount.value == before + 1 }
    }

    @Test
    fun `completed report excludes paused traffic and time and survives a restart`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        karoo.carOvertakes()
        karoo.system.setRideState(RideState.Paused(auto = false))
        karoo.carOvertakes()
        karoo.system.setRideState(RideState.Recording)
        karoo.carOvertakes()
        karoo.system.setRideState(RideState.Idle)

        val saved = requireNotNull(RideHistory.load(karoo.app).firstOrNull())
        assertEquals(2, saved.count)
        assertEquals(2, saved.measured)
        assertTrue("recorded ms: ${saved.elapsedMs}", saved.elapsedMs in 13_900L..14_100L)
        assertNotNull(saved.rideDate)
        assertNotNull(saved.percentile85Mps)
        assertNull(saved.busiestTen)
        karoo.restart<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        assertEquals(saved, RideHistory.load(karoo.app).firstOrNull())
    }

    @Test
    fun `each recording keeps its own busiest window and empty starts do not evict rides`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        karoo.carOvertakes()
        karoo.carOvertakes()
        RobolectricPump.advanceBy(601.seconds)
        karoo.carOvertakes()
        karoo.system.setRideState(RideState.Idle)

        val first = requireNotNull(RideHistory.load(karoo.app).firstOrNull())
        assertEquals(3, first.count)
        assertEquals(2, first.busiestTen)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        RobolectricPump.advanceBy(3.seconds)
        assertEquals(first, RideHistory.load(karoo.app).firstOrNull())
        karoo.system.setRideState(RideState.Idle)

        // A short stationary start/stop must not erase the real ride.
        assertEquals(first, RideHistory.load(karoo.app).firstOrNull())
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        RobolectricPump.advanceBy(61.seconds)
        karoo.system.setRideState(RideState.Idle)
        val second = requireNotNull(RideHistory.load(karoo.app).firstOrNull())
        assertEquals(0, second.count)
        assertNull(second.busiestTen)
        assertNull(second.percentile85Mps)
        assertEquals(listOf(second, first), RideHistory.load(karoo.app))
    }

    @Test
    fun `history keeps the old report and rotates only the twenty latest qualifying rides`() {
        val prefs = karoo.app.getSharedPreferences("ride_summary", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("last", """{"count":43,"elapsedMs":1279000,"rideDate":"2026-12-18"}""").apply()
        val previous = RideHistory.load(karoo.app).single()
        assertEquals(43, previous.count)
        assertNull(previous.startTime)
        val rides = (1..21).map { previous.copy(count = it, startTime = "16:${it.toString().padStart(2, '0')}") }

        rides.take(19).forEach { RideHistory.save(karoo.app, it) }
        RideHistory.save(karoo.app, RideStats(elapsedMs = 13000))
        assertEquals(rides.take(19).reversed() + previous, RideHistory.load(karoo.app))
        rides.drop(19).forEach { RideHistory.save(karoo.app, it) }
        assertEquals(rides.takeLast(20).reversed(), RideHistory.load(karoo.app))
        prefs.edit().putString("previous_1", "invalid").apply()
        assertEquals(listOf(21) + (19 downTo 2), RideHistory.load(karoo.app).map { it.count })
    }

    @Test
    fun `destroying the extension drops the singleton`() {
        karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        assertNotNull(RadarCountExtension.running)

        karoo.close()

        assertNull(RadarCountExtension.running)
    }
}
