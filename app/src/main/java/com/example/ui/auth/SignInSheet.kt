package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.createPubWallAccount
import com.example.auth.onGoogleSignInClicked
import com.example.auth.sendPubWallPasswordReset
import com.example.auth.signInWithPubWallEmail
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaPrimary

enum class SignInContextReason {
    DEFAULT,
    PUBLISH,
    ADMIRE,
    STUDIO,
    PRIVATE_STUDIO_INVITE
}

private enum class PubWallAuthTab {
    SIGN_IN,
    CREATE_ACCOUNT,
    RESET_PASSWORD
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PubWallSignInSheet(
    credentialManager: CredentialManager,
    reason: SignInContextReason = SignInContextReason.DEFAULT,
    unsyncedLocalCount: Int = 0,
    initialArtistName: String = "",
    inviteCode: String? = null,
    onDismiss: () -> Unit,
    onAuthSuccess: (welcomeNotice: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeTab by rememberSaveable { mutableStateOf(PubWallAuthTab.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var artistName by rememberSaveable {
        mutableStateOf(
            initialArtistName.trim().takeIf {
                it.isNotEmpty() && it != "Local Artist" && it != "Wall Artist"
            }.orEmpty()
        )
    }
    var showPassword by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val headline = when {
        activeTab == PubWallAuthTab.RESET_PASSWORD -> stringResource(R.string.auth_reset_title)
        reason == SignInContextReason.PRIVATE_STUDIO_INVITE -> stringResource(R.string.auth_reason_studio_invite_title)
        reason == SignInContextReason.ADMIRE -> stringResource(R.string.auth_reason_admire_title)
        reason == SignInContextReason.STUDIO -> stringResource(R.string.auth_reason_studio_title)
        unsyncedLocalCount > 0 -> stringResource(R.string.auth_reason_publish_title, unsyncedLocalCount)
        else -> stringResource(R.string.auth_reason_default_title)
    }

    val subtitle = when {
        activeTab == PubWallAuthTab.RESET_PASSWORD -> stringResource(R.string.auth_reset_subtitle)
        reason == SignInContextReason.PRIVATE_STUDIO_INVITE -> stringResource(R.string.auth_reason_studio_invite_subtitle)
        reason == SignInContextReason.ADMIRE && unsyncedLocalCount > 0 ->
            stringResource(R.string.auth_reason_admire_subtitle_with_count, unsyncedLocalCount)
        reason == SignInContextReason.ADMIRE -> stringResource(R.string.auth_reason_admire_subtitle)
        reason == SignInContextReason.STUDIO -> stringResource(R.string.auth_reason_studio_subtitle)
        unsyncedLocalCount > 0 -> stringResource(R.string.auth_reason_publish_subtitle)
        else -> stringResource(R.string.auth_reason_default_subtitle)
    }

    fun submitEmailForm() {
        if (isBusy) return
        errorMessage = null
        infoMessage = null
        isBusy = true
        when (activeTab) {
            PubWallAuthTab.SIGN_IN -> {
                signInWithPubWallEmail(
                    email = email,
                    password = password,
                    onAuthSuccess = {
                        isBusy = false
                        password = ""
                        onAuthSuccess(null)
                    },
                    onAuthError = { msg ->
                        isBusy = false
                        errorMessage = msg
                    },
                    scope = scope
                )
            }
            PubWallAuthTab.CREATE_ACCOUNT -> {
                createPubWallAccount(
                    email = email,
                    password = password,
                    artistName = artistName,
                    onAuthSuccess = {
                        isBusy = false
                        password = ""
                        onAuthSuccess("Welcome to PubWall! Check your inbox to verify your email.")
                    },
                    onAuthError = { msg ->
                        isBusy = false
                        errorMessage = msg
                    },
                    scope = scope
                )
            }
            PubWallAuthTab.RESET_PASSWORD -> {
                sendPubWallPasswordReset(
                    email = email,
                    onSent = {
                        isBusy = false
                        infoMessage = "Password reset email sent! Check your inbox and spam folder."
                    },
                    onError = { msg ->
                        isBusy = false
                        errorMessage = msg
                    },
                    scope = scope
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("pubwall_sign_in_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!inviteCode.isNullOrBlank() && activeTab != PubWallAuthTab.RESET_PASSWORD) {
                        Surface(
                            color = com.example.ui.theme.OchreContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, com.example.ui.theme.OchreGold.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = stringResource(R.string.auth_studio_invite_badge, inviteCode),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = EspressoInk,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (unsyncedLocalCount > 0 && activeTab != PubWallAuthTab.RESET_PASSWORD) {
                        Surface(
                            color = TerracottaPrimary.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.auth_drafts_ready_badge, unsyncedLocalCount),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = TerracottaPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = EspressoInk.copy(alpha = 0.72f)
                    )
                }
                IconButton(
                    onClick = { if (!isBusy) onDismiss() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sign_in_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = EspressoInk
                    )
                }
            }

            AnimatedVisibility(visible = errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            AnimatedVisibility(visible = infoMessage != null) {
                Surface(
                    color = SageSync.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SageSync.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = infoMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = EspressoInk,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (activeTab != PubWallAuthTab.RESET_PASSWORD) {
                // Primary Google Sign-In CTA (Jetpack Credential Manager)
                Button(
                    onClick = {
                        if (isBusy) return@Button
                        errorMessage = null
                        infoMessage = null
                        isBusy = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isBusy = false
                                onAuthSuccess(null)
                            },
                            onAuthError = { msg ->
                                isBusy = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isBusy = false
                            }
                        )
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = EspressoInk
                    ),
                    border = BorderStroke(1.dp, LimestoneBorder),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sheet_google_sign_in_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = EspressoInk,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_signing_in),
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.auth_continue_with_google),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                // Divider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = LimestoneBorder)
                    Text(
                        text = stringResource(R.string.auth_or_pubwall_account),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk.copy(alpha = 0.56f)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = LimestoneBorder)
                }

                // Segmented Mode Toggle: Sign In | Create Account
                Surface(
                    color = EspressoInk.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, LimestoneBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AuthSegmentTab(
                            label = stringResource(R.string.action_sign_in_short),
                            selected = activeTab == PubWallAuthTab.SIGN_IN,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auth_tab_sign_in"),
                            onClick = {
                                activeTab = PubWallAuthTab.SIGN_IN
                                errorMessage = null
                                infoMessage = null
                            }
                        )
                        AuthSegmentTab(
                            label = stringResource(R.string.auth_tab_create_account),
                            selected = activeTab == PubWallAuthTab.CREATE_ACCOUNT,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auth_tab_create_account"),
                            onClick = {
                                activeTab = PubWallAuthTab.CREATE_ACCOUNT
                                errorMessage = null
                                infoMessage = null
                            }
                        )
                    }
                }
            }

            // Optional Artist Signature on Sign-Up
            if (activeTab == PubWallAuthTab.CREATE_ACCOUNT) {
                OutlinedTextField(
                    value = artistName,
                    onValueChange = { if (it.length <= 40) artistName = it },
                    label = { Text(stringResource(R.string.auth_artist_signature_optional)) },
                    placeholder = { Text(stringResource(R.string.auth_artist_signature_placeholder)) },
                    singleLine = true,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TerracottaPrimary,
                        unfocusedBorderColor = LimestoneBorder,
                        focusedLabelColor = TerracottaPrimary,
                        cursorColor = TerracottaPrimary,
                        focusedTextColor = EspressoInk,
                        unfocusedTextColor = EspressoInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_artist_name_input")
                )
            }

            // Email Field
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.auth_email_label)) },
                placeholder = { Text(stringResource(R.string.auth_email_placeholder)) },
                singleLine = true,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (activeTab == PubWallAuthTab.RESET_PASSWORD) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (activeTab == PubWallAuthTab.RESET_PASSWORD) submitEmailForm() }
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TerracottaPrimary,
                    unfocusedBorderColor = LimestoneBorder,
                    focusedLabelColor = TerracottaPrimary,
                    cursorColor = TerracottaPrimary,
                    focusedTextColor = EspressoInk,
                    unfocusedTextColor = EspressoInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_email_input")
            )

            // Password Field
            if (activeTab != PubWallAuthTab.RESET_PASSWORD) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.auth_password_label)) },
                        placeholder = {
                            Text(
                                stringResource(
                                    if (activeTab == PubWallAuthTab.CREATE_ACCOUNT) {
                                        R.string.auth_password_create_placeholder
                                    } else {
                                        R.string.auth_password_placeholder
                                    }
                                )
                            )
                        },
                        singleLine = true,
                        enabled = !isBusy,
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(
                                onClick = { showPassword = !showPassword },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("auth_toggle_password_visibility")
                            ) {
                                Text(
                                    text = if (showPassword) "Hide" else "Show",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = EspressoInk.copy(alpha = 0.72f)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitEmailForm() }),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TerracottaPrimary,
                            unfocusedBorderColor = LimestoneBorder,
                            focusedLabelColor = TerracottaPrimary,
                            cursorColor = TerracottaPrimary,
                            focusedTextColor = EspressoInk,
                            unfocusedTextColor = EspressoInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
                    )

                    if (activeTab == PubWallAuthTab.SIGN_IN) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    activeTab = PubWallAuthTab.RESET_PASSWORD
                                    errorMessage = null
                                    infoMessage = null
                                },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("auth_forgot_password_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.auth_forgot_password),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TerracottaPrimary
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.auth_password_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = EspressoInk.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                        )
                    }
                }
            }

            // Primary Submit CTA
            val primaryColor = if (unsyncedLocalCount > 0 && activeTab != PubWallAuthTab.RESET_PASSWORD) {
                TerracottaPrimary
            } else {
                EspressoInk
            }
            val submitLabel = when (activeTab) {
                PubWallAuthTab.RESET_PASSWORD -> stringResource(R.string.auth_send_reset_email)
                PubWallAuthTab.CREATE_ACCOUNT -> if (unsyncedLocalCount > 0) {
                    stringResource(R.string.auth_create_and_publish, unsyncedLocalCount)
                } else {
                    stringResource(R.string.auth_create_pubwall_account)
                }
                PubWallAuthTab.SIGN_IN -> if (unsyncedLocalCount > 0) {
                    stringResource(R.string.auth_sign_in_and_publish, unsyncedLocalCount)
                } else {
                    stringResource(R.string.auth_sign_in_with_email)
                }
            }

            Button(
                onClick = { submitEmailForm() },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryColor,
                    contentColor = LimestonePaperLight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("auth_email_submit_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LimestonePaperLight,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = submitLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (activeTab == PubWallAuthTab.RESET_PASSWORD) {
                OutlinedButton(
                    onClick = {
                        activeTab = PubWallAuthTab.SIGN_IN
                        errorMessage = null
                        infoMessage = null
                    },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, LimestoneBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("auth_back_to_sign_in_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_back_to_sign_in),
                        color = EspressoInk,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthSegmentTab(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) Color.White else Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        border = if (selected) BorderStroke(1.dp, EspressoInk.copy(alpha = 0.14f)) else null,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (selected) EspressoInk else EspressoInk.copy(alpha = 0.62f),
                maxLines = 1
            )
        }
    }
}
