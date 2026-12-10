package com.example

import android.content.Intent
import android.net.Uri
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
import com.example.data.PerformanceSettings
import com.example.ui.guest.GuestWallMode
import com.example.ui.guest.GuestWallScreen
import com.example.ui.theme.EtchWallTheme
import com.example.ui.wall.WallScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

data class DeepLinkSpot(
    val x: Float,
    val y: Float,
    val zoom: Float,
    val token: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private var incomingDeepLinkSpot by mutableStateOf<DeepLinkSpot?>(null)
    private var incomingStudioInviteCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        parseSpotDeepLink(intent?.data)?.let { incomingDeepLinkSpot = it }
        parseStudioInviteDeepLink(intent?.data)?.let { incomingStudioInviteCode = it }
        enableEdgeToEdge()
        setContent {
            EtchWallTheme {
                EtchWallApp(
                    deepLinkSpot = incomingDeepLinkSpot,
                    onConsumeDeepLinkSpot = { consumed ->
                        if (incomingDeepLinkSpot?.token == consumed.token) {
                            incomingDeepLinkSpot = null
                        }
                    },
                    studioInviteCode = incomingStudioInviteCode,
                    onConsumeStudioInviteCode = { incomingStudioInviteCode = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseSpotDeepLink(intent.data)?.let { incomingDeepLinkSpot = it }
        parseStudioInviteDeepLink(intent.data)?.let { incomingStudioInviteCode = it }
    }

    companion object {
        internal fun parseSpotDeepLink(uri: Uri?): DeepLinkSpot? {
            if (uri == null) return null
            val rawX = uri.getQueryParameter("x")?.toFloatOrNull() ?: return null
            val rawY = uri.getQueryParameter("y")?.toFloatOrNull() ?: return null
            val rawZ = uri.getQueryParameter("z")?.toFloatOrNull() ?: 1f
            if (!rawX.isFinite() || !rawY.isFinite() || !rawZ.isFinite()) return null
            return DeepLinkSpot(
                x = rawX.coerceIn(-950_000f, 950_000f),
                y = rawY.coerceIn(-950_000f, 950_000f),
                zoom = rawZ.coerceIn(0.2f, 6.0f)
            )
        }

        internal fun parseStudioInviteDeepLink(uri: Uri?): String? {
            if (uri == null) return null
            val raw = uri.getQueryParameter("studioInvite")
                ?: uri.getQueryParameter("invite")
                ?: return null
            val clean = raw.trim().uppercase().filter { it.isLetterOrDigit() }
            return clean.takeIf { it.length in 6..16 }
        }
    }
}

@Composable
fun EtchWallApp(
    deepLinkSpot: DeepLinkSpot? = null,
    onConsumeDeepLinkSpot: (DeepLinkSpot) -> Unit = {},
    studioInviteCode: String? = null,
    onConsumeStudioInviteCode: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val localStore = remember(context) { LocalDeviceWallStore(context.applicationContext) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingLocalStrokesToSync by remember { mutableStateOf<List<PendingTrialStroke>>(emptyList()) }
    var startSignedInGazerMode by remember { mutableStateOf(false) }
    var performanceSettings by remember { mutableStateOf(localStore.loadPerformanceSettings()) }

    val updatePerformanceSettings: (PerformanceSettings) -> Unit = { next ->
        performanceSettings = next
        localStore.savePerformanceSettings(next)
    }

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
            performanceSettings = performanceSettings,
            onUpdatePerformanceSettings = updatePerformanceSettings,
            deepLinkSpot = deepLinkSpot,
            onConsumeDeepLinkSpot = onConsumeDeepLinkSpot,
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
                performanceSettings = performanceSettings,
                onUpdatePerformanceSettings = updatePerformanceSettings,
                deepLinkSpot = deepLinkSpot,
                onConsumeDeepLinkSpot = onConsumeDeepLinkSpot,
                incomingStudioInviteCode = studioInviteCode,
                onConsumeStudioInviteCode = onConsumeStudioInviteCode,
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
