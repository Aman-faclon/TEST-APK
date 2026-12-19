package com.example.appfirewall

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.appfirewall.data.AppInfo
import com.example.appfirewall.data.AppRepository
import com.example.appfirewall.firewall.LocalVpnService
import com.example.appfirewall.ui.FirewallViewModel

class MainActivity : ComponentActivity() {
    private var pendingStart: (() -> Unit)? = null
    private val vpnPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) pendingStart?.invoke()
        pendingStart = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = AppRepository(applicationContext)
        setContent {
            MaterialTheme {
                val vm: FirewallViewModel = viewModel(factory = FirewallViewModel.factory(repository))
                FirewallScreen(
                    vm = vm,
                    onStartVpn = {
                        val prepare = VpnService.prepare(this)
                        if (prepare == null) {
                            startService(Intent(this, LocalVpnService::class.java).setAction(LocalVpnService.ACTION_START))
                        } else {
                            pendingStart = {
                                startService(Intent(this, LocalVpnService::class.java).setAction(LocalVpnService.ACTION_START))
                            }
                            vpnPermission.launch(prepare)
                        }
                    },
                    onStopVpn = {
                        startService(Intent(this, LocalVpnService::class.java).setAction(LocalVpnService.ACTION_STOP))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FirewallScreen(
    vm: FirewallViewModel,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit
) {
    val apps by vm.apps.collectAsState()
    val events by vm.events.collectAsState()
    val vpnActive by vm.vpnActive.collectAsState()
    val insights by vm.insights.collectAsState()
    var tab by remember { mutableStateOf(0) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("App Firewall AI") })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Apps") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Intelligence") })
                Tab(tab == 2, { tab = 2 }, text = { Text("Activity") })
            }
            when (tab) {
                0 -> {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (vpnActive) "VPN active — selected apps are routed through the local tunnel"
                            else "VPN inactive",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onStartVpn, enabled = !vpnActive) { Text("Start protection") }
                            OutlinedButton(onClick = onStopVpn, enabled = vpnActive) { Text("Stop") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Choose apps to route through the VPN. Apps not selected bypass it; they are NOT blocked.")
                    }
                    LazyColumn {
                        items(apps, key = { it.packageName }) { app ->
                            AppRow(
                                app = app,
                                onProtect = { vm.setProtected(app.packageName, it) }
                            )
                        }
                    }
                }
                1 -> LazyColumn(Modifier.padding(16.dp)) {
                    item { Text("On-device analysis", style = MaterialTheme.typography.titleLarge) }
                    item { Text("The local engine flags permission combinations and observed metadata patterns. It does not inspect encrypted message contents.") }
                    items(insights) { insight ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(insight.title, style = MaterialTheme.typography.titleMedium)
                                Text(insight.detail)
                                Text("Severity: ${insight.severity}")
                            }
                        }
                    }
                    item { Text("Cloud AI is an optional future integration. No app inventory or traffic data is uploaded in this build.") }
                }
                else -> LazyColumn(Modifier.padding(16.dp)) {
                    item { Text("Recent local activity", style = MaterialTheme.typography.titleLarge) }
                    if (events.isEmpty()) item { Text("No VPN packet observations yet.") }
                    items(events) { event ->
                        ListItem(
                            headlineContent = { Text(event.summary) },
                            supportingContent = { Text(event.time) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onProtect: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(app.label) },
        supportingContent = {
            Column {
                Text(app.packageName)
                Text("Permissions: ${app.permissionCount} • ${if (app.systemApp) "System" else "User app"}")
            }
        },
        trailingContent = {
            Column {
                Text(if (app.protected) "Protected" else "Bypass")
                Switch(checked = app.protected, onCheckedChange = onProtect)
            }
        }
    )
    HorizontalDivider()
}
