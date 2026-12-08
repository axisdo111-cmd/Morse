package com.morsepro.app

import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.morsepro.app.ui.MorseProScreen
import com.morsepro.app.ui.MorseProTheme

class MainActivity : ComponentActivity() {
    private val vm: MorseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fond sombre : icônes de la barre d'état et de navigation en clair.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { MorseProTheme { MorseProScreen(vm) } }
    }

    override fun onStart() {
        super.onStart()
        vm.setForeground(true)
    }

    override fun onStop() {
        // Coupe son, flash et lecture quand l'appli passe en arrière-plan.
        vm.setForeground(false)
        super.onStop()
    }
}
