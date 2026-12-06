package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.BiometricCapability
import com.example.data.security.BiometricCapabilityStatus
import com.example.ui.theme.LossRed
import com.example.ui.viewmodel.DhanVaultViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PinLockScreen(
    capability: BiometricCapability,
    biometricGateEnabled: Boolean,
    hasVaultPin: Boolean,
    quickExpenseEnabled: Boolean,
    promptTriggerKey: Int,
    biometricErrorMessage: String?,
    forceShowPinEntry: Boolean,
    lockoutUntilMillis: Long,
    onBiometricUnlockClick: () -> Unit,
    onEnrollBiometricsClick: () -> Unit,
    onQuickOpenExpensesClick: () -> Unit,
    onAutoVerifyPin: suspend (String) -> DhanVaultViewModel.PinVerifyResult?,
    onVerifyPin: suspend (String) -> DhanVaultViewModel.PinVerifyResult,
    onCreateQuickVaultPin: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val primaryColor = MaterialTheme.colorScheme.primary

    var pin by remember { mutableStateOf("") }
    var setupPin by remember { mutableStateOf("") }
    var setupPinConfirm by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    val canUseBiometricPrompt = biometricGateEnabled && capability.canAuthenticateWithSystem
    var showPinForm by remember(canUseBiometricPrompt, hasVaultPin, forceShowPinEntry) {
        mutableStateOf(forceShowPinEntry || (!canUseBiometricPrompt && hasVaultPin))
    }

    // Countdown timer while PIN is locked out after 5 invalid attempts
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lockoutRemainingSec = remember(lockoutUntilMillis, nowMillis) {
        if (lockoutUntilMillis > nowMillis) {
            (((lockoutUntilMillis - nowMillis) + 999L) / 1000L).toInt().coerceAtLeast(1)
        } else 0
    }
    LaunchedEffect(lockoutUntilMillis) {
        while (lockoutUntilMillis > System.currentTimeMillis()) {
            nowMillis = System.currentTimeMillis()
            delay(500L)
        }
        nowMillis = System.currentTimeMillis()
    }

    // Automatically launch system BiometricPrompt on gate appearance / foreground resume
    LaunchedEffect(promptTriggerKey, canUseBiometricPrompt) {
        if (promptTriggerKey > 0 && canUseBiometricPrompt && !forceShowPinEntry) {
            delay(180L)
            onBiometricUnlockClick()
        } else if (showPinForm && hasVaultPin) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(forceShowPinEntry) {
        if (forceShowPinEntry && hasVaultPin) {
            showPinForm = true
            delay(120L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Auto-open the app immediately the moment the user finishes typing the correct PIN/password
    LaunchedEffect(pin, hasVaultPin, lockoutRemainingSec) {
        if (!hasVaultPin || pin.length < 4 || lockoutRemainingSec > 0 || isVerifying) return@LaunchedEffect
        val candidate = pin
        isVerifying = true
        val res = onAutoVerifyPin(candidate)
        if (pin == candidate && res != null) {
            when (res) {
                is DhanVaultViewModel.PinVerifyResult.Success -> {
                    pin = ""
                    errorMsg = null
                }
                is DhanVaultViewModel.PinVerifyResult.Invalid -> {
                    pin = ""
                    errorMsg = "Incorrect PIN. ${res.remainingAttempts} attempt(s) left."
                }
                is DhanVaultViewModel.PinVerifyResult.LockedOut -> {
                    pin = ""
                    errorMsg = "Too many attempts. Try again in ${res.remainingSeconds}s."
                }
            }
        }
        isVerifying = false
    }

    fun submitPin() {
        if (isVerifying || lockoutRemainingSec > 0) return
        if (pin.length < 4) {
            errorMsg = "Enter at least 4 digits."
            return
        }
        isVerifying = true
        errorMsg = null
        scope.launch {
            when (val res = onVerifyPin(pin)) {
                is DhanVaultViewModel.PinVerifyResult.Success -> {
                    pin = ""
                    errorMsg = null
                }
                is DhanVaultViewModel.PinVerifyResult.Invalid -> {
                    pin = ""
                    errorMsg = "Incorrect PIN. ${res.remainingAttempts} attempt(s) left."
                }
                is DhanVaultViewModel.PinVerifyResult.LockedOut -> {
                    pin = ""
                    errorMsg = "Too many attempts. Try again in ${res.remainingSeconds}s."
                }
            }
            isVerifying = false
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "biometric_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.22f),
                            primaryColor.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.24f),
                        radius = size.maxDimension * 0.55f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Hardware capability pill
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (capability.canAuthenticateWithSystem) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = capability.statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Animated Biometric Shield Emblem
            Box(
                modifier = Modifier.size(104.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                            alpha = pulseAlpha
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    tonalElevation = 4.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                capability.canAuthenticateWithBiometric && biometricGateEnabled -> Icons.Rounded.Fingerprint
                                else -> Icons.Rounded.Lock
                            },
                            contentDescription = stringResource(R.string.biometric_lock_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            // Title & Privacy Shield Preview
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.biometric_lock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.biometric_lock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Masked Sensitive Balance Indicator
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PROTECTED NET WORTH & BALANCES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "•••••••",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Hidden",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Primary Authentication Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Biometric / Device Credential Primary Action
                    if (canUseBiometricPrompt) {
                        val buttonLabel = if (capability.status == BiometricCapabilityStatus.DEVICE_CREDENTIAL_ONLY) {
                            stringResource(R.string.unlock_with_device_lock)
                        } else {
                            stringResource(R.string.unlock_with_biometrics)
                        }
                        Button(
                            onClick = onBiometricUnlockClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("biometric_unlock_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = if (capability.canAuthenticateWithBiometric) {
                                    Icons.Rounded.Fingerprint
                                } else {
                                    Icons.Rounded.LockOpen
                                },
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = buttonLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Biometric status / error feedback
                    biometricErrorMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = LossRed.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, LossRed.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = LossRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LossRed
                                )
                            }
                        }
                    }

                    // Vault PIN Entry (when configured)
                    if (hasVaultPin) {
                        if (canUseBiometricPrompt && !showPinForm) {
                            TextButton(
                                onClick = { showPinForm = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_pin_entry_btn")
                            ) {
                                Icon(Icons.Rounded.Dialpad, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Unlock with Backup Vault PIN")
                            }
                        }

                        AnimatedVisibility(visible = showPinForm || !canUseBiometricPrompt) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (canUseBiometricPrompt) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                OutlinedTextField(
                                    value = pin,
                                    onValueChange = { raw ->
                                        pin = raw.filter(Char::isDigit).take(8)
                                        errorMsg = null
                                    },
                                    label = { Text("Vault PIN (Auto-unlocks on match)") },
                                    enabled = lockoutRemainingSec == 0,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitPin() }),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .testTag("pin_lock_input")
                                )

                                if (lockoutRemainingSec > 0) {
                                    Text(
                                        text = "PIN entry locked for ${lockoutRemainingSec}s after multiple failed tries.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LossRed
                                    )
                                } else {
                                    errorMsg?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = LossRed)
                                    }
                                }

                                Button(
                                    onClick = { submitPin() },
                                    enabled = !isVerifying && lockoutRemainingSec == 0 && pin.length >= 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("pin_unlock_btn"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    if (isVerifying) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Verifying...")
                                    } else {
                                        Text("Unlock with PIN")
                                    }
                                }
                            }
                        }
                    }

                    // Fail-Closed Setup Guidance when device has neither biometrics nor a Vault PIN yet
                    if (!canUseBiometricPrompt && !hasVaultPin) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Device Security Setup Required",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enroll Fingerprint, Face, or a Device Screen Lock in Android Settings, or create a 4–8 digit Vault PIN below to unlock your financial dashboard.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = onEnrollBiometricsClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("enroll_biometrics_btn"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Enroll Biometrics / Screen Lock")
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Or Create a Local Vault PIN",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = setupPin,
                                onValueChange = { raw ->
                                    setupPin = raw.filter(Char::isDigit).take(8)
                                    errorMsg = null
                                },
                                label = { Text("New Vault PIN (4–8 digits)") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Next
                                ),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_setup_pin_input")
                            )
                            OutlinedTextField(
                                value = setupPinConfirm,
                                onValueChange = { raw ->
                                    setupPinConfirm = raw.filter(Char::isDigit).take(8)
                                    errorMsg = null
                                },
                                label = { Text("Confirm Vault PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_setup_pin_confirm")
                            )
                            errorMsg?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = LossRed)
                            }
                            OutlinedButton(
                                onClick = {
                                    when {
                                        setupPin.length < 4 -> errorMsg = "PIN must be at least 4 digits."
                                        setupPin != setupPinConfirm -> errorMsg = "PIN entries do not match."
                                        else -> {
                                            errorMsg = null
                                            onCreateQuickVaultPin(setupPin)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("quick_setup_pin_btn"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save Vault PIN & Unlock")
                            }
                        }
                    }
                }
            }

            // Quick Open Expenses without unlocking sensitive financial dashboard
            if (quickExpenseEnabled) {
                Surface(
                    onClick = onQuickOpenExpensesClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("quick_open_expenses_btn"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = stringResource(R.string.quick_open_expenses_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.quick_open_expenses_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = stringResource(R.string.quick_open_expenses_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = "Sensitive balances remain hidden until your identity is verified.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
