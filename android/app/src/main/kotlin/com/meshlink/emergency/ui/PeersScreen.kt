package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.meshlink.emergency.R
import com.meshlink.emergency.core.models.PeerInfo
import com.meshlink.emergency.core.models.signalLevel

/** 文档 9.3 节：附近设备页面 */
@Composable
fun PeersScreen(vm: MeshViewModel, nav: NavController) {
    val peers by vm.peers.collectAsState()
    val status by vm.status.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${stringResource(R.string.nearby_devices)}：${status.peerCount}", style = MaterialTheme.typography.titleMedium)
        Text("${stringResource(R.string.connected_devices)}：${status.connectedCount}")

        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(peers) { peer -> PeerCard(peer) }
        }
    }
}

@Composable
private fun PeerCard(peer: PeerInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "临时用户 ${peer.peerId.takeLast(4)}" +
                    (peer.displayName?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "信号 ${signalLevel(peer.signalStrength)} · " +
                    "电量 ${peer.batteryLevel ?: "?"}% · " +
                    "中继 ${if (peer.canRelay) "是" else "否"}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
