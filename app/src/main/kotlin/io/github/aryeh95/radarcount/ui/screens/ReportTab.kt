package io.github.aryeh95.radarcount.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import io.github.aryeh95.radarcount.ui.theme.CardInside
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
fun ReportTab(extension: RadarCountExtension?, browsing: Boolean, browse: (Boolean) -> Unit) {
    val current = extension?.radarFeed?.stats?.collectAsState()?.value
    val imperial = extension?.imperialUnits?.collectAsState()?.value ?: false
    val live = current != null && current.elapsedMs > 0
    val context = LocalContext.current
    // The service saves before it clears live stats. Reload on that transition, not each tick.
    val saved = remember(live) { RideHistory.load(context) }
    val empty = !live && saved.isEmpty()
    var sample by remember(empty) { mutableStateOf(false) }

    LaunchedEffect(live, sample) { browse(false) }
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
    if (browsing) {
        RideList(history, current?.takeIf { live }, page, imperial, sample) {
            page = it
            browse(false)
        }
        return
    }
    val showingLive = live && page == 0
    val ride = if (showingLive) requireNotNull(current) else history[page - liveSlots]
    val title = when {
        showingLive -> stringResource(R.string.report_current)
        sample -> stringResource(R.string.report_example)
        page == liveSlots -> stringResource(R.string.report_last)
        else -> stringResource(R.string.report_position, page - liveSlots + 1, history.size)
    }
    Column(Modifier.fillMaxSize().background(CardWhite)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pages > 1) {
                IconButton(onClick = { page++ }, enabled = page < pages - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.report_older))
                }
            }
            val picker = if (pages > 1) Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(CardInside)
                .clickable(onClickLabel = stringResource(R.string.report_history)) { browse(true) }
                else Modifier
            Column(Modifier.weight(1f).then(picker).heightIn(min = 48.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading(title)
                    if (pages > 1) Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp), tint = KarooSlate)
                }
                val stamp = remember(ride.rideDate, ride.startTime) { ride.stamp() }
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

private fun RideStats.stamp(): String {
    val date = rideDate?.let {
        runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) }.getOrNull()
    }
    val time = startTime?.let {
        runCatching { LocalTime.parse(it).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)) }.getOrNull()
    }
    return listOfNotNull(date, time).joinToString(" \u00b7 ")
}

private fun RideStats.distanceLabel(imperial: Boolean) = distanceM?.let {
    String.format(Locale.US, "%.1f %s", it / (if (imperial) 1609.344 else 1000.0), if (imperial) "mi" else "km")
}

@Composable
private fun RideList(history: List<RideStats>, current: RideStats?, page: Int, imperial: Boolean,
                     sample: Boolean, select: (Int) -> Unit) {
    val rides = listOfNotNull(current) + history
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (page - 1).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().background(CardWhite), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(if (sample) R.string.report_samples else R.string.report_history),
            modifier = Modifier.padding(vertical = 8.dp), color = KarooSlate, fontWeight = FontWeight.Bold)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(bottom = 66.dp), state = state) {
            items(rides.size) { index ->
                val item = rides[index]
                val selected = index == page
                val stamp = remember(item.rideDate, item.startTime) { item.stamp() }
                val title = when {
                    index == 0 && current != null -> stringResource(R.string.report_current)
                    stamp.isNotEmpty() -> stamp
                    else -> stringResource(R.string.report_position, if (current == null) index + 1 else index, history.size)
                }
                val passes = if (item.count == 1) stringResource(R.string.report_one_pass)
                    else stringResource(R.string.report_passes, item.count)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().background(if (selected) CardInside else CardWhite)
                    .selectable(selected) { select(index) }
                    .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = KarooSlate, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(listOfNotNull(item.distanceLabel(imperial), passes).joinToString("  \u00b7  "),
                            color = Ink, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (selected) Icon(Icons.Filled.Check, null, tint = KarooSlate)
                }
            }
        }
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
            val distance = ride.distanceLabel(imperial)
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
