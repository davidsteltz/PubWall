package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.ai.configureAppCheck
import com.example.data.PendingTrialStroke
import com.example.ui.auth.AuthScreen
import com.example.ui.guest.GuestWallMode
import com.example.ui.guest.GuestWallScreen
import com.example.ui.theme.EtchWallTheme
import com.example.ui.wall.WallScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class UnauthRoute {
    WELCOME,
    TRY_NOW,
    WALL_GAZER
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            EtchWallTheme {
                EtchWallApp()
            }
        }
    }
}

@Composable
fun EtchWallApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var unauthRoute by remember { mutableStateOf(UnauthRoute.WELCOME) }
    var pendingTrialStrokes by remember { mutableStateOf<List<PendingTrialStroke>>(emptyList()) }
    var startSignedInGazerMode by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        when (unauthRoute) {
            UnauthRoute.WELCOME -> AuthScreen(
                onAuthSuccess = {
                    startSignedInGazerMode = false
                    currentUser = Firebase.auth.currentUser
                },
                onTryNow = {
                    unauthRoute = UnauthRoute.TRY_NOW
                },
                onWallGazer = {
                    unauthRoute = UnauthRoute.WALL_GAZER
                }
            )
            UnauthRoute.TRY_NOW -> GuestWallScreen(
                initialMode = GuestWallMode.TRY_NOW,
                trialStrokes = pendingTrialStrokes,
                onTrialStrokesChanged = { pendingTrialStrokes = it },
                onBackToWelcome = { unauthRoute = UnauthRoute.WELCOME },
                onSignedInFromGuest = { inGazer ->
                    startSignedInGazerMode = inGazer
                    unauthRoute = UnauthRoute.WELCOME
                    currentUser = Firebase.auth.currentUser
                }
            )
            UnauthRoute.WALL_GAZER -> GuestWallScreen(
                initialMode = GuestWallMode.WALL_GAZER,
                trialStrokes = pendingTrialStrokes,
                onTrialStrokesChanged = { pendingTrialStrokes = it },
                onBackToWelcome = { unauthRoute = UnauthRoute.WELCOME },
                onSignedInFromGuest = { inGazer ->
                    startSignedInGazerMode = inGazer
                    unauthRoute = UnauthRoute.WELCOME
                    currentUser = Firebase.auth.currentUser
                }
            )
        }
    } else {
        key(user.uid) {
            WallScreen(
                currentUserId = user.uid,
                initialDisplayName = user.displayName ?: "Wall Artist",
                initialWallGazerMode = startSignedInGazerMode,
                pendingTrialStrokes = pendingTrialStrokes,
                onTrialStrokesConsumed = { pendingTrialStrokes = emptyList() },
                onSignedOut = {
                    startSignedInGazerMode = false
                    unauthRoute = UnauthRoute.WELCOME
                    currentUser = null
                }
            )
        }
    }
}
