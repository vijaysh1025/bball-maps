package dev.bballmaps.presentation.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bballmaps.designsystem.ActiveFilter
import dev.bballmaps.designsystem.ChoiceChips
import dev.bballmaps.designsystem.FilterBar
import dev.bballmaps.designsystem.FilterSection
import dev.bballmaps.designsystem.FilterSheet
import dev.bballmaps.presentation.common.periodChip
import dev.bballmaps.domain.model.ChartFilter

/** Filters for the team and player season charts. */
@Composable
fun ChartFilterControls(filter: ChartFilter, onChange: (ChartFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val active = buildList {
        filter.made?.let { add(ActiveFilter(if (it) "Makes" else "Misses") { onChange(filter.copy(made = null)) }) }
        filter.lastNGames?.let { add(ActiveFilter("Last $it") { onChange(filter.copy(lastNGames = null)) }) }
        filter.period?.let { add(ActiveFilter(periodChip(it)) { onChange(filter.copy(period = null)) }) }
    }
    Spacer(Modifier.height(8.dp))
    FilterBar(active, idleHint = "All shots · Season · All quarters", onOpen = { open = true })
    if (open) {
        FilterSheet(onDismiss = { open = false }, onReset = { onChange(ChartFilter()) }) {
            FilterSection("Result") {
                ChoiceChips(listOf(null to "All shots", true to "Makes", false to "Misses"), filter.made) { onChange(filter.copy(made = it)) }
            }
            FilterSection("Games") {
                ChoiceChips(listOf(null to "Season", 10 to "Last 10", 5 to "Last 5"), filter.lastNGames) { onChange(filter.copy(lastNGames = it)) }
            }
            FilterSection("Quarter") {
                ChoiceChips(listOf(null to "All", 1 to "Q1", 2 to "Q2", 3 to "Q3", 4 to "Q4", 5 to "OT"), filter.period) {
                    onChange(filter.copy(period = it))
                }
            }
        }
    }
}
