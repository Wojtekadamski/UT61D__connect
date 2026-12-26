package com.wadamski.ut61dconnect.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun UpdateDialog(
    state: UpdateState,
    installedVersion: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    betaChannel: Boolean = false
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aktualizacje") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Zainstalowana wersja: " + installedVersion)
                Text("Kanał: " + if (betaChannel) "Beta i stabilny" else "Stabilny")
                when (state) {
                    UpdateState.Idle -> Text("Sprawdź dostępność aktualizacji.")
                    UpdateState.Checking -> {
                        Text("Sprawdzanie GitHub Releases…")
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    UpdateState.Current -> Text("Nie ma nowszego wydania w wybranym kanale. Wyłączenie bety nie instaluje starszej wersji.")
                    is UpdateState.Available -> {
                        Text("Dostępna wersja: " + state.release.versionName)
                        if (state.release.isBeta) Text("Wydanie eksperymentalne: może zawierać błędy. Przed instalacją wyeksportuj ważne pomiary.")
                        if (state.compatible) Text("Pobierz aktualizację. Instalację potwierdzisz w systemie Android; zapisane dane zostaną zachowane. Przed instalacją zapisz bieżącą serię.")
                        else Text("Ta instalacja ma inny podpis niż wydanie GitHub. Nie można jej zaktualizować w miejscu. Przed przejściem na wydanie GitHub wyeksportuj pomiary.")
                    }
                    is UpdateState.Downloading -> {
                        Text("Pobieranie: " + state.percent + "%")
                        LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    is UpdateState.Ready -> Text("Aktualizacja " + state.release.versionName + " pobrana i zweryfikowana. Wybierz Zainstaluj. Jeśli Android poprosi o zezwolenie z tego źródła, włącz je i wróć do tego ekranu.")
                    is UpdateState.Error -> Text("Nie udało się sprawdzić lub pobrać aktualizacji. " + state.message)
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> if (state.compatible) {
                    TextButton(onClick = onDownload) { Text("Pobierz") }
                } else {
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Wojtekadamski/UT61D__connect/releases/tag/" + state.release.tag)))
                    }) { Text("GitHub") }
                }
                is UpdateState.Ready -> TextButton(onClick = { installUpdate(context, state.file) }) { Text("Zainstaluj") }
                UpdateState.Idle, UpdateState.Current, is UpdateState.Error -> TextButton(onClick = onCheck) { Text("Sprawdź") }
                else -> Unit
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}

private fun installUpdate(context: Context, file: File) {
    try {
        require(file.isFile) { "Pobrany plik został usunięty. Sprawdź aktualizację ponownie." }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    } catch (e: Exception) {
        Toast.makeText(context, e.message ?: "Nie można uruchomić instalatora.", Toast.LENGTH_LONG).show()
    }
}
