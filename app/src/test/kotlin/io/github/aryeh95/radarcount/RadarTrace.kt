package io.github.aryeh95.radarcount

import fi.nikosavola.karooext.testing.SensorPoints
import fi.nikosavola.karooext.testing.robolectric.FakeKarooRule
import fi.nikosavola.karooext.testing.robolectric.RobolectricPump
import kotlin.time.Duration.Companion.seconds

/** Each sample advances the same virtual clock the tracker uses for closing speed. */
internal fun FakeKarooRule.radarPacket(threat: Int, vararg ranges: Double) {
    system.setDataPoint(SensorPoints.radar(threat, *ranges))
    RobolectricPump.advanceBy(1.seconds)
}

internal fun FakeKarooRule.carOvertakes() {
    for (range in doubleArrayOf(60.0, 45.0, 30.0, 18.0, 9.0, 3.0)) radarPacket(2, range)
    radarPacket(0)
}
