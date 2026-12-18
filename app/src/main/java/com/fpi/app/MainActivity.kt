package com.fpi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.fpi.app.ui.FpiRoot
import com.fpi.app.ui.theme.FpiColors
import com.fpi.app.ui.theme.FpiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FpiApp).container
        // Couleurs personnalisées chargées avant le premier affichage (lecture locale très rapide) pour éviter un flash.
        val initial = runBlocking { container.settings.themeColors.first() }
        FpiColors.apply(initial)
        setContent {
            // Chaque modification enregistrée est appliquée immédiatement à toute l'interface.
            LaunchedEffect(Unit) { container.settings.themeColors.collect { FpiColors.apply(it) } }
            FpiTheme { FpiRoot(container) }
        }
    }
}