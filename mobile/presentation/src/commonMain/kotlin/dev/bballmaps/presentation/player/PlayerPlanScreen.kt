package dev.bballmaps.presentation.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Team
import dev.bballmaps.presentation.common.BackBar
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.PlayerRow
import dev.bballmaps.presentation.common.SectionTitle
import dev.bballmaps.presentation.common.TeamLogo
import dev.bballmaps.presentation.common.momentLabel
import dev.bballmaps.presentation.common.tipOffLabel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The plan for one game: my position and the players I defend, then the whole team's matchups. */
@Composable
fun PlayerPlanScreen(gameId: String, onBack: () -> Unit, onScoutTeam: (Team) -> Unit, onScoutPlayer: (Player) -> Unit) {
    val vm = koinViewModel<PlayerPlanViewModel>(key = "plan-$gameId") { parametersOf(gameId) }
    val state by vm.state.collectAsState()
    val plan = state.plan

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())) {
        BackBar(onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            when {
                state.loading && plan == null -> Loading()
                state.error != null && plan == null -> ErrorRetry(state.error!!, vm::load)
                plan == null -> Text("Your coach hasn't sent a plan for this game yet.")
                else -> {
                    val opponent = plan.opponent
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamLogo(opponent, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Game plan vs ${opponent?.shortName ?: "opponent"}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(
                                listOfNotNull(plan.game?.let { tipOffLabel(it.startTime, it.date) }, "sent ${momentLabel(plan.submittedAt)}")
                                    .joinToString(" · "),
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    SectionTitle("Your assignment", "Tap a player for their shot chart")
                    val mine = plan.myAssignment
                    if (mine == null) {
                        Text("You don't have an assignment in this plan.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Panel {
                            mine.position?.let { Text("${it.name} · ${it.label}", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) }
                            Matchup("Primary", mine.primaryOpponent, onScoutPlayer)
                            Matchup("Secondary", mine.secondaryOpponent, onScoutPlayer)
                        }
                    }

                    opponent?.let {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { onScoutTeam(it) }, modifier = Modifier.fillMaxWidth()) { Text("Scout the ${it.shortName}") }
                    }

                    SectionTitle("Team matchups")
                    plan.assignments.forEach { a ->
                        PlayerRow(a.player) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(a.position?.name ?: "", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    listOfNotNull(a.primaryOpponent?.fullName, a.secondaryOpponent?.let { "then ${it.fullName}" }).joinToString(", ")
                                        .ifEmpty { "No matchup" },
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun Matchup(label: String, player: Player?, onOpen: (Player) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    if (player == null) {
        Text("None", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        PlayerRow(player, onClick = { onOpen(player) }) { Text("Chart ›", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
    }
}
