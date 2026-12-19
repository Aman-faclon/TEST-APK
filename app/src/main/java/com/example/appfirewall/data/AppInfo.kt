package com.example.appfirewall.data

data class AppInfo(
    val label: String,
    val packageName: String,
    val permissionCount: Int,
    val permissions: List<String>,
    val systemApp: Boolean,
    val protected: Boolean
)

data class ActivityEvent(val summary: String, val time: String)
data class Insight(val title: String, val detail: String, val severity: String)
