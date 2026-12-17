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
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.Role
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.GameRowItem
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.NextGameCard
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.SectionTitle
import dev.bballmaps.presentation.common.TeamLogo
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Screen 1 of the coach flow: pick the game to prep for. The next game leads. */
@Composable
fun CoachHomeScreen(
    link: AccountLink,
    onOpenGame: (String) -> Unit,
    onExplore: () -> Unit,
    onSignOut: () -> Unit,
) {
    val teamId = link.team?.id ?: return
    val vm = koinViewModel<CoachHomeViewModel>(key = "coach-home-$teamId") { parametersOf(teamId) }
    val state by vm.state.collectAsState()

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExplore) { Text("Explore league") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(link.team, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(link.team?.displayName.orEmpty(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Coach ${link.displayName}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (state.pending.isNotEmpty()) {
            SectionTitle("Waiting for your approval", "They can't see plans until you approve them")
            state.pending.forEach { l ->
                Panel {
                    Text(
                        "${l.displayName} · ${if (l.role == Role.COACH) "coach of the ${l.team?.shortName ?: "?"}" else "player"}",
                        fontWeight = FontWeight.Medium,
                    )
                    Text(l.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(onClick = { vm.decide(l, true) }) { Text("Approve") }
                        TextButton(onClick = { vm.decide(l, false) }) { Text("Reject") }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        SectionTitle("Pick a game to prep for")
        when {
            state.loading && state.games.isEmpty() -> Loading()
            state.error != null && state.games.isEmpty() -> ErrorRetry(state.error!!, vm::load)
            state.nextGame == null -> Text(
                "No upcoming games found. Run `ingest schedule` on the backend to load the schedule.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                NextGameCard(state.nextGame!!, teamId) { onOpenGame(state.nextGame!!.id) }
                if (state.laterGames.isNotEmpty()) {
                    SectionTitle("Later")
                    state.laterGames.forEach { g ->
                        GameRowItem(g, teamId) { onOpenGame(g.id) }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        state.error?.takeIf { state.games.isNotEmpty() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = vm::load) { Text("Refresh") }
        Spacer(Modifier.height(96.dp))
    }
}
