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
import com.example.ui.theme.PubWallIcons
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
    val childSafetyUrl = stringResource(R.string.child_safety_url).trim()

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
                        imageVector = PubWallIcons.PrivacyTip,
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
                        "(device cookie) stored strictly in private on-device storage (SharedPreferences) alongside an on-device wall cache to save your " +
                        "drawings, recent sketch spots (My Marks), 30 strokes/hour pace, daily streak, and unlocked tools across Atelier, Technical Drawings, " +
                        "and Street Kits. If you choose to sign in with Google via Android Credential Manager and Firebase Authentication, we store your " +
                        "Firebase User ID (UID) and editable artist signature."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "2. Public Wall, Wall Archive & Private Studios",
                    body = "When signed in, strokes you publish on the Public Wall (coordinates, stylus pressure if used, medium, color, width, opacity, " +
                        "blend mode, stencil data, sector, timestamp, and artist signature) are stored in Cloud Firestore and displayed publicly in real time " +
                        "to anyone viewing PubWall, including signed-out guests and pubwall.art visitors. Automated 4K snapshots of the public wall are also " +
                        "periodically published to the public Wall Archive. If you create or join an invite-only Private Studio, its name, surface setting, " +
                        "member UIDs, invite code, shared bookmarks, and private strokes are stored in Firestore and visible only to studio members (and " +
                        "PubWall administrators if needed for safety or lease support). Your private profile also syncs your hourly quota, daily streak, " +
                        "unlocked kits, saved corners, admires, last viewport, guidelines acceptance, and hidden artist list."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "3. Safety Reports & App Integrity",
                    body = "Moderation reports you submit are stored privately in Firestore with the flagged stroke ID, artist ID, violation category, " +
                        "optional note, and timestamp so moderators can review and remove violating content. On release builds, PubWall also uses " +
                        "Firebase App Check with reCAPTCHA Enterprise to verify requests come from the genuine app and prevent automated abuse."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "4. Data Sharing, Infrastructure & No Ads",
                    body = "PubWall does not sell your personal data and contains no third-party advertising SDKs or cross-app ad tracking. " +
                        "Cloud data is processed by Google Firebase / Google Cloud infrastructure (Authentication, Cloud Firestore, and App Check) " +
                        "with encryption in transit (HTTPS/TLS). Static public Wall Archive snapshots and wall seed data are served via GitHub Pages (pubwall.art). " +
                        "Your local signed-out strokes, private profile, hidden artist list, and submitted reports are never shared with other users."
                )
            }

            item {
                PrivacySectionCard(
                    heading = "5. Retention, Deletion, Age Policy & Contact",
                    body = "PubWall is intended for users aged 18+ and is not directed to children under 13. You can undo or delete your own strokes anytime, " +
                        "erase local data via Artist Studio → Clear Device Cookie & Local Strokes, or permanently delete your cloud profile, authored public " +
                        "strokes, admires, saved corners, submitted reports, and sign-in account via Artist Studio → Delete Account & Data. Delete any owned " +
                        "Private Studios in Private Studios → Studio Settings beforehand if you want them removed. Previously archived 4K public snapshots may " +
                        "retain historical wall imagery until refreshed or removed by request. Questions or requests: projects@steltzdesign.com."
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
                            imageVector = PubWallIcons.OpenInNew,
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

            if (childSafetyUrl.startsWith("https://") || childSafetyUrl.startsWith("http://")) {
                item {
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(childSafetyUrl))
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                // Ignore if no browser is installed
                            }
                        },
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_child_safety_web_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Shield,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.child_safety_open_web),
                            color = EspressoInk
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
