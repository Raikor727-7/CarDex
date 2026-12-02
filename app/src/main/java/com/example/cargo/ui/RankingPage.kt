package com.example.cargo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cargo.model.WEEKLY_BONUS
import com.example.cargo.util.Week
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RankingPage(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    val general = viewModel.ranking
    val weekly = viewModel.weeklyRanking
    val weekId = Week.id()
    val weekEndMillis = Week.endMillis()
    val currentUid = viewModel.user?.uid.orEmpty()
    val loading = viewModel.rankingLoading
    val errorMessage = viewModel.rankingError
    var showWeekly by remember { mutableStateOf(true) }
    val entries = if (showWeekly) weekly else general
    val myRank = if (showWeekly) viewModel.myWeeklyRank else viewModel.myRank
    val inTop = entries.any { it.uid == currentUid }
    val endText = remember(weekEndMillis) {
        SimpleDateFormat("dd/MM 'às' HH:mm", Locale("pt", "BR")).format(Date(weekEndMillis))
    }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Ranking", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { viewModel.refreshRanking() }, enabled = !loading) { Text("Atualizar") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showWeekly, onClick = { showWeekly = true }, label = { Text("Semanal") })
            FilterChip(selected = !showWeekly, onClick = { showWeekly = false }, label = { Text("Geral") })
        }
        if (showWeekly) {
            Text(
                "Semana $weekId · encerra em $endText. Bônus: " +
                    WEEKLY_BONUS.mapIndexed { i, b -> "#${i + 1} +$b" }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            Text(
                "Pontos de todos os tempos.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (loading) Text("Carregando classificação…", modifier = Modifier.padding(top = 12.dp))
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        if (!loading && entries.isEmpty() && errorMessage == null) {
            Text(
                if (showWeekly) "Ninguém pontuou nesta semana ainda." else "Ainda não há ranking.",
                modifier = Modifier.padding(top = 16.dp)
            )
        }
        LazyColumn(Modifier.weight(1f).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(entries, key = { _, entry -> entry.uid }) { index, entry ->
                val mine = entry.uid == currentUid
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("#${index + 1}  @${entry.username}", fontWeight = FontWeight.Bold)
                        Text("${entry.points} pts")
                    }
                }
            }
        }
        if (!inTop && !loading && errorMessage == null) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (myRank != null) {
                        Text("#${myRank.position}  @${viewModel.user?.username.orEmpty()}", fontWeight = FontWeight.Bold)
                        Text("${myRank.points} pts")
                    } else {
                        Text(
                            if (showWeekly) "Você ainda não pontuou nesta semana." else "Sua posição não está disponível.",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
