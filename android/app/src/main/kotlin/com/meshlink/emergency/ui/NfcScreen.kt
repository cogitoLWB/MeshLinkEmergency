package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.meshlink.emergency.R

/** 文档 9.5 节：NFC 入群页面 */
@Composable
fun NfcScreen(vm: MeshViewModel, nav: NavController) {
    val invite by vm.nfcInvite.collectAsState()
    var groupName by remember { mutableStateOf("家庭应急组") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.nfc_invite_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.nfc_invite_hint), style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = groupName,
            onValueChange = { groupName = it },
            label = { Text("群组名称") },
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { vm.createNfcInvite(groupName) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.nfc_invite_create)) }

        OutlinedButton(onClick = { /* TODO: 跳转二维码生成 */ }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.nfc_qr_fallback))
        }

        invite?.let { inv ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("群组：${inv.groupName}")
                    Text("类型：${inv.groupType.name}")
                    Text("群组 ID：${inv.groupId.take(8)}…")
                    Text("邀请 token：${inv.inviteToken.take(8)}…")
                    Text("过期：${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(inv.expiresAt))}")
                    Text("把两台手机靠近即可让对方加入。", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
