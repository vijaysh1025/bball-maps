package dev.bballmaps.presentation.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.Role

/** Waiting for approval, or told no. */
@Composable
fun LinkStatusScreen(link: AccountLink, rejected: Boolean, onRefresh: () -> Unit, onStartOver: () -> Unit, onSignOut: () -> Unit) {
    val who = "${link.displayName}, ${if (link.role == Role.COACH) "coach" else "player"} of the ${link.team?.displayName ?: "team"}"
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
        Spacer(Modifier.height(40.dp))
        Text(if (rejected) "Link not approved" else "Waiting for approval", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (rejected) "Your request to be $who was turned down. Pick again if that was a mistake."
            else "You asked to be $who. " +
                (if (link.role == Role.COACH) "An admin" else "Your coach") + " needs to approve it before you can see game plans.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        if (!rejected) {
            Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Check again") }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(onClick = onStartOver, modifier = Modifier.fillMaxWidth()) {
            Text(if (rejected) "Pick again" else "Cancel and pick again")
        }
        TextButton(onClick = onSignOut) { Text("Sign out (${link.email})") }
    }
}
