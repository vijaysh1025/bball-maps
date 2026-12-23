package dev.bballmaps.presentation.coach

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.PlanStatus
import dev.bballmaps.domain.model.Team
import dev.bballmaps.presentation.common.BackBar
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.TeamLogo
import dev.bballmaps.presentation.common.momentLabel
import dev.bballmaps.presentation.common.tipOffLabel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A game's prep, in the coach's order: scout the opponent, assign matchups, then watch who has read it. */
@Composable
fun GamePrepScreen(
    gameId: String,
    teamId: String,
    onBack: () -> Unit,
    onScout: (Team) -> Unit,
    /** With the opponent, whose roster the board picks matchups from. */
    onAssign: (Team) -> Unit,
    onMonitor: () -> Unit,
) {
    val vm = koinViewModel<GamePrepViewModel>(key = "prep-$gameId") { parametersOf(gameId) }
    val state by vm.state.collectAsState()
    // coming back from the assignments screen: show the plan as saved
    LaunchedEffect(Unit) { vm.load() }
    val game = state.game
    val opponent = game?.opponentOf(teamId)
    val plan = state.plan

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())) {
        BackBar(onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            when {
                game == null && state.loading -> Loading()
                game == null -> ErrorRetry(state.error ?: "Game not found", vm::load)
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamLogo(opponent, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "${if (game.isHome(teamId)) "vs" else "@"} ${opponent?.displayName ?: "TBD"}",
                                fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            )
                            Text(tipOffLabel(game.startTime, game.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            plan == null -> "No plan yet"
                            plan.status == PlanStatus.DRAFT -> "Draft saved ${momentLabel(plan.updatedAt)}, not sent to players"
                            else -> "Submitted ${momentLabel(plan.submittedAt)}"
                        },
                        color = if (plan?.status == PlanStatus.SUBMITTED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(20.dp))
                    Step("1", "Scout the ${opponent?.shortName ?: "opponent"}", "Shot chart, last 1, 5 or 10 games, by player, zones and assists") {
                        opponent?.let(onScout)
                    }
                    Spacer(Modifier.height(10.dp))
                    Step(
                        "2", "Roster and assignments",
                        plan?.let { "${it.assignments.size} players assigned" } ?: "Positions, primary and secondary matchups, then submit",
                        onClick = { opponent?.let(onAssign) },
                    )
                    Spacer(Modifier.height(10.dp))
                    if (plan?.status == PlanStatus.SUBMITTED) {
                        val seen = plan.viewers.count { it.seenLatest }
                        Step("3", "Plan monitor", "$seen of ${plan.viewers.size} players have seen the latest plan", onClick = onMonitor)
                    } else {
                        Step("3", "Plan monitor", "Available once the plan is submitted", onClick = null)
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun Step(number: String, title: String, detail: String, onClick: (() -> Unit)?) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(number, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onClick != null) Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
