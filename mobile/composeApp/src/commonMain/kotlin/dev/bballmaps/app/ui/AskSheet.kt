package dev.bballmaps.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.data.TargetKind
import dev.bballmaps.app.graphql.fragment.PlayerFields
import dev.bballmaps.app.graphql.fragment.TeamFields

/** What the Ask sheet shows: a question in flight, an error, or an answer that stayed on this screen. */
data class AskSheetState(
    val loading: Boolean = false,
    val question: String = "",
    val answer: String? = null,
    val error: String? = null,
)

/**
 * "Ask the chart", reachable from every screen. The question goes to the backend, which picks the
 * screen that answers it; the app then navigates there (see App).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskSheet(
    state: AskSheetState,
    suggestions: List<String>,
    onAsk: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun send(q: String = text) {
        if (q.isBlank() || state.loading) return
        focus.clearFocus()
        onAsk(q.trim())
        text = ""
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding()) {
            Text("Ask the chart", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Ask about any team, player or game. I'll open the right chart.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. \"Tatum's misses in the 4th last night\"") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { send() }),
                trailingIcon = {
                    if (state.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else TextButton(onClick = { send() }, enabled = text.isNotBlank()) { Text("Ask") }
                },
            )
            Spacer(Modifier.height(10.dp))
            when {
                state.loading -> Status("“${state.question}”", "Finding the right chart…", MaterialTheme.colorScheme.onSurfaceVariant)
                state.error != null -> Status("“${state.question}”", state.error, MaterialTheme.colorScheme.error)
                state.answer != null -> Status("“${state.question}”", state.answer, MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s -> SuggestionChip(onClick = { send(s) }, label = { Text(s) }, enabled = !state.loading) }
            }
        }
    }
}

@Composable
private fun Status(question: String, body: String, color: androidx.compose.ui.graphics.Color) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp),
    ) {
        Text(question, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f))
        Text(body, fontSize = 14.sp, color = color)
    }
}

/** A small dismissible card with the answer, shown over a screen that Ask opened. */
@Composable
fun AskNote(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { Text(text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer) }
        TextButton(onClick = onDismiss) { Text("OK") }
    }
}

fun suggestionsFor(kind: String): List<String> = when (kind) {
    "game" -> listOf("Show the biggest run", "Every made three", "Misses in the fourth quarter", "How did the winners close it out?")
    "chart" -> listOf("Only makes in the fourth quarter", "Last 10 games by zone", "Open their most recent game")
    else -> listOf("Celtics' hot zones this season", "Show last night's closest game", "Where does Stephen Curry miss most?")
}

fun TeamFields.asTarget() = ChartTarget(TargetKind.TEAM, id, displayName, "Team shot chart", logoUrl, color)

fun PlayerFields.asTarget() = ChartTarget(
    TargetKind.PLAYER, id, fullName,
    listOfNotNull(team?.abbreviation, position, jersey?.let { "#$it" }).joinToString(" · "),
    headshotUrl, team?.color,
)
