package dev.bballmaps.presentation.coach

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.designsystem.Make
import dev.bballmaps.domain.model.PlanStatus
import dev.bballmaps.domain.model.PlanViewer
import dev.bballmaps.presentation.common.BackBar
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.PlayerRow
import dev.bballmaps.presentation.common.ScreenTitle
import dev.bballmaps.presentation.common.momentLabel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Screen 4 of the coach flow: which assigned players have looked at the plan. */
@Composable
fun PlanMonitorScreen(gameId: String, onBack: () -> Unit) {
    val vm = koinViewModel<PlanMonitorViewModel>(key = "monitor-$gameId") { parametersOf(gameId) }
    val state by vm.state.collectAsState()
    val plan = state.plan

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())) {
        BackBar(onBack) { TextButton(onClick = vm::load) { Text("Refresh") } }
        Column(Modifier.padding(horizontal = 16.dp)) {
            when {
                plan == null && state.loading -> Loading()
                state.error != null && plan == null -> ErrorRetry(state.error!!, vm::load)
                plan == null || plan.status != PlanStatus.SUBMITTED -> Text("The plan hasn't been submitted yet.")
                else -> {
                    val seen = plan.viewers.count { it.seenLatest }
                    ScreenTitle(
                        "$seen of ${plan.viewers.size} have seen it",
                        "vs ${plan.opponent?.displayName ?: "opponent"} · submitted ${momentLabel(plan.submittedAt)}",
                    )
                    Spacer(Modifier.height(12.dp))
                    plan.viewers.forEach { v ->
                        PlayerRow(v.player) { ViewStatus(v) }
                        HorizontalDivider()
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Players see the plan once they sign in and their link is approved. Resubmitting resets who has seen the latest version.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun ViewStatus(v: PlanViewer) {
    Column(horizontalAlignment = Alignment.End) {
        val (text, color) = when {
            !v.hasAccount -> "No account yet" to MaterialTheme.colorScheme.onSurfaceVariant
            v.seenLatest -> "Seen ✓" to Make
            v.lastViewedAt != null -> "Seen an older version" to MaterialTheme.colorScheme.tertiary
            else -> "Not opened" to MaterialTheme.colorScheme.error
        }
        Text(text, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, textAlign = TextAlign.End)
        v.lastViewedAt?.let { Text("${momentLabel(it)} · ${v.viewCount}×", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
