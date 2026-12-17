package dev.bballmaps.presentation.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.PlanStatus
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.usecase.AssignmentRules
import dev.bballmaps.presentation.common.BackBar
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.Picker
import dev.bballmaps.presentation.common.PlayerRow
import dev.bballmaps.presentation.common.ScreenTitle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Screen 3 of the coach flow: who plays what position, and whom each player defends. Then submit. */
@Composable
fun AssignmentsScreen(args: AssignmentsArgs, opponentName: String, onBack: () -> Unit, onSubmitted: () -> Unit) {
    val vm = koinViewModel<AssignmentsViewModel>(key = "assign-${args.gameId}") { parametersOf(args) }
    val state by vm.state.collectAsState()

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        BackBar(onBack) {
            if (state.dirty) Text("Unsaved", fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            ScreenTitle("Roster and assignments", "vs $opponentName · leave a player blank to leave them out")
        }
        when {
            state.loading -> Loading()
            state.error != null && state.ours.isEmpty() -> Box(Modifier.padding(16.dp)) { ErrorRetry(state.error!!, vm::load) }
            else -> {
                LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Summary(state.drafts, state.theirs) }
                    item { BoardActions(state, vm) }
                    val groups = if (state.ourStarters.isEmpty()) listOf(null to state.ours)
                    else state.ours.partition { it.id in state.ourStarters }.let { (s, b) -> listOf("Starters" to s, "Bench" to b) }
                    groups.forEach { (title, players) ->
                        if (title != null && players.isNotEmpty()) item(key = "h-$title") {
                            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        items(players, key = { it.id }) { p ->
                            val d = state.drafts.firstOrNull { it.playerId == p.id } ?: AssignmentDraft(p.id)
                            AssignmentRow(p, d, state, vm)
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    state.notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = vm::save, enabled = !state.saving, modifier = Modifier.weight(1f)) { Text("Save draft") }
                        Button(onClick = { vm.submit(onSubmitted) }, enabled = !state.saving, modifier = Modifier.weight(1f)) {
                            Text(if (state.plan?.status == PlanStatus.SUBMITTED) "Resubmit plan" else "Submit plan")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(drafts: List<AssignmentDraft>, theirs: List<Player>) {
    val open = AssignmentRules.missingPositions(drafts)
    val unguarded = AssignmentRules.unguarded(drafts, theirs)
    Spacer(Modifier.height(8.dp))
    Text(
        if (open.isEmpty()) "All five positions filled" else "Positions open: ${open.joinToString { it.name }}",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        if (unguarded.isEmpty()) "Every opponent has a primary defender"
        else "No primary defender yet: ${unguarded.take(6).joinToString { it.fullName }}${if (unguarded.size > 6) " +${unguarded.size - 6}" else ""}",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BoardActions(state: AssignmentsUiState, vm: AssignmentsViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.suggestion != null) {
            TextButton(onClick = vm::applySuggestion, enabled = !state.prefilled) { Text("Pre-fill from rotation") }
        }
        TextButton(onClick = vm::clearAll, enabled = state.drafts.any { !it.isEmpty }) { Text("Clear all") }
    }
}

private fun roleTag(id: String, starters: Set<String>) = when {
    starters.isEmpty() -> null
    id in starters -> "Starter"
    else -> "Bench"
}

@Composable
private fun AssignmentRow(p: Player, d: AssignmentDraft, state: AssignmentsUiState, vm: AssignmentsViewModel) {
    val opponents = listOf<Pair<String?, String>>(null to "None") +
        state.theirs.map { it.id to listOfNotNull(it.fullName, it.position, roleTag(it.id, state.theirStarters)).joinToString(" · ") }
    Panel {
        PlayerRow(p) {
            roleTag(p.id, state.ourStarters)?.let { tag ->
                Text(
                    tag, fontSize = 11.sp,
                    color = if (tag == "Starter") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!d.isEmpty) TextButton(onClick = { vm.clear(p.id) }) { Text("Clear") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Picker(
                label = "Position",
                selected = d.position?.name,
                options = listOf<Pair<Position?, String>>(null to "None") + Position.entries.map { it to "${it.name} · ${it.label}" },
                onPick = { vm.setPosition(p.id, it) },
                modifier = Modifier.weight(0.7f),
            )
            Picker(
                label = "Defends",
                selected = state.opponent(d.primaryOpponentId)?.fullName,
                options = opponents,
                onPick = { vm.setPrimary(p.id, it) },
                modifier = Modifier.weight(1.15f),
            )
            Picker(
                label = "Then",
                selected = state.opponent(d.secondaryOpponentId)?.fullName,
                options = opponents.filter { it.first == null || it.first != d.primaryOpponentId },
                onPick = { vm.setSecondary(p.id, it) },
                modifier = Modifier.weight(1.15f),
            )
        }
    }
}
