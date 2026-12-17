package dev.bballmaps.presentation.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.Access
import org.koin.compose.viewmodel.koinViewModel

/** Email, then the 6-digit code sent to it. */
@Composable
fun SignInScreen(onSignedIn: (Access) -> Unit, vm: SignInViewModel = koinViewModel()) {
    val state by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(56.dp))
        Text("Game prep", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text(
            "Coaches build the plan for the next game. Players see their matchups.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        if (!state.codeSent) {
            OutlinedTextField(
                value = state.email,
                onValueChange = vm::setEmail,
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::sendCode, enabled = !state.busy && state.email.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(if (state.busy) "Sending…" else "Send me a code")
            }
        } else {
            Text("We sent a 6-digit code to ${state.email.trim()}.")
            state.devCode?.let { code ->
                Spacer(Modifier.height(10.dp))
                Text(
                    "Testing locally: no email is sent. Your code is $code",
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.code,
                onValueChange = vm::setCode,
                label = { Text("Code") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = { vm.verify(onSignedIn) }, enabled = !state.busy && state.code.length == 6, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.busy) "Checking…" else "Sign in")
            }
            TextButton(onClick = vm::sendCode, enabled = !state.busy) { Text("Send a new code") }
            TextButton(onClick = vm::changeEmail) { Text("Use a different email") }
        }
        state.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}
