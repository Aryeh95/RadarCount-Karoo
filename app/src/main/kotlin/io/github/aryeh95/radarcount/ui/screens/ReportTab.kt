package io.github.aryeh95.radarcount.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import io.github.aryeh95.radarcount.data.LastRide
import io.github.aryeh95.radarcount.datatypes.VehiclesPerHourDataType
import io.github.aryeh95.radarcount.engine.RideStats
import io.github.aryeh95.radarcount.engine.Units
import io.github.aryeh95.radarcount.ui.theme.CardWhite
import io.github.aryeh95.radarcount.ui.theme.Ink
import io.github.aryeh95.radarcount.ui.theme.InkMuted
import io.github.aryeh95.radarcount.ui.theme.KarooSlate
import java.util.Locale

@Composable
fun ReportTab(extension: RadarCountExtension?) {
    val current = extension?.radarFeed?.stats?.collectAsState()?.value
    val imperial = extension?.imperialUnits?.collectAsState()?.value ?: false
    val live = current != null && current.elapsedMs > 0
    val context = LocalContext.current
    val session = if (live) current else remember(live) { LastRide.load(context) }
    var sample by remember(session == null) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().background(CardWhite).verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 76.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (session == null && !sample) {
            Spacer(Modifier.height(48.dp))
            Text(stringResource(R.string.report_empty), color = Ink, textAlign = TextAlign.Center)
            TextButton(onClick = { sample = true }) { Text(stringResource(R.string.report_sample)) }
            return@Column
        }
        val ride = session ?: RideStats(count = 187, elapsedMs = 8072000, distanceM = 68100.0,
            averageMps = 18.8, maximumMps = 31.7, measured = 164)
        val title = when {
            session == null -> R.string.report_example
            live -> R.string.report_current
            else -> R.string.report_last
        }
        Text(stringResource(title), color = KarooSlate, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        val seconds = ride.elapsedMs / 1000
        val duration = String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        val distance = ride.distanceM?.let {
            String.format(Locale.US, "%.1f %s", it / (if (imperial) 1609.344 else 1000.0), if (imperial) "mi" else "km")
        }
        Text(listOfNotNull(distance, duration).joinToString("  ·  "), color = InkMuted)
        Text(ride.count.toString(), fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text(stringResource(R.string.report_total), style = MaterialTheme.typography.labelMedium, color = InkMuted)
        if (live) Text(stringResource(R.string.report_recent, ride.lastFive), color = KarooSlate)
        HorizontalDivider(Modifier.padding(vertical = 5.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Rate(VehiclesPerHourDataType.format(ride.count, ride.elapsedMs), R.string.report_hour)
            Rate(ride.density(imperial)?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                if (imperial) R.string.report_mile else R.string.report_km)
        }
        HorizontalDivider(Modifier.padding(vertical = 5.dp))
        Text(stringResource(R.string.report_speed), color = KarooSlate, fontWeight = FontWeight.Bold)
        SpeedRow(R.string.report_average, ride.averageMps, imperial)
        SpeedRow(R.string.report_max, ride.maximumMps, imperial)
        Text(stringResource(R.string.report_measured, ride.measured, ride.count), color = InkMuted,
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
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
    Row(Modifier.fillMaxWidth().padding(vertical = 0.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), color = Ink, style = MaterialTheme.typography.bodyMedium)
        Text(value?.let { "${Units.speed(it, imperial)} ${Units.speedUnitLabel(imperial)}" } ?: "--",
            color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}
