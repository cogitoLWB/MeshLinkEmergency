package com.meshlink.emergency.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.meshlink.emergency.R
import com.meshlink.emergency.core.protocol.SosType

/** 文档 9.2 节：SOS 页面 */
@Composable
fun SosScreen(vm: MeshViewModel, nav: NavController) {
    val context = LocalContext.current
    var content by remember { mutableStateOf("我被困，需要帮助") }
    var selectedType by remember { mutableStateOf(SosType.trapped) }
    var attachLocation by remember { mutableStateOf(true) }
    val lastResult by vm.lastResult.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.sos_title), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.sos_relay_notice), style = MaterialTheme.typography.bodySmall)

        // 求助类型选择
        val types = listOf(
            SosType.injured to R.string.sos_type_injured,
            SosType.trapped to R.string.sos_type_trapped,
            SosType.water to R.string.sos_type_water,
            SosType.medicine to R.string.sos_type_medicine,
            SosType.food to R.string.sos_type_food,
            SosType.family_lost to R.string.sos_type_family,
            SosType.other to R.string.sos_type_other,
        )
        types.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (t, label) ->
                    OutlinedButton(
                        onClick = { selectedType = t },
                        modifier = Modifier.weight(1f),
                        colors = if (selectedType == t) ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ) else ButtonDefaults.outlinedButtonColors(),
                    ) { Text(stringResource(label)) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("求助内容") },
            modifier = Modifier.fillMaxWidth(),
        )

        // 位置选项
        Text(stringResource(R.string.sos_attach_location))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { attachLocation = true }) {
                Text(if (attachLocation) stringResource(R.string.sos_loc_approximate) else stringResource(R.string.sos_loc_approximate))
            }
            OutlinedButton(onClick = { attachLocation = false }) {
                Text(stringResource(R.string.sos_loc_none))
            }
        }

        Button(
            onClick = {
                val loc = if (attachLocation) vm.lastKnownLocation(context) else null
                vm.sendSos(selectedType, content, loc)
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.sos_send_text)) }

        lastResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}
