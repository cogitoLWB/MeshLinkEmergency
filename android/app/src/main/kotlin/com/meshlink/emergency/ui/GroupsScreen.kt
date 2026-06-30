package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

/** 文档 4.6 / 9 节：群组页面（MVP 占位，展示已加入群组） */
@Composable
fun GroupsScreen(vm: MeshViewModel, nav: NavController) {
    val status by vm.status.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("应急群组", style = MaterialTheme.typography.headlineSmall)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp)) {
                Text("附近匿名频道", style = MaterialTheme.typography.bodyLarge)
                Text("默认开启，广播求助与报平安", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card {
            Column(Modifier.padding(12.dp)) {
                Text("家庭应急组", style = MaterialTheme.typography.bodyLarge)
                Text("通过 NFC / 二维码邀请家人加入", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(
            "提示：在 NFC 页面创建邀请，让家人手机贴近即可离线入群。",
            style = MaterialTheme.typography.bodySmall,
        )
        Text("当前设备 ID：${vm.engine.deviceId.take(8)}…", style = MaterialTheme.typography.labelSmall)
        Text("公钥指纹：${vm.engine.publicKeyB64.take(12)}…", style = MaterialTheme.typography.labelSmall)
    }
}
