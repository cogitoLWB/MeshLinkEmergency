package com.meshlink.emergency.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.meshlink.emergency.MeshLinkApp
import com.meshlink.emergency.ui.theme.MeshLinkTheme

class MainActivity : ComponentActivity() {

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* 结果忽略，UI 中按 missingPermissions 重新检查 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MeshLinkApp
        setContent {
            MeshLinkTheme {
                val vm = remember { MeshViewModel(app) }
                LaunchedEffect(Unit) {
                    val missing = vm.missingPermissions(this@MainActivity)
                    if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray())
                }
                AppScaffold(vm)
            }
        }
    }
}

@Composable
private fun AppScaffold(vm: MeshViewModel) {
    val navController = rememberNavController()
    Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(inner),
        ) {
            composable("home") { HomeScreen(vm, navController) }
            composable("sos") { SosScreen(vm, navController) }
            composable("peers") { PeersScreen(vm, navController) }
            composable("messages") { MessagesScreen(vm, navController) }
            composable("nfc") { NfcScreen(vm, navController) }
            composable("groups") { GroupsScreen(vm, navController) }
        }
    }
}
