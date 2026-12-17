package dev.bballmaps.presentation.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.model.Team
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.PlayerRow
import dev.bballmaps.presentation.common.SectionTitle
import dev.bballmaps.presentation.common.TeamLogo
import org.koin.compose.viewmodel.koinViewModel

/**
 * Links the account to a real coach or player. The link waits for approval: an admin approves
 * coaches, and a team's coach approves its players.
 */
@Composable
fun LinkAccountScreen(
    email: String,
    teams: List<Team>,
    /** Loads the teams again when they couldn't be loaded at start-up. */
    onRetryTeams: () -> Unit,
    onLinked: () -> Unit,
    onSignOut: () -> Unit,
    vm: LinkAccountViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Signed in as $email", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
        Text("Who are you?", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Link your account to the real coach or player you are. It decides what you can see.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val role = state.role
        val team = state.team
        when {
            role == null -> {
                SectionTitle("I am a")
                Panel(onClick = { vm.setRole(Role.COACH) }) {
                    Text("Coach", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Build game plans and assign matchups", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(10.dp))
                Panel(onClick = { vm.setRole(Role.PLAYER) }) {
                    Text("Player", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Scout the next opponent and see your matchups", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            team == null -> {
                Choice(if (role == Role.COACH) "Coach" else "Player") { vm.setRole(null) }
                SectionTitle("My team")
                if (teams.isEmpty()) {
                    Text("Couldn't load the teams.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetryTeams) { Text("Retry") }
                }
                teams.sortedBy { it.displayName }.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.setTeam(t) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TeamLogo(t, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(t.displayName)
                    }
                }
            }
            else -> {
                Choice(if (role == Role.COACH) "Coach" else "Player") { vm.setRole(null) }
                Choice(team.displayName) { vm.setTeam(null) }
                if (state.loadingPeople) {
                    Loading()
                } else if (role == Role.PLAYER) {
                    SectionTitle("Pick yourself", "From the ${team.shortName}' current roster")
                    if (state.roster.isEmpty()) Text("No roster for this team yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    state.roster.forEach { p ->
                        PlayerRow(p, onClick = { vm.pick(p.id) }) {
                            RadioButton(selected = state.personId == p.id, onClick = { vm.pick(p.id) })
                        }
                        HorizontalDivider()
                    }
                } else {
                    SectionTitle("Pick yourself")
                    state.coaches.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.pick(c.id) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = state.personId == c.id, onClick = { vm.pick(c.id) })
                            Text("${c.fullName} · head coach")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.coaches.isEmpty()) "Enter your name as it appears on the staff"
                        else "Assistant or other staff? Enter your name instead",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = vm::setName,
                        label = { Text("Your name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(20.dp))
                val ready = state.personId != null || (role == Role.COACH && state.name.trim().length >= 2)
                Button(onClick = { vm.submit(onLinked) }, enabled = ready && !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.busy) "Sending…" else "Ask for approval")
                }
                Text(
                    if (role == Role.COACH) "An admin approves coaches." else "Your coach approves players on your team.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** A choice already made, with Change to go back to it. */
@Composable
private fun Choice(label: String, onChange: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("✓ $label", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onClick = onChange) { Text("Change") }
    }
}
