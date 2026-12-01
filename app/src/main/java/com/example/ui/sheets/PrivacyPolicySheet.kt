package com.example.ui.sheets

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.TerracottaPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicySheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val externalUrl = stringResource(R.string.privacy_policy_url).trim()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("privacy_policy_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        tint = TerracottaPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.privacy_policy_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                        Text(
                            text = stringResource(R.string.privacy_policy_effective_date),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                PrivacySectionCard(
                    heading = "1. Optional Sign-In & On-Device Storage",
                    body = "Google Sign-In is completely optional in PubWall. Without signing in, PubWall generates a random local device identifier " +
                        "(device cookie) stored strictly in on-device app storage (SharedPreferences) to save your drawings, enforce the 30 strokes/hour pace, " +
                        "and track your daily streak and unlocked mediums across app restarts. If you choose to sign in with Google via Android Credential Manager " +
                        "and Firebase Authentication, we store your Firebase User ID (UID) and editable artist display name."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "2. Shared Wall Artwork & Studio Sync",
                    body = "When signed in with Google, your strokes (coordinates, drawing medium, color, width, opacity, sector, timestamp, and artist signature) " +
                        "are stored in Google Cloud Firestore and displayed publicly in real time to signed-in artists. " +
                        "Your private profile also syncs your hourly stroke quota (30/hr), daily practice streak, unlocked tools, " +
                        "last explored viewport, guidelines acceptance, and blocked artist list across devices."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "3. Safety Reports & AI Studio Muse",
                    body = "Moderation reports you submit are stored privately in Firestore with the flagged stroke ID, category, and optional note. " +
                        "If you choose to use Studio Muse, your prompt text—and when tapping Analyze Wall, a 512x512 canvas snapshot—is sent through " +
                        "Firebase AI Logic (protected by Firebase App Check / reCAPTCHA Enterprise) to Google Gemini models to return critiques and sketch ideas."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "4. Data Sharing & No Ads",
                    body = "PubWall does not sell your personal data and contains no third-party advertising SDKs or ad tracking. " +
                        "Data is processed only by Google Firebase / Google Cloud infrastructure (Authentication, Firestore, App Check, and AI Logic) " +
                        "with encryption in transit (HTTPS/TLS), and published strokes are visible to other signed-in PubWall artists."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "5. Retention, Deletion & Age Policy",
                    body = "PubWall is intended for users aged 18+ and is not directed to children under 13. " +
                        "You can undo individual strokes anytime, erase all on-device cookie data via Artist Studio → Clear Device Cookie & Local Strokes, " +
                        "or permanently delete your signed-in cloud profile, etched strokes, submitted reports, and account via Artist Studio → Delete Account & Data."
                )
            }

            if (externalUrl.startsWith("https://") || externalUrl.startsWith("http://")) {
                item {
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl))
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                // Ignore if no browser is installed
                            }
                        },
                        border = BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_privacy_policy_web_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.privacy_policy_open_web),
                            color = TerracottaPrimary
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EspressoInk,
                        contentColor = LimestonePaperLight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_privacy_policy_button")
                ) {
                    Text(text = stringResource(R.string.action_close))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PrivacySectionCard(
    heading: String,
    body: String
) {
    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = EspressoInk
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
