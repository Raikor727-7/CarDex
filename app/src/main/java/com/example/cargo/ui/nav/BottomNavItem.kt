package com.example.cargo.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Capture : Route

    @Serializable
    data object Cardex : Route

    @Serializable
    data object Map : Route

    @Serializable
    data object Ranking : Route
}

sealed class BottomNavItem(val title: String, val icon: ImageVector, val route: Route) {
    data object CaptureButton :
        BottomNavItem("Registrar", Icons.Default.Add, Route.Capture)
    data object CardexButton :
        BottomNavItem("Coleção", Icons.Default.Search, Route.Cardex)
    data object MapButton :
        BottomNavItem("Mapa", Icons.Default.Place, Route.Map)
    data object RankingButton :
        BottomNavItem("Ranking", Icons.Default.Star, Route.Ranking)
}
