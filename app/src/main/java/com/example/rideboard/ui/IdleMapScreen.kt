package com.example.rideboard.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.rideboard.AppEvents
import com.example.rideboard.RideViewModel

@Composable
fun IdleMapScreen(
    rideViewModel: RideViewModel,
    onStart: () -> Unit
) {
    val context = LocalContext.current
    val position by AppEvents.lastPosition.collectAsState()
    val plannedRoute by rideViewModel.plannedRoute
    val routeRemaining by rideViewModel.routeRemaining
    var showTrace by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Surface(
                color = Color.Black,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            ) {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Green,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Démarrer l'activité")
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val p = position
            if (p == null) {
                Text(
                    "Recherche du signal GPS…",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                MapScreen(
                    latitude = p.latitude,
                    longitude = p.longitude,
                    direction = 3.1416 / 2.0,          // pas de cap à l'arrêt : flèche vers le nord
                    trackPoints = rideViewModel.trackPoints.value,
                    plannedRoute = plannedRoute,
                    showTrace = showTrace,
                    onToggleTrace = { showTrace = !showTrace },
                    isToggleBlocked = false,
                    modifier = Modifier.fillMaxSize(),
                    onNavClick = {
                        rideViewModel.toggleNav {
                            Toast.makeText(context, "Aucun parcours enregistré", Toast.LENGTH_SHORT).show()
                        }
                    },
                    routeRemaining = routeRemaining,
                    rideViewModel = rideViewModel
                )
            }
        }
    }
}