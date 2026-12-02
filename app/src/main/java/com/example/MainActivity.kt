package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.ai.configureAppCheck
import com.example.auth.attemptAutoSignIn
import com.example.data.LocalDeviceWallStore
import com.example.data.PendingTrialStroke
import com.example.ui.guest.GuestWallMode
import com.example.ui.guest.GuestWallScreen
import com.example.ui.theme.EtchWallTheme
import com.example.ui.wall.WallScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val localStore = remember(context) { LocalDeviceWallStore(context.applicationContext) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingLocalStrokesToSync by remember { mutableStateOf<List<PendingTrialStroke>>(emptyList()) }
    var startSignedInGazerMode by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (nextUser != null) {
                pendingLocalStrokesToSync = localStore.getUnpublishedStrokes()
            }
            currentUser = nextUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    // Silently restore an existing authorized Google session if available,
    // without ever blocking users who prefer on-device mode.
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    pendingLocalStrokesToSync = localStore.getUnpublishedStrokes()
                    currentUser = Firebase.auth.currentUser
                },
                onUnauthenticated = { /* Stay seamlessly in on-device cookie mode */ },
                scope = scope
            )
        } else {
            pendingLocalStrokesToSync = localStore.getUnpublishedStrokes()
        }
    }

    val user = currentUser
    if (user == null) {
        GuestWallScreen(
            localStore = localStore,
            initialMode = GuestWallMode.TRY_NOW,
            onSignedInFromGuest = { inGazer ->
                startSignedInGazerMode = inGazer
                pendingLocalStrokesToSync = localStore.getUnpublishedStrokes()
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            WallScreen(
                currentUserId = user.uid,
                initialDisplayName = com.example.data.ArtistNameFormatter.toFirstNameLastInitial(user.displayName),
                initialWallGazerMode = startSignedInGazerMode,
                pendingTrialStrokes = pendingLocalStrokesToSync,
                onTrialStrokesConsumed = { publishedIds ->
                    localStore.markStrokesPublished(publishedIds)
                    pendingLocalStrokesToSync = emptyList()
                },
                onSignedOut = {
                    startSignedInGazerMode = false
                    pendingLocalStrokesToSync = emptyList()
                    currentUser = null
                }
            )
        }
    }
}
