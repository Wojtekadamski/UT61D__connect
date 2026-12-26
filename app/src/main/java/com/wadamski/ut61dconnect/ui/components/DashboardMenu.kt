package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class DashboardAction(val title: String, val description: String, val onClick: () -> Unit)
data class DashboardSection(val title: String, val actions: List<DashboardAction>)

/** One discoverable, scrollable menu instead of several tiny dropdowns. */
@Composable
fun DashboardMenu(sections: List<DashboardSection>, onDismiss: () -> Unit) {
    SecondaryPanel("Więcej",onDismiss) {
        LazyColumn(Modifier.fillMaxSize(),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(sections) { section ->
                Text(section.title,modifier = Modifier.padding(start = 16.dp,top = 12.dp,bottom = 4.dp),
                    color = MaterialTheme.colorScheme.primary,fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge)
                section.actions.forEach { action ->
                    ListItem(
                        headlineContent = { Text(action.title,fontWeight = FontWeight.Medium) },
                        supportingContent = { Text(action.description) },
                        trailingContent = { Text("›",color = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.fillMaxWidth().clickable { onDismiss(); action.onClick() })
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun SecondaryPanel(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp),shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text(title,style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                HorizontalDivider()
                Box(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) { content() }
            }
        }
    }
}
