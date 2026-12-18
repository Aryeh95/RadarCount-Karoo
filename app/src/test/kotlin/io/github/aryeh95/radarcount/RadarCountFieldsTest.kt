package io.github.aryeh95.radarcount

import fi.nikosavola.karooext.testing.ViewUpdate
import fi.nikosavola.karooext.testing.robolectric.FakeKarooRule
import fi.nikosavola.karooext.testing.robolectric.RobolectricPump
import io.github.aryeh95.radarcount.engine.RadarStatus
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.RideState
import io.hammerhead.karooext.models.StreamState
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
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.seconds

// The SDK view emitter throttles frames on System.currentTimeMillis, and the tracker timestamps
// packets with it; instrumenting both puts them on the Robolectric clock.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    instrumentedPackages = ["io.github.aryeh95.radarcount.engine", "io.hammerhead.karooext.internal"],
)
class RadarCountFieldsTest {

    @get:Rule
    val karoo = FakeKarooRule()

    private val config = ViewConfig(gridSize = 30 to 15, viewSize = 240 to 120, textSize = 40)

    private fun awaitDrawn(view: fi.nikosavola.karooext.testing.ViewRecorder, wanted: FieldImages, after: Int = 0) {
        view.await(15_000, after = after) {
            it is ViewUpdate.Frame && sameImages(framesOf(karoo.app, config, it.views), wanted)
        }
    }

    private fun drawn(typeId: String, state: RadarStatus, passCount: Int = 0, closing: Double? = null) =
        drawn(karoo.app, config, typeId, state, passCount, closingSpeedMps = closing)

    @Test
    fun `the approach speed field waits for a closing estimate`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("approach-speed", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        karoo.radarPacket(2, 30.0)

        awaitDrawn(view, drawn("approach-speed", RadarStatus.Live(2, 1, 30)))
    }

    @Test
    fun `the approach speed field shows the closing speed once a track has history`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("approach-speed", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        for (range in doubleArrayOf(40.0, 30.0, 20.0)) karoo.radarPacket(2, range)

        awaitDrawn(view, drawn("approach-speed", RadarStatus.Live(2, 1, 20), closing = 10.0))
    }

    @Test
    fun `the distance field shows the nearest target`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("closest-distance", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        karoo.radarPacket(1, 25.0)

        awaitDrawn(view, drawn("closest-distance", RadarStatus.Live(1, 1, 25)))
    }

    @Test
    fun `the rate field shows nothing before ten minutes of recording`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("vehicles-per-hour", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        karoo.radarPacket(1, 30.0)

        awaitDrawn(view, drawn("vehicles-per-hour", RadarStatus.Live(1, 1, 30)))
    }

    @Test
    fun `the combo field shows the count idle and speed and distance while a vehicle is on the radar`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("radar-combo", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        val idle = drawn("radar-combo", RadarStatus.Live.CLEAR)
        val active = drawn("radar-combo", RadarStatus.Live(2, 1, 20), closing = 10.0)
        assertFalse(sameImages(idle, active))

        karoo.radarPacket(0)
        awaitDrawn(view, idle)

        val before = view.items.size
        for (range in doubleArrayOf(40.0, 30.0, 20.0)) karoo.radarPacket(2, range)
        awaitDrawn(view, active, after = before)
    }

    @Test
    fun `a field falls back to the no-radar tile when the radar is lost`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("vehicle-count", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        karoo.radarPacket(1, 40.0)
        awaitDrawn(view, drawn("vehicle-count", RadarStatus.Live(1, 1, 40)))

        val before = view.items.size
        karoo.system.setStreamState(DataType.Type.RADAR, StreamState.NotAvailable)

        awaitDrawn(view, drawn("vehicle-count", RadarStatus.Lost), after = before)
    }

    @Test
    fun `smart radar reserves the upper right badge for multiple vehicles`() {
        // Inspect the actual pixels independently of the layout's expected-image helper.
        fun badgePixels(cars: Int): Int {
            val tile = drawn("radar-combo", RadarStatus.Live(2, cars, 20), closing = 10.0)
                .getValue(R.id.field_image)
            val region = IntArray(48 * 20)
            tile.getPixels(region, 0, 48, tile.width - 56, 6, 48, 20)
            return region.count { it ushr 24 != 0 }
        }
        assertEquals(0, badgePixels(1))
        assertTrue(badgePixels(2) > 480)
    }

    @Test
    fun `a follower interrupts the passed report and turning away restores the count`() {
        RobolectricPump.advanceBy(1.seconds)
        val view = karoo.host<RadarCountExtension>().startView("radar-combo", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        val feed = requireNotNull(RadarCountExtension.running).radarFeed
        karoo.carOvertakes()
        karoo.awaitValue { feed.display.value.report != null }
        assertEquals(1, feed.display.value.count)

        val afterPass = view.items.size
        karoo.radarPacket(2, 55.0)
        awaitDrawn(view, drawn("radar-combo", RadarStatus.Live(2, 1, 55), passCount = 1), afterPass)
        assertNull(feed.display.value.report)
        assertNotNull(feed.display.value.pass)

        val afterFollower = view.items.size
        karoo.radarPacket(0)
        awaitDrawn(view, drawn("radar-combo", RadarStatus.Live.CLEAR, passCount = 1), afterFollower)
        assertNull(feed.display.value.report)
        assertEquals(1, feed.display.value.count)
    }

    @Test
    fun `manual pause shows count and resume restores the current target`() = checkPause(auto = false)

    @Test
    fun `auto pause shows count and resume restores the current target`() = checkPause(auto = true)

    private fun checkPause(auto: Boolean) {
        val host = karoo.host<RadarCountExtension>()
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        val view = host.startView("radar-combo", config)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)
        val feed = requireNotNull(RadarCountExtension.running).radarFeed
        karoo.carOvertakes()
        karoo.awaitValue { feed.display.value.count == 1 }
        karoo.radarPacket(2, 45.0)
        awaitDrawn(view, drawn("radar-combo", RadarStatus.Live(2, 1, 45), passCount = 1))

        val beforePause = view.items.size
        karoo.system.setRideState(RideState.Paused(auto))
        RobolectricPump.advanceBy(2.seconds)
        awaitDrawn(view, drawn("radar-combo", RadarStatus.Live.CLEAR, passCount = 1), beforePause)
        val paused = view.items.size
        karoo.radarPacket(2, 45.0)
        karoo.radarPacket(2, 35.0)
        karoo.radarPacket(2, 25.0)
        assertTrue(feed.display.value.paused)
        assertEquals(1, feed.display.value.count)
        assertEquals(25, feed.display.value.status.traffic?.nearestM)
        assertTrue(view.items.drop(paused).none { it is ViewUpdate.Frame })

        karoo.system.setRideState(RideState.Recording)
        RobolectricPump.advanceBy(2.seconds)
        awaitDrawn(view, drawn("radar-combo", RadarStatus.Live(2, 1, 25), passCount = 1, closing = 10.0), paused)
    }
}
