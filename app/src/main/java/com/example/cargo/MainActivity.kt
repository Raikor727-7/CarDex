package com.example.cargo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.example.cargo.api.VehicleRecognitionService
import com.example.cargo.db.fb.FBDatabase
import com.example.cargo.ui.MainViewModel
import com.example.cargo.ui.MainViewModelFactory
import com.example.cargo.ui.nav.BottomNavBar
import com.example.cargo.ui.nav.BottomNavItem
import com.example.cargo.ui.nav.MainNavHost
import com.example.cargo.ui.theme.CarDexTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CarDexApp.mainCreated()

        enableEdgeToEdge()

        setContent {
            val fbDB = remember { FBDatabase() }
            val service = remember { VehicleRecognitionService() }
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(fbDB, service, applicationContext)
            )
            val navController = rememberNavController()

            CarDexTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "Olá, ${viewModel.user?.username ?: ""}!",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            actions = {
                                TextButton(
                                    onClick = {
                                        Firebase.auth.signOut()
                                    }
                                ) {
                                    Text("Sair")
                                }
                            }
                        )
                    },
                    bottomBar = {
                        val items = listOf(
                            BottomNavItem.CaptureButton,
                            BottomNavItem.CardexButton,
                            BottomNavItem.MapButton,
                            BottomNavItem.RankingButton
                        )
                        BottomNavBar(viewModel, items)
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        viewModel.cloudError?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        viewModel.infoMessage?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        if (viewModel.initialLoading) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f)) {
                                MainNavHost(navController = navController, viewModel = viewModel)

                                LaunchedEffect(viewModel.page) {
                                    navController.navigate(viewModel.page) {
                                        // Volta pilha de navegação até a página inicial (startDest).
                                        navController.graph.startDestinationRoute?.let {
                                            popUpTo(it) {
                                                saveState = true
                                            }
                                            restoreState = true
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        CarDexApp.mainDestroyed()
        super.onDestroy()
    }
}
