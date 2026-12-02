package com.example.cargo.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.cargo.ui.CapturePage
import com.example.cargo.ui.CardexPage
import com.example.cargo.ui.MainViewModel
import com.example.cargo.ui.MapPage
import com.example.cargo.ui.RankingPage

@Composable
fun MainNavHost(navController: NavHostController, modifier: Modifier = Modifier, viewModel: MainViewModel) {
    NavHost(navController, startDestination = Route.Capture) {
        composable<Route.Capture> { CapturePage(modifier = modifier, viewModel = viewModel) }
        composable<Route.Cardex> { CardexPage(modifier = modifier, viewModel = viewModel) }
        composable<Route.Map> { MapPage(modifier = modifier, viewModel = viewModel) }
        composable<Route.Ranking> { RankingPage(modifier = modifier, viewModel = viewModel) }
    }
}
