package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.meshlink.emergency.R
import com.meshlink.emergency.engine.MeshEngine

/** 文档 9.1 节：首页 - 应急通信面板 */
@Composable
fun HomeScreen(vm: MeshViewModel, nav: NavController) {
    val context = LocalContext.current
    val status by vm.status.collectAsState()
    val lastResult by vm.lastResult.collectAsState()

    LaunchedEffect(Unit) { vm.startMesh(context) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.app_subtitle), style = MaterialTheme.typography.bodyMedium)

        StatusCard(status)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { vm.sendSafe() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.action_i_am_safe)) }
            Button(
                onClick = { nav.navigate("sos") },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.action_need_help)) }
        }

        OutlinedButton(onClick = { nav.navigate("messages") }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_send_message))
        }
        OutlinedButton(onClick = { nav.navigate("peers") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.People, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_nearby_people))
        }
        OutlinedButton(onClick = { nav.navigate("nfc") }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_nfc_join))
        }
        OutlinedButton(onClick = { nav.navigate("groups") }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_family_group))
        }

        val webRunning by vm.webPortalRunning.collectAsState()
        OutlinedButton(
            onClick = { if (webRunning) vm.stopWebPortal(context) else vm.startWebPortal(context) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (webRunning) stringResource(R.string.web_portal_stop) else stringResource(R.string.web_portal_start))
        }
        if (webRunning) {
            Text(stringResource(R.string.web_portal_hint), style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider()
        Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodySmall)

        lastResult?.let {
            Card(colors = CardDefaults.cardColors()) {
                Text(it, modifier = Modifier.padding(12.dp))
            }
        }
    }
}

@Composable
private fun StatusCard(status: MeshEngine.EngineStatus) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${stringResource(R.string.status_offline_on)}：${if (status.scanning) "✓" else "✗"}")
            Text("${stringResource(R.string.nearby_devices)}：${status.peerCount}")
            Text("${stringResource(R.string.connected_devices)}：${status.connectedCount}")
            Text("${stringResource(R.string.can_relay)}：${if (status.canRelay) "是" else "否"}")
            Text("${stringResource(R.string.battery)}：${status.batteryLevel}%")
            Text("${stringResource(R.string.power_mode)}：${status.powerMode}")
        }
    }
}
