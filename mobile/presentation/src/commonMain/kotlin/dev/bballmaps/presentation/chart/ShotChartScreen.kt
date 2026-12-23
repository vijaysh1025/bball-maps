package dev.bballmaps.presentation.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.bballmaps.designsystem.Cold
import dev.bballmaps.designsystem.Make
import dev.bballmaps.designsystem.Miss
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.Shot
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.presentation.common.parseHex
import dev.bballmaps.presentation.common.pct
import dev.bballmaps.presentation.common.periodLabel
import dev.bballmaps.presentation.common.seasonLabel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ShotChartScreen(
    target: ChartTarget,
    season: Int,
    onBack: () -> Unit,
    onOpenGame: (String) -> Unit = {},
    initialFilter: ChartFilter = ChartFilter(),
    initialView: ChartView = ChartView.DOTS,
    /** Changes when Ask opens this chart, so its filters start fresh instead of reusing the old screen's. */
    askId: Int = 0,
) {
    val vm = koinViewModel<ShotChartViewModel>(key = "${target.kind}-${target.id}-$season-$askId") {
        parametersOf(ShotChartArgs(target, season, initialFilter, initialView))
    }
    val state by vm.state.collectAsState()
    val chart = state.chart

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
    ) {
        Header(target, season, onBack)
        ChartFilterControls(state.filter, vm::setFilter, state.roster)
        ViewToggle(state.view, vm::setView)
        Spacer(Modifier.height(8.dp))

        Box(Modifier.padding(horizontal = 16.dp)) {
            Court(
                shots = chart?.shots.orEmpty(),
                zones = chart?.zones.orEmpty(),
                league = chart?.leagueFgPct.orEmpty(),
                view = state.view,
                selectedId = state.selected?.id,
                onTap = vm::select,
                loading = state.loading,
            )
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            when {
                state.error != null -> {
                    Spacer(Modifier.height(12.dp))
                    Text(state.error!!, color = MaterialTheme.colorScheme.error)
                    Button(onClick = vm::retry) { Text("Retry") }
                }
                chart != null -> {
                    ShotDetail(state.selected, state.view)
                    Totals(chart, state.filter.made)
                    ZoneTable(chart, state.filter.made)
                    RecentGames(state.recentGames.take(state.filter.lastNGames ?: state.recentGames.size), onOpenGame)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Header(target: ChartTarget, season: Int, onBack: () -> Unit) {
    val accent = parseHex(target.colorHex)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹ Back", fontSize = 16.sp) }
        Spacer(Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = target.imageUrl,
            contentDescription = target.title,
            modifier = Modifier.size(56.dp).clip(if (target.kind == TargetKind.PLAYER) CircleShape else RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(target.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${target.subtitle} · ${seasonLabel(season)} regular season", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.size(width = 6.dp, height = 44.dp).clip(RoundedCornerShape(3.dp)).background(accent))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewToggle(view: ChartView, onChange: (ChartView) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        ChartView.entries.forEachIndexed { i, v ->
            SegmentedButton(
                selected = view == v,
                onClick = { onChange(v) },
                shape = SegmentedButtonDefaults.itemShape(i, ChartView.entries.size),
            ) { Text(if (v == ChartView.DOTS) "Shots" else "Zones") }
        }
    }
}

@Composable
private fun ShotDetail(shot: Shot?, view: ChartView) {
    Spacer(Modifier.height(10.dp))
    if (shot == null) {
        Text(
            if (view == ChartView.DOTS) "Green dots are makes, rings are misses. Tap a shot for details."
            else "Zone colour: green is better than league average, blue is worse.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val period = periodLabel(shot.period)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
    ) {
        Text("${if (shot.made) "Made" else "Missed"} ${shot.shotType}", fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(
                shot.shooterName,
                shot.assisterName?.let { "assist $it" },
                shot.distanceFt?.let { "$it ft" },
                "$period ${shot.clock}",
                "${shot.gameDate} vs ${shot.opponent}",
            ).joinToString(" · "),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Totals(chart: ShotChart, made: Boolean?) {
    val t = chart.totals
    Spacer(Modifier.height(14.dp))
    if (made != null) {
        // Only makes or only misses: percentages would read 100% / 0%, so show counts instead.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("${t.attempts}", if (made) "Makes" else "Misses")
            Stat("${t.threeAttempts}", if (made) "3PM" else "3P missed")
            if (made) Stat("${t.points}", "Points")
            Stat("${chart.games}", "Games")
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stat(if (t.attempts == 0) "–" else pct(t.fgPct), "FG%")
        Stat(if (t.threeAttempts == 0) "–" else pct(t.fg3Pct), "3P%")
        Stat(if (t.attempts == 0) "–" else pct(t.efgPct), "eFG%")
        Stat("${t.attempts}", "FGA")
        Stat("${chart.games}", "Games")
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ZoneTable(chart: ShotChart, made: Boolean? = null) {
    if (chart.zones.isEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text("No shots match these filters.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val league = chart.leagueFgPct
    Spacer(Modifier.height(18.dp))
    Text("By zone", fontWeight = FontWeight.SemiBold)
    if (made != null) {
        // Only makes or only misses: FG% would read 100% / 0%, so show where the shots came from.
        val noun = if (made) "makes" else "misses"
        val zones = chart.zones.filter { it.zone != ShotZone.BACKCOURT }
        val total = zones.sumOf { it.attempts }.coerceAtLeast(1)
        Text("Bar is the share of $noun from each zone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (z in zones) {
            val share = z.attempts.toDouble() / total
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(z.zone.label, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${z.attempts} $noun", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(pct(share), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(8.dp)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
                Box(
                    Modifier.fillMaxWidth(share.toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (made) Make else Miss),
                )
            }
        }
        return
    }
    Text("Bar is FG%; the tick is the league average", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    for (z in chart.zones.filter { it.zone != ShotZone.BACKCOURT }) {
        val lg = league[z.zone] ?: 0.0
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(z.zone.label, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("${z.makes}/${z.attempts}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Text(pct(z.fgPct), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
            Box(
                Modifier.fillMaxWidth(z.fgPct.toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (z.fgPct >= lg) Make else Cold),
            )
            LeagueTick(lg)
        }
    }
}

@Composable
private fun LeagueTick(fraction: Double) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.offset(x = maxWidth * fraction.toFloat().coerceIn(0f, 1f) - 1.dp)
                .width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface),
        )
    }
}
