package com.example.appfirewall.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.appfirewall.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class FirewallViewModel(private val repository: AppRepository) : ViewModel() {
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps
    private val _events = MutableStateFlow<List<ActivityEvent>>(emptyList())
    val events: StateFlow<List<ActivityEvent>> = _events
    private val _vpnActive = MutableStateFlow(false)
    val vpnActive: StateFlow<Boolean> = _vpnActive
    private val _insights = MutableStateFlow<List<Insight>>(emptyList())
    val insights: StateFlow<List<Insight>> = _insights

    init { refresh() }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val installed = repository.installedApps()
            _apps.value = installed
            _insights.value = LocalIntelligence.analyze(installed)
        }
    }

    fun setProtected(packageName: String, enabled: Boolean) {
        repository.setProtected(packageName, enabled)
        refresh()
    }

    companion object {
        fun factory(repo: AppRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FirewallViewModel(repo) as T
        }
    }
}

object LocalIntelligence {
    fun analyze(apps: List<AppInfo>): List<Insight> {
        val output = mutableListOf<Insight>()
        apps.forEach { app ->
            val sensitive = app.permissions.filter {
                it.contains("CAMERA") || it.contains("RECORD_AUDIO") ||
                it.contains("ACCESS_FINE_LOCATION") || it.contains("READ_CONTACTS") ||
                it.contains("READ_SMS") || it.contains("READ_CALL_LOG")
            }
            if (sensitive.isNotEmpty()) {
                output += Insight(
                    "${app.label}: sensitive permissions declared",
                    "Manifest requests: ${sensitive.joinToString { it.substringAfterLast('.') }}. A declared permission does not prove the app used it or behaved maliciously.",
                    "Review"
                )
            }
            if (app.protected) {
                output += Insight(
                    "${app.label}: VPN protection selected",
                    "This app will be routed through the local VPN after you start protection. This is traffic routing, not a guarantee that every data transfer is blocked or understood.",
                    "Info"
                )
            }
        }
        if (output.isEmpty()) output += Insight(
            "No initial indicators",
            "No selected permission indicators were found. This is not a malware verdict; deeper analysis requires runtime evidence and trusted reputation sources.",
            "Info"
        )
        return output
    }
}
