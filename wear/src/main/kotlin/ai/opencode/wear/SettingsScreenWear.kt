package ai.opencode.wear

import ai.opencode.server.OpenCodeServer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

/** The watch's copy of the server address and credentials. */
@Composable
fun SettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val existing = remember { WearConfig.server(context) }
    var url by remember { mutableStateOf(existing?.url.orEmpty()) }
    var username by remember { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }

    fun save() {
        val address = url.trim()
        if (!address.startsWith("http://") && !address.startsWith("https://")) {
            message = resources.getString(R.string.wear_settings_invalid)
            return
        }
        WearConfig.save(
            context,
            OpenCodeServer(
                url = address,
                username = username.trim(),
                password = password,
                name = existing?.name,
            ),
        )
        navController.popBackStack()
    }

    WearScreen {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader { Text(text = stringResource(R.string.wear_settings_title), textAlign = TextAlign.Center) }
            }
            existing?.let { server ->
                item {
                    Text(
                        text = stringResource(R.string.wear_settings_connected, server.displayName),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item {
                WearField(label = stringResource(R.string.wear_settings_url), value = url, onValueChange = { url = it })
            }
            item {
                WearField(label = stringResource(R.string.wear_settings_username), value = username, onValueChange = { username = it })
            }
            item {
                WearField(
                    label = stringResource(R.string.wear_settings_password),
                    value = password,
                    onValueChange = { password = it },
                    isPassword = true,
                )
            }
            item {
                Button(
                    onClick = ::save,
                    label = { Text(stringResource(R.string.wear_settings_save)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            message?.let { text ->
                item { Text(text = text, textAlign = TextAlign.Center) }
            }
            if (existing != null) {
                item {
                    Button(
                        onClick = {
                            WearConfig.clear(context)
                            navController.popBackStack()
                        },
                        label = { Text(stringResource(R.string.wear_settings_disconnect)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** A labelled text field sized for a watch. */
@Composable
fun WearField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isPassword: Boolean = false,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = if (isPassword) ImeAction.Done else ImeAction.Next),
            )
        }
    }
}
