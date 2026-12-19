package io.github.aryeh95.radarcount.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aryeh95.radarcount.R
import io.github.aryeh95.radarcount.RadarCountExtension
import io.github.aryeh95.radarcount.data.RideHistory
import io.github.aryeh95.radarcount.datatypes.VehiclesPerHourDataType
import io.github.aryeh95.radarcount.engine.RideStats
import io.github.aryeh95.radarcount.engine.Units
import io.github.aryeh95.radarcount.ui.theme.CardWhite
import io.github.aryeh95.radarcount.ui.theme.Ink
import io.github.aryeh95.radarcount.ui.theme.InkMuted
import io.github.aryeh95.radarcount.ui.theme.KarooSlate
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReportTab(extension: RadarCountExtension?) {
    val current = extension?.radarFeed?.stats?.collectAsState()?.value
    val imperial = extension?.imperialUnits?.collectAsState()?.value ?: false
    val live = current != null && current.elapsedMs > 0
    val context = LocalContext.current
    // The service saves before it clears live stats. Reload on that transition, not each tick.
    val saved = remember(live) { RideHistory.load(context) }
    val empty = !live && saved.isEmpty()
    var sample by remember(empty) { mutableStateOf(false) }

    if (empty && !sample) {
        Column(Modifier.fillMaxSize().background(CardWhite).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(48.dp))
            Text(stringResource(R.string.report_empty), color = Ink, textAlign = TextAlign.Center)
            TextButton(onClick = { sample = true }) { Text(stringResource(R.string.report_sample)) }
        }
        return
    }
    val history = if (sample) sampleReports else saved
    val liveSlots = if (live) 1 else 0
    val pages = liveSlots + history.size
    var page by remember(live, sample) { mutableIntStateOf(0) }
    val showingLive = live && page == 0
    val ride = if (showingLive) requireNotNull(current) else history[page - liveSlots]
    val title = when {
        showingLive -> stringResource(R.string.report_current)
        sample -> stringResource(R.string.report_example)
        history.size == 1 -> stringResource(R.string.report_last)
        else -> stringResource(R.string.report_position, page - liveSlots + 1, history.size)
    }
    Column(Modifier.fillMaxSize().background(CardWhite)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pages > 1) {
                IconButton(onClick = { page++ }, enabled = page < pages - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.report_older))
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(title)
                val stamp = remember(ride.rideDate, ride.startTime) {
                    val date = ride.rideDate?.let {
                        runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) }.getOrNull()
                    }
                    val time = ride.startTime?.let {
                        runCatching { LocalTime.parse(it).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)) }.getOrNull()
                    }
                    listOfNotNull(date, time).joinToString(" · ")
                }
                if (stamp.isNotEmpty()) Text(stamp, color = InkMuted, style = MaterialTheme.typography.bodySmall)
            }
            if (pages > 1) {
                IconButton(onClick = { page-- }, enabled = page > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.report_newer))
                }
            }
        }
        key(page, live) { RideReport(ride, imperial, showingLive) }
    }
}

// Only available via the explicit sample button. Never written to ride history.
private val sampleReports = listOf(
    RideStats(count = 187, elapsedMs = 8072000, distanceM = 68100.0, rideDate = "2026-12-18", startTime = "15:07",
        averageMps = 18.8, maximumMps = 31.7, measured = 164, percentile85Mps = 24.6, busiestTen = 22),
    RideStats(count = 36, elapsedMs = 2430000, distanceM = 16200.0, rideDate = "2026-12-18", startTime = "08:30",
        averageMps = 15.5, maximumMps = 25.7, measured = 32, percentile85Mps = 20.2, busiestTen = 14)
)

@Composable
private fun RideReport(ride: RideStats, imperial: Boolean, live: Boolean) {
    Column(Modifier.fillMaxSize().background(CardWhite)) {
        // The floating back button occupies the bottom 66 dp. Never scroll rows underneath it.
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 1.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val seconds = ride.elapsedMs / 1000
            val duration = String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
            val distance = ride.distanceM?.let {
                String.format(Locale.US, "%.1f %s", it / (if (imperial) 1609.344 else 1000.0), if (imperial) "mi" else "km")
            }
            val time = stringResource(R.string.report_recording, duration)
            Text(listOfNotNull(distance, time).joinToString("  ·  "), color = InkMuted,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Text(ride.count.toString(), fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(stringResource(R.string.report_total), style = MaterialTheme.typography.labelMedium, color = InkMuted)
            if (live) Text(stringResource(R.string.report_recent, ride.lastFive), color = KarooSlate)
            HorizontalDivider(Modifier.padding(vertical = 2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                Rate(VehiclesPerHourDataType.format(ride.count, ride.elapsedMs), R.string.report_hour)
                Rate(ride.density(imperial)?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                    if (imperial) R.string.report_mile else R.string.report_km)
            }
            ride.busiestTen?.let {
                val passes = if (it == 1) stringResource(R.string.report_one_pass) else stringResource(R.string.report_passes, it)
                ReportRow(R.string.report_busiest, passes)
            }
            HorizontalDivider(Modifier.padding(vertical = 2.dp))
            Heading(stringResource(R.string.report_speed))
            SpeedRow(R.string.report_average, ride.averageMps, imperial)
            ride.percentile85Mps?.let { SpeedRow(R.string.report_p85, it, imperial) }
            SpeedRow(R.string.report_max, ride.maximumMps, imperial)
        }
        Box(Modifier.fillMaxWidth().height(66.dp).padding(start = 62.dp, end = 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.report_measured, ride.measured, ride.count), color = InkMuted,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = KarooSlate, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp)
}

@Composable
private fun Rate(value: String, label: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 23.sp, lineHeight = 27.sp, color = Ink, fontWeight = FontWeight.Bold)
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = InkMuted)
    }
}

@Composable
private fun SpeedRow(label: Int, value: Double?, imperial: Boolean) {
    ReportRow(label, value?.let { "${Units.speed(it, imperial)} ${Units.speedUnitLabel(imperial)}" } ?: "--")
}

@Composable
private fun ReportRow(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), color = Ink, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}
