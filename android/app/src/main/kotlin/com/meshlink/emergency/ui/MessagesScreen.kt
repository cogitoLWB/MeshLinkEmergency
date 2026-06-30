package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.meshlink.emergency.core.protocol.MeshJson
import com.meshlink.emergency.core.protocol.MessageEnvelope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

/** 文档 9.4 节：消息页面 */
@Composable
fun MessagesScreen(vm: MeshViewModel, nav: NavController) {
    val messages by vm.messages.collectAsState()
    var text by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("附近广播频道", style = MaterialTheme.typography.titleMedium)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 400.dp),
        ) {
            items(messages.reversed()) { env -> MessageCard(env) }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("输入文字") },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                if (text.isNotBlank()) { vm.sendText(text); text = "" }
            }) { Text("发送") }
        }
    }
}

@Composable
private fun MessageCard(env: MessageEnvelope) {
    val payload = runCatching {
        MeshJson.decodeFromString(JsonObject.serializer(), env.payload)
    }.getOrNull()
    val content = payload?.get("content")?.jsonPrimitive?.contentOrNullSafe() ?: ""
    val sosType = payload?.get("sosType")?.jsonPrimitive?.contentOrNullSafe()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (env.messageType == "sos" || env.messageType == "sos_voice")
                MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "[${env.messageType}] 来自 ${env.sourceId.takeLast(6)} · hop=${env.hopCount}",
                style = MaterialTheme.typography.labelSmall,
            )
            if (sosType != null) Text("类型：$sosType", style = MaterialTheme.typography.bodySmall)
            if (content.isNotBlank()) Text(content, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun JsonPrimitive.contentOrNullSafe(): String? = if (this.isString) this.content else null
