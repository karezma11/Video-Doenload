package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.videohook.R
import app.videohook.lan.Computer
import app.videohook.lan.Lan
import app.videohook.lan.LanView
import app.videohook.lan.Login

class NetworkActions(
    /** An address, or null for the way back to the videos. */
    val onOpen: (String?) -> Unit = {},
    val onLook: () -> Unit = {},
    /** What somebody typed for a computer. */
    val onManual: (String) -> Unit = {},
    val onForget: (Computer) -> Unit = {},
    val onLogin: (Login) -> Unit = {},
    /** The files of a folder that can be played, and where to start. */
    val onPlay: (List<Lan.Entry>, Int) -> Unit = { _, _ -> },
)

/** Computers around, and what they share. [name] belongs to the one that is open. */
@Composable
fun NetworkPage(view: LanView, known: List<Computer>, name: String, padding: PaddingValues, actions: NetworkActions) {
    if (view.address == null) ComputerList(view, known, padding, actions) else SharedFolder(view, view.address, name, padding, actions)
}

@Composable
private fun ComputerList(view: LanView, known: List<Computer>, padding: PaddingValues, actions: NetworkActions) {
    var typing by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.network_title)
    val hint = stringResource(R.string.network_hint)
    val new = remember(view.found, known) { view.found.filter { found -> known.none { it.host == found.host } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        opened(title, hint, { actions.onOpen(null) }) { MoreMenu(listOf(R.string.network_manual to { typing = true })) }
        computers(R.string.network_known, known, actions, forget = true)
        computers(R.string.network_found, new, actions, forget = false)
        item(key = "state") {
            when {
                view.looking -> Column(
                    Modifier.column().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(stringResource(R.string.network_looking), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                else -> Column(Modifier.column().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (new.isEmpty() && known.isEmpty()) EmptyText(stringResource(R.string.network_none))
                    TextButton(actions.onLook, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.network_again)) }
                }
            }
        }
    }
    if (typing) {
        AddressDialog(onClose = { typing = false }) {
            typing = false
            actions.onManual(it)
        }
    }
}

private fun LazyListScope.computers(title: Int, computers: List<Computer>, actions: NetworkActions, forget: Boolean) {
    if (computers.isEmpty()) return
    item(key = "title $title") { Heading(stringResource(title)) }
    items(computers, key = { "${it.host} $title" }) { computer ->
        LineRow(
            computer.name, computer.host.takeIf { it != computer.name }, R.drawable.ic_computer, onClick = { actions.onOpen(Lan.address(computer.host).toString()) },
            menu = if (forget) listOf(R.string.network_forget to { actions.onForget(computer) }) else emptyList(),
        )
    }
}

@Composable
private fun SharedFolder(view: LanView, address: String, name: String, padding: PaddingValues, actions: NetworkActions) {
    val path = remember(address) { address.toUri().pathSegments }
    val entries = view.entries
    val files = remember(entries) { entries.orEmpty().filter { !it.isFolder } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        opened(path.lastOrNull() ?: name, if (path.isEmpty()) "" else facts(name, path.dropLast(1).lastOrNull()), { actions.onOpen(address.toUri().let { if (path.isEmpty()) "" else Lan.folderOf(it).toString() }) })
        when {
            view.problem == LanView.Problem.LOGIN -> item(key = "login") { LoginForm(actions.onLogin) }
            view.problem != null -> item(key = "problem") {
                Column(Modifier.column(), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyText(stringResource(R.string.network_unreachable))
                    TextButton({ actions.onOpen(address) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.retry)) }
                }
            }

            entries == null -> item(key = "loading") {
                Box(Modifier.column().padding(56.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
            }

            entries.isEmpty() -> item(key = "empty") { EmptyText(stringResource(R.string.network_empty)) }
            else -> itemsIndexed(entries, key = { _, entry -> "${entry.isFolder} ${entry.name}" }) { _, entry ->
                if (entry.isFolder) {
                    LineRow(entry.name, null, R.drawable.ic_folder, onClick = { actions.onOpen(address.toUri().buildUpon().appendPath(entry.name).build().toString()) })
                } else {
                    LineRow(
                        entry.name.substringBeforeLast('.'), facts("\u2066${entry.name.substringAfterLast('.').uppercase()}\u2069", sizeText(LocalResources.current, entry.bytes)),
                        if (Lan.isSound(entry.name)) R.drawable.ic_note else R.drawable.ic_video, onClick = { actions.onPlay(files, files.indexOf(entry)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LineRow(name: String, about: String?, icon: Int, onClick: () -> Unit, menu: List<Pair<Int, () -> Unit>> = emptyList()) =
    PictureRow(null, icon, name, about, end = { if (menu.isNotEmpty()) MoreMenu(menu) }, onClick = onClick)

@Composable
private fun LoginForm(onLogin: (Login) -> Unit) = Column(Modifier.column().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    var user by rememberSaveable { mutableStateOf("") }
    // Doesn't survive the app, so that it isn't written down anywhere.
    var password by remember { mutableStateOf("") }
    Text(stringResource(R.string.network_login), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr)
    OutlinedTextField(
        user, { user = it }, Modifier.fillMaxWidth(), textStyle = style, label = { Text(stringResource(R.string.network_user)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    )
    OutlinedTextField(
        password, { password = it }, Modifier.fillMaxWidth(), textStyle = style, label = { Text(stringResource(R.string.network_password)) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    Button({ onLogin(Login(user.trim(), password)) }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = user.isNotBlank(), shape = RoundedCornerShape(14.dp)) {
        Text(stringResource(R.string.network_enter), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AddressDialog(onClose: () -> Unit, onOpen: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.network_manual), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.network_manual_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = { TextButton({ onOpen(text) }, enabled = Lan.host(text) != null) { Text(stringResource(R.string.network_open)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
