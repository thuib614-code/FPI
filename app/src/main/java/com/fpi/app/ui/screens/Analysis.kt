package com.fpi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.assistant.AssistantContext
import com.fpi.engine.assistant.AssistantEngine
import com.fpi.engine.heatmap.HeatmapEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AnalysisViewModel(private val c: AppContainer) : ViewModel() {
    var thinking by mutableStateOf(false); private set

    fun ask(question: String) = viewModelScope.launch {
        val q = question.trim(); if (q.isBlank()) return@launch
        val s = c.snapshot.value ?: return@launch
        c.repo.addChat(true, q, "Toi")
        thinking = true
        val ctx = AssistantContext(s.ctx, s.history, s.progress, s.readinessToday, s.heatmaps.firstOrNull()?.let { HeatmapEngine.analyze(it) })
        val reply = c.ai.ask(q, ctx)
        c.repo.addChat(false, reply.text, reply.source)
        thinking = false
    }

    fun clear() = viewModelScope.launch { c.repo.clearChat() }
}

@Composable
fun AnalysisScreen(container: AppContainer, nav: NavHostController) {
    val vm = fpiViewModel { AnalysisViewModel(container) }
    val chat by container.repo.chat.collectAsStateWithLifecycle(emptyList())
    val snap by container.snapshot.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(chat.size, vm.thinking) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size + 1) }

    Scaffold(
        topBar = {
            FpiTopBar("Assistant FPI") {
                if (chat.isNotEmpty()) IconButton(onClick = vm::clear) { Icon(Icons.Default.DeleteSweep, "Effacer la conversation") }
            }
        },
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().imePadding().padding(10.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistantEngine.EXAMPLES.forEach { q -> SuggestionChip(onClick = { vm.ask(q) }, label = { Text(q, maxLines = 1) }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(input, { input = it.take(500) }, placeholder = { Text("Pose ta question à l'assistant…") }, modifier = Modifier.weight(1f), maxLines = 3)
                        Spacer(Modifier.width(6.dp))
                        FilledIconButton(onClick = { vm.ask(input); input = "" }, enabled = input.isNotBlank() && !vm.thinking) { Icon(Icons.AutoMirrored.Filled.Send, "Envoyer") }
                    }
                }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        LazyColumn(Modifier.padding(pad), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val s = snap
                HeroCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = FpiColors.Light)
                        Spacer(Modifier.width(8.dp))
                        Text("Analyse intelligente", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill("Sur l'appareil", FpiColors.Light)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(s?.latestAnalysis?.summary ?: "Simule un match pour obtenir ta première analyse.", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
                    s?.latestAnalysis?.let { a ->
                        Spacer(Modifier.height(8.dp))
                        a.weaknesses.take(3).forEach { w -> Text("• À travailler : ${w.metric.label} (${com.fpi.engine.util.n10(w.score)})", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall) }
                        s.latest?.let { l -> TextButton(onClick = { nav.navigate(Routes.matchReport(l.match.id)) }) { Text("Voir le rapport complet", color = Color.White) } }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Les chiffres sont calculés par le moteur statistique FPI ; l'assistant les interprète. Il distingue statistiques, interprétations et hypothèses.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            items(chat, key = { it.id }) { m -> ChatBubble(m.text, m.fromUser, m.source) }
            if (vm.thinking) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Analyse en cours…") } }
        }
    }
}

@Composable
private fun ChatBubble(text: String, fromUser: Boolean, source: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 330.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (fromUser) 4.dp else 18.dp, if (fromUser) 18.dp else 4.dp))
                .background(if (fromUser) FpiColors.Primary else Color.White).padding(12.dp)
        ) {
            if (!fromUser) Text(source.uppercase(), style = MaterialTheme.typography.labelSmall, color = FpiColors.Primary)
            val lines = text.lines()
            lines.forEach { l ->
                val isHeader = !fromUser && l.isNotBlank() && l == l.uppercase() && l.any { it.isLetter() } && !l.startsWith("•")
                Text(l, color = if (fromUser) Color.White else if (isHeader) FpiColors.Deep else FpiColors.Anthracite,
                    style = if (isHeader) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    modifier = if (isHeader) Modifier.padding(top = 4.dp) else Modifier)
            }
        }
    }
}
