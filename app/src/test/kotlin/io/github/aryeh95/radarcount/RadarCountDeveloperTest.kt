package io.github.aryeh95.radarcount

import fi.nikosavola.karooext.testing.robolectric.FakeKarooRule
import io.github.aryeh95.radarcount.data.Settings
import io.github.aryeh95.radarcount.data.SettingsRepository
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.RideState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = ["io.github.aryeh95.radarcount.engine"])
class RadarCountDeveloperTest {

    @get:Rule
    val karoo = FakeKarooRule()

    private val extension: RadarCountExtension get() = requireNotNull(RadarCountExtension.running)

    @Before
    fun clearStoredSettings() {
        runBlocking { SettingsRepository.of(karoo.app).resetChoices() }
    }

    @Test
    fun `the track trace records a pass during a ride`() {
        runBlocking { SettingsRepository.of(karoo.app).update(Settings(traceTracks = true)) }
        karoo.host<RadarCountExtension>()
        karoo.awaitValue { extension.settings.value.traceTracks }
        karoo.awaitConsumer(RideState.Params)
        karoo.system.setRideState(RideState.Recording)
        karoo.awaitStreamConsumer(DataType.Type.RADAR)

        karoo.carOvertakes()
        karoo.awaitValue { extension.radarFeed.passCount.value == 1 }

        // Closing the ride flushes and closes the writer, so the file can be read.
        karoo.system.setRideState(RideState.Idle)

        val tracks = File(karoo.app.getExternalFilesDir(null), "tracks")
        val file = tracks.listFiles()?.firstOrNull { it.name.startsWith("tracks-") }
        assertNotNull("no track trace written in $tracks", file)

        val lines = file!!.readLines()
        assertTrue(lines.toString(), lines.first().startsWith("kind,ms,first,min,last,samples"))
        assertTrue(lines.toString(), lines.any { it.startsWith("TRACK,") && it.endsWith(",pass") })
    }
}
