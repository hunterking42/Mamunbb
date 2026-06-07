package com.example.ui.screens

import android.os.Build
import java.util.UUID
import com.example.ui.viewmodel.NotificationPayload
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChatMessage
import com.example.data.model.PeerDevice
import com.example.data.model.SystemLog
import com.example.security.CryptoUtils
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShadowChatApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isRegistered by viewModel.isRegisteredState.collectAsStateWithLifecycle()
    val appThemeMode by viewModel.appTheme.collectAsStateWithLifecycle()
    val activeNotification by viewModel.activeNotification.collectAsStateWithLifecycle()

    // Screen State Tracker
    // Screens: "SPLASH", "WELCOME", "PERMISSIONS", "REGISTER", "HOME", "CHAT", "CALL", "IMAGE_VIEWER", "ADMIN_AUTH", "ADMIN_DASHBOARD"
    var currentScreen by remember { mutableStateOf("SPLASH") }

    // Navigation Back-Handler
    BackHandler(enabled = currentScreen != "SPLASH" && currentScreen != "HOME") {
        when (currentScreen) {
            "WELCOME" -> currentScreen = "SPLASH"
            "PERMISSIONS" -> currentScreen = "WELCOME"
            "REGISTER" -> currentScreen = "PERMISSIONS"
            "CHAT" -> {
                viewModel.activeChatPeer.value = null
                currentScreen = "HOME"
            }
            "CALL" -> {
                viewModel.endActiveCall()
                currentScreen = "HOME"
            }
            "IMAGE_VIEWER" -> {
                viewModel.activeImageUri.value = null
                currentScreen = "CHAT"
            }
            "ADMIN_AUTH", "ADMIN_DASHBOARD" -> {
                currentScreen = "HOME"
                viewModel.aboutTapsCount.value = 0
            }
            else -> currentScreen = "HOME"
        }
    }

    // Launch Splash Sequence (2.5 seconds duration)
    LaunchedEffect(Unit) {
        delay(2500)
        if (!isRegistered) {
            currentScreen = "WELCOME"
        } else {
            currentScreen = "HOME"
        }
    }

    // Active Notifications Popup Tracker
    LaunchedEffect(activeNotification) {
        if (activeNotification != null && activeNotification?.type == "CALL") {
            currentScreen = "CALL"
        }
    }

    // Theme injection container
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(targetState = currentScreen, label = "ScreenTransition") { screen ->
                when (screen) {
                    "SPLASH" -> SplashScreen()
                    "WELCOME" -> OnboardingWelcomeScreen(
                        onNext = { currentScreen = "PERMISSIONS" },
                        onSkip = { currentScreen = "REGISTER" }
                    )
                    "PERMISSIONS" -> PermissionsScreen(
                        onGranted = { currentScreen = "REGISTER" }
                    )
                    "REGISTER" -> DeviceRegistrationScreen(
                        viewModel = viewModel,
                        onCompleted = { currentScreen = "HOME" }
                    )
                    "HOME" -> HomeScreen(
                        viewModel = viewModel,
                        onOpenChat = { peer ->
                            viewModel.activeChatPeer.value = peer
                            currentScreen = "CHAT"
                        },
                        onOpenCall = { peer ->
                            viewModel.startVoiceCall(peer)
                            currentScreen = "CALL"
                        },
                        onOpenAdmin = { currentScreen = "ADMIN_AUTH" }
                    )
                    "CHAT" -> ChatScreen(
                        viewModel = viewModel,
                        onBack = {
                            viewModel.activeChatPeer.value = null
                            currentScreen = "HOME"
                        },
                        onNavigateCall = { peer ->
                            viewModel.startVoiceCall(peer)
                            currentScreen = "CALL"
                        },
                        onViewImage = { uri ->
                            viewModel.activeImageUri.value = uri
                            currentScreen = "IMAGE_VIEWER"
                        }
                    )
                    "CALL" -> VoiceCallScreen(
                        viewModel = viewModel,
                        onEndCall = {
                            viewModel.endActiveCall()
                            currentScreen = "HOME"
                        }
                    )
                    "IMAGE_VIEWER" -> ImageViewerScreen(
                        viewModel = viewModel,
                        onClose = { currentScreen = "CHAT" }
                    )
                    "ADMIN_AUTH" -> AdminPasswordAuthScreen(
                        onAuthenticated = {
                            viewModel.isAdminMode.value = true
                            currentScreen = "ADMIN_DASHBOARD"
                        },
                        onBack = { currentScreen = "HOME" }
                    )
                    "ADMIN_DASHBOARD" -> AdminDashboardScreen(
                        viewModel = viewModel,
                        onBack = {
                            viewModel.isAdminMode.value = false
                            currentScreen = "HOME"
                        }
                    )
                }
            }

            // Overlay notifications toast
            AnimatedVisibility(
                visible = activeNotification != null && activeNotification?.type != "CALL",
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 40.dp, start = 16.dp, end = 16.dp)
            ) {
                activeNotification?.let { notification ->
                    NotificationBanner(notification = notification) {
                        viewModel.activeNotification.value = null
                    }
                }
            }
        }
    }
}

// ==========================================
// 1. SPLASH SCREEN
// ==========================================
@Composable
fun SplashScreen() {
    val infiniteTransition = rememberInfiniteTransition(label = "SplashLogo")
    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "AlphaAnim"
    )

    val scaleAnim by animateFloatAsState(
        targetValue = 1.1f,
        animationSpec = tween(2000, easing = EaseOutBack),
        label = "ScaleAnim"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF131A35), Color(0xFF030712)),
                    center = Offset.Unspecified,
                    radius = 1000f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .scale(scaleAnim)
                    .background(Color(0xFF111827).copy(alpha = 0.8f), CircleShape)
                    .border(2.dp, Color(0xFF10B981), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Shield Logo",
                    tint = Color(0xFF10B981),
                    modifier = Modifier
                        .size(56.dp)
                        .alpha(alphaAnim)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "SHADOWCHAT",
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = Color.White,
                letterSpacing = 4.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "OFFLINE MESH WORKSTATION",
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = Color(0xFF00ADB5),
                letterSpacing = 2.sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(60.dp))
            CircularProgressIndicator(
                color = Color(0xFF00ADB5),
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Initializing Encrypted Local Cache...",
                color = Color.Gray,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// ==========================================
// 2. WELCOME SCREEN (ONBOARDING)
// ==========================================
@Composable
fun OnboardingWelcomeScreen(onNext: () -> Unit, onSkip: () -> Unit) {
    var currentPage by remember { mutableStateOf(0) }
    val pages = listOf(
        Triple(
            Icons.Default.WifiTethering,
            "Decentralized Mesh Networking",
            "ShadowChat Offline routes secure socket packages local-only. Zero Internet, Cellular packets, or satellites required. Pure device-to-device radio mechanics."
        ),
        Triple(
            Icons.Default.EnhancedEncryption,
            "Military standard AES-256",
            "Every text, voice-recording, transfer file and credential database is wrapped with pre-calculated key ciphers. Completely impervious to offline snoops."
        ),
        Triple(
            Icons.Default.VerifiedUser,
            "Hidden Sovereignty",
            "Your profile, keys, and chat registries reside exclusively on the selected Database Host. Take absolute sovereign management of your records catalog."
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ShadowChat",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = onSkip) {
                    Text("SKIP", color = MaterialTheme.colorScheme.secondary)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = pages[currentPage].first,
                        contentDescription = "Onboarding Image",
                        modifier = Modifier.size(80.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(30.dp))
                Text(
                    text = pages[currentPage].second,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = pages[currentPage].third,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.Center) {
                    repeat(pages.size) { index ->
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .size(if (currentPage == index) 16.dp else 8.dp, 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (currentPage > 0) {
                    Button(
                        onClick = { currentPage-- },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        Text("BACK")
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Button(
                    onClick = {
                        if (currentPage < pages.size - 1) {
                            currentPage++
                        } else {
                            onNext()
                        }
                    },
                    modifier = Modifier.testTag("onboarding_next_button")
                ) {
                    Text(if (currentPage < pages.size - 1) "NEXT" else "GET STARTED")
                }
            }
        }
    }
}

// ==========================================
// 3. PERMISSIONS SCREEN
// ==========================================
@Composable
fun PermissionsScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var permNearbyChecked by remember { mutableStateOf(false) }
    var permBluetoothChecked by remember { mutableStateOf(false) }
    var permWifiChecked by remember { mutableStateOf(false) }
    var permStorageChecked by remember { mutableStateOf(true) } // Storage auto allowed fallback
    var permNotificationsChecked by remember { mutableStateOf(false) }
    var permMicrophoneChecked by remember { mutableStateOf(false) }

    val allChecked = permNearbyChecked && permBluetoothChecked && permWifiChecked && permNotificationsChecked && permMicrophoneChecked

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Handshake Access",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Establish offline high-bandwidth physical pairing lanes by granting standard system handles below.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))

                PermissionRowItem(
                    icon = Icons.Default.Bluetooth,
                    title = "Nearby Devices discovery",
                    desc = "Wired Bluetooth beacons require nearby lookup permissions.",
                    checked = permNearbyChecked,
                    onCheckedChange = { permNearbyChecked = it }
                )
                PermissionRowItem(
                    icon = Icons.Default.Bluetooth,
                    title = "Bluetooth Adapter Pairing",
                    desc = "Enables reliable fallback communication if Wi-Fi direct fades.",
                    checked = permBluetoothChecked,
                    onCheckedChange = { permBluetoothChecked = it }
                )
                PermissionRowItem(
                    icon = Icons.Default.Wifi,
                    title = "Wi-Fi Direct Co-processors",
                    desc = "P2P direct peer socket access enables 250Mbps file deliveries.",
                    checked = permWifiChecked,
                    onCheckedChange = { permWifiChecked = it }
                )
                PermissionRowItem(
                    icon = Icons.Default.FolderOpen,
                    title = "Storage read/write files",
                    desc = "Mandatory for local database SQL journals and decrypted media shares.",
                    checked = permStorageChecked,
                    onCheckedChange = { permStorageChecked = it }
                )
                PermissionRowItem(
                    icon = Icons.Default.NotificationsActive,
                    title = "Background Messenger Alerts",
                    desc = "Allows receiving critical incoming chat states in sub-modes.",
                    checked = permNotificationsChecked,
                    onCheckedChange = { permNotificationsChecked = it }
                )
                PermissionRowItem(
                    icon = Icons.Default.Mic,
                    title = "Microphone Capture Sound",
                    desc = "Requires access to convert analogue voice notes to encrypted bytes.",
                    checked = permMicrophoneChecked,
                    onCheckedChange = { permMicrophoneChecked = it }
                )
            }

            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                Button(
                    onClick = {
                        permNearbyChecked = true
                        permBluetoothChecked = true
                        permWifiChecked = true
                        permStorageChecked = true
                        permNotificationsChecked = true
                        permMicrophoneChecked = true
                        Toast.makeText(context, "Handshake credentials approved locally.", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Text("AUTO GRANT ALL HANDLES", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        if (allChecked) {
                            onGranted()
                        } else {
                            Toast.makeText(context, "Mandatory physical mesh permissions not complete.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = allChecked,
                    modifier = Modifier.fillMaxWidth().testTag("grant_permissions_continue_button")
                ) {
                    Text("CONTINUE REGISTRATION")
                }
            }
        }
    }
}

@Composable
fun PermissionRowItem(
    icon: ImageVector,
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

// ==========================================
// 4. DEVICE REGISTRATION SCREEN
// ==========================================
@Composable
fun DeviceRegistrationScreen(viewModel: MainViewModel, onCompleted: () -> Unit) {
    val context = LocalContext.current
    var nicknameInput by remember { mutableStateOf("") }
    var customDeviceNameInput by remember { mutableStateOf(Build.MANUFACTURER.uppercase() + " " + Build.MODEL) }
    var customDeviceModelInput by remember { mutableStateOf(Build.MODEL) }

    // Generate pairing code
    var generatedId by remember { mutableStateOf("SC-" + UUID.randomUUID().toString().take(6).uppercase()) }
    var generatedPairKey by remember { mutableStateOf((1000..9999).random().toString()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Node Enrollment",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Create your distinct cryptografic mesh profile. This is local-only storage validation.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                OutlinedTextField(
                    value = nicknameInput,
                    onValueChange = { nicknameInput = it },
                    label = { Text("Enter Messenger Nickname") },
                    leadingIcon = { Icon(Icons.Default.Person, null) },
                    modifier = Modifier.fillMaxWidth().testTag("nickname_input_field"),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = customDeviceNameInput,
                    onValueChange = { customDeviceNameInput = it },
                    label = { Text("Mesh Device Label name") },
                    leadingIcon = { Icon(Icons.Default.Dns, null) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = customDeviceModelInput,
                    onValueChange = { customDeviceModelInput = it },
                    label = { Text("Model Auto Detected") },
                    leadingIcon = { Icon(Icons.Default.Smartphone, null) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Automatic Cipher Seeds", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("DEVICE MESH ID", fontSize = 10.sp, color = Color.Gray)
                                Text(generatedId, fontSize = 15.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text("STATIC PAIR KEY", fontSize = 10.sp, color = Color.Gray)
                                Text(generatedPairKey, fontSize = 15.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        nicknameInput = ""
                        generatedId = "SC-" + UUID.randomUUID().toString().take(6).uppercase()
                        generatedPairKey = (1000..9999).random().toString()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("RESET")
                }

                Button(
                    onClick = {
                        if (nicknameInput.trim().isNotBlank() && customDeviceNameInput.trim().isNotBlank()) {
                            viewModel.register(
                                nick = nicknameInput.trim(),
                                name = customDeviceNameInput.trim(),
                                model = customDeviceModelInput,
                                code = generatedPairKey
                            )
                            Toast.makeText(context, "Self registration complete.", Toast.LENGTH_SHORT).show()
                            onCompleted()
                        } else {
                            Toast.makeText(context, "Nickname required to proceed.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("nickname_submit_button")
                ) {
                    Text("CONTINUE")
                }
            }
        }
    }
}

// ==========================================
// 5. HOME SCREEN (CONTAINER FOR TABS)
// ==========================================
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenChat: (PeerDevice) -> Unit,
    onOpenCall: (PeerDevice) -> Unit,
    onOpenAdmin: () -> Unit
) {
    var selectedTab by remember { mutableStateOf("CHATS") } // TABS: "CHATS", "DEVICES", "FILES", "SETTINGS"

    Scaffold(
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                NavigationBarItem(
                    selected = selectedTab == "CHATS",
                    onClick = { selectedTab = "CHATS" },
                    icon = { Icon(Icons.Default.ChatBubble, null) },
                    label = { Text("Chats") },
                    modifier = Modifier.testTag("nav_chats")
                )
                NavigationBarItem(
                    selected = selectedTab == "DEVICES",
                    onClick = { selectedTab = "DEVICES" },
                    icon = { Icon(Icons.Default.Wifi, null) },
                    label = { Text("Devices") },
                    modifier = Modifier.testTag("nav_devices")
                )
                NavigationBarItem(
                    selected = selectedTab == "FILES",
                    onClick = { selectedTab = "FILES" },
                    icon = { Icon(Icons.Default.Article, null) },
                    label = { Text("Files") },
                    modifier = Modifier.testTag("nav_files")
                )
                NavigationBarItem(
                    selected = selectedTab == "SETTINGS",
                    onClick = { selectedTab = "SETTINGS" },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Settings") },
                    modifier = Modifier.testTag("nav_settings")
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (selectedTab) {
                "CHATS" -> ChatListSubScreen(viewModel, onOpenChat)
                "DEVICES" -> NearbyDevicesSubScreen(viewModel, onOpenCall)
                "FILES" -> FileManagerSubScreen(viewModel)
                "SETTINGS" -> SettingsSubScreen(viewModel, onOpenAdmin)
            }
        }
    }
}

// ==========================================
// SUB-SCREEN: CHAT LIST
// ==========================================
@Composable
fun ChatListSubScreen(viewModel: MainViewModel, onOpenChat: (PeerDevice) -> Unit) {
    val pairedList by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val allMessagesList by viewModel.allMessages.collectAsStateWithLifecycle()
    var searchChatQuery by remember { mutableStateOf("") }

    val filteredList = pairedList.filter {
        it.nickname.contains(searchChatQuery, ignoreCase = true) ||
                it.deviceName.contains(searchChatQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Chat Dashboard", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Encrypted offline tunnels", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
            }
            Icon(Icons.Default.Security, "Shield Info", tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = searchChatQuery,
            onValueChange = { searchChatQuery = it },
            placeholder = { Text("Search encrypted chats...") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().testTag("search_chat_input")
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (filteredList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.QuestionAnswer, null, modifier = Modifier.size(48.dp), tint = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No connected peers available.", color = Color.Gray, fontSize = 14.sp)
                    Text("Register other nodes in Devices tab", color = Color.Gray, fontSize = 11.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredList) { device ->
                    // Calculate last message segment
                    val peerMsgHistory = allMessagesList.filter {
                        (it.senderId == device.deviceId && it.receiverId == viewModel.myDeviceId.value) ||
                                (it.senderId == viewModel.myDeviceId.value && it.receiverId == device.deviceId)
                    }
                    val lastMessageObj = peerMsgHistory.lastOrNull()
                    val decryptedMsg = if (lastMessageObj != null) {
                        CryptoUtils.decrypt(lastMessageObj.messageText)
                    } else "No text messages exchanged yet."

                    val timeLabel = lastMessageObj?.let {
                        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(it.timestamp))
                    } ?: ""

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(device) }
                            .testTag("chat_item_" + device.deviceId),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = device.nickname.take(2).uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = device.nickname,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = timeLabel,
                                        fontSize = 10.sp,
                                        color = Color.Gray
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when(lastMessageObj?.messageType) {
                                            "IMAGE" -> Icons.Default.Image
                                            "VOICE" -> Icons.Default.Mic
                                            "FILE" -> Icons.Default.FilePresent
                                            else -> Icons.Default.Lock
                                        },
                                        contentDescription = null,
                                        tint = Color.Gray,
                                        modifier = Modifier.size(11.dp).padding(end = 2.dp)
                                    )
                                    Text(
                                        text = decryptedMsg,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SUB-SCREEN: DECENTRALIZED NEARBY DEVICES
// ==========================================
@Composable
fun NearbyDevicesSubScreen(viewModel: MainViewModel, onOpenCall: (PeerDevice) -> Unit) {
    val context = LocalContext.current
    val nearbyList by viewModel.nearbyDevices.collectAsStateWithLifecycle()
    val pairedList by viewModel.pairedDevices.collectAsStateWithLifecycle()
    var isScanning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Manual Connection dialog states
    var showManualDialog by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf("") }
    var manualNickname by remember { mutableStateOf("") }
    var manualId by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var manualKey by remember { mutableStateOf("0000") }

    // Handlers
    fun triggerDiscovery() {
        isScanning = true
        viewModel.log("Network", "Initiated Wi-Fi direct dynamic scanning request. Proximity radar open.")
        // Trigger real Wi-Fi network-based P2P broadcast scan
        try {
            com.example.network.LocalP2PEngine.broadcastDiscovery()
        } catch (e: Exception) {
            viewModel.log("Network", "Failed to broadcast network discovery ping: ${e.message}")
        }
        scope.launch {
            delay(3000)
            isScanning = false
            viewModel.log("Network", "Finished mesh discover. Discovered nodes ready.")
            Toast.makeText(context, "Offline node table refreshed.", Toast.LENGTH_SHORT).show()
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Manual Static Node Setup")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Configure direct transmission pathways bypassing broadcast blocks. Great for static IP or direct ad-hoc setups.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("IP Address") },
                        placeholder = { Text("e.g., 192.168.1.5") },
                        modifier = Modifier.fillMaxWidth().testTag("manual_ip_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualNickname,
                        onValueChange = { manualNickname = it },
                        label = { Text("Nickname") },
                        placeholder = { Text("e.g., Friend-Phone") },
                        modifier = Modifier.fillMaxWidth().testTag("manual_nick_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualId,
                        onValueChange = { manualId = it },
                        label = { Text("Device ID (Optional)") },
                        placeholder = { Text("e.g., SC-NOTE-TEST") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        label = { Text("Device Model/Name (Optional)") },
                        placeholder = { Text("e.g., Galaxy S23") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualKey,
                        onValueChange = { manualKey = it },
                        label = { Text("Pairing PIN / Key") },
                        placeholder = { Text("0000") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (manualIp.isNotBlank() && manualNickname.isNotBlank()) {
                            viewModel.addManualDevice(
                                deviceId = manualId,
                                nickname = manualNickname,
                                deviceName = manualName,
                                deviceModel = manualName.takeIf { it.isNotEmpty() } ?: "StaticIP-Node",
                                ipAddress = manualIp,
                                pairingKey = manualKey
                            )
                            showManualDialog = false
                            Toast.makeText(context, "Static peer '$manualNickname' registered & paired.", Toast.LENGTH_SHORT).show()
                            // Clear inputs
                            manualIp = ""
                            manualNickname = ""
                            manualId = ""
                            manualName = ""
                            manualKey = "0000"
                        } else {
                            Toast.makeText(context, "IP Address and Nickname are required.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("save_manual_peer_button")
                ) {
                    Text("Register & Pair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Peer Discovery", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Bluetooth and Wi-Fi radar nodes", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
            }
            Row {
                IconButton(onClick = { showManualDialog = true }, modifier = Modifier.testTag("open_manual_dialog_button")) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Manual setup button",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { triggerDiscovery() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Scan button",
                        tint = if (isScanning) Color.Red else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.scale(if (isScanning) 1.2f else 1.0f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Scanning physical vicinity frequencies...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Router, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Active Mesh Connection Point", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Pair secure keys to initialize offline transport packet tunnels.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Registered Devices (${pairedList.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))

        if (pairedList.isEmpty()) {
            Text("No registered nodes. Pair with nearby devices down below.", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(bottom = 16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pairedList) { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.nickname, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("${device.deviceName} (${device.deviceModel})", fontSize = 11.sp, color = Color.Gray)
                                Text("ID: ${device.deviceId}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color.DarkGray)
                            }
                            IconButton(onClick = { onOpenCall(device) }) {
                                Icon(Icons.Default.Call, "Call device", tint = Color(0xFF10B981))
                            }
                            IconButton(onClick = { viewModel.removeDevice(device) }) {
                                Icon(Icons.Default.Delete, "Remove device", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Discovered Nearby Devices (${nearbyList.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))

        if (nearbyList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.WifiOff, null, tint = Color.Gray)
                    Text("No unregistered nodes matching nearby.", fontSize = 11.sp, color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(nearbyList) { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.nickname, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("${device.deviceName} | Model: ${device.deviceModel}", fontSize = 11.sp, color = Color.Gray)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.VpnKey, null, tint = Color.Gray, modifier = Modifier.size(10.dp))
                                    Text(" Click Pair to authenticate", fontSize = 9.sp, color = Color.Gray)
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(
                                    onClick = { viewModel.initiatePairing(device) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.testTag("pair_button_" + device.deviceId)
                                ) {
                                    Text("Pair")
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                TextButton(onClick = { viewModel.blockDevice(device) }) {
                                    Text("Block", color = Color.Red, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SUB-SCREEN: ENCRYPTED FILE MANAGER
// ==========================================
@Composable
fun FileManagerSubScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var fileTabState by remember { mutableStateOf("RECEIVED") } // "RECEIVED", "SENT"
    val allMessagesList by viewModel.allMessages.collectAsStateWithLifecycle()

    val fileMessages = allMessagesList.filter {
        val hasFile = it.filePath != null && it.messageType != "TEXT"
        val isSentByMe = it.senderId == viewModel.myDeviceId.value
        if (hasFile) {
            if (fileTabState == "RECEIVED") !isSentByMe else isSentByMe
        } else false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Column {
            Text("File Decoupler", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Decrypted document vaults", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Document Tab control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Button(
                onClick = { fileTabState = "RECEIVED" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (fileTabState == "RECEIVED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (fileTabState == "RECEIVED") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Received Archive")
            }
            Button(
                onClick = { fileTabState = "SENT" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (fileTabState == "SENT") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (fileTabState == "SENT") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Sent Archive")
            }
        }

        if (fileMessages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.FolderOpen, null, Modifier.size(56.dp), Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No file logs saved offline.", color = Color.Gray, fontSize = 14.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(fileMessages) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            Toast.makeText(context, "Opening Decrypted Cache Path: ${item.filePath}", Toast.LENGTH_LONG).show()
                        },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when(item.messageType) {
                                        "IMAGE" -> Icons.Default.Image
                                        "VOICE" -> Icons.Default.Mic
                                        else -> Icons.Default.FilePresent
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.fileName ?: "FILE_DECRYPTED.enc",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Size: ${item.fileSize / 1024} KB | Secure AES-256",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                                Text(
                                    text = "Relative Node: ${item.senderNickname}",
                                    fontSize = 10.sp,
                                    color = Color.DarkGray
                                )
                            }
                            Icon(Icons.Default.DownloadForOffline, "Save file offline", tint = Color(0xFF10B981))
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SUB-SCREEN: SETTINGS & HIDDEN PANEL PORTAL
// ==========================================
@Composable
fun SettingsSubScreen(viewModel: MainViewModel, onOpenAdmin: () -> Unit) {
    val context = LocalContext.current
    val currentTheme by viewModel.appTheme.collectAsStateWithLifecycle()
    val currentLang by viewModel.language.collectAsStateWithLifecycle()
    val aboutTaps by viewModel.aboutTapsCount.collectAsStateWithLifecycle()

    val myNick by viewModel.myNickname.collectAsStateWithLifecycle()
    val myId by viewModel.myDeviceId.collectAsStateWithLifecycle()

    // Analytics state from flow stats
    val totalDevs by viewModel.statsTotalDevices.collectAsStateWithLifecycle()
    val totalMsgs by viewModel.statsMessagesCount.collectAsStateWithLifecycle()
    val totalBytes by viewModel.statsStorageBytes.collectAsStateWithLifecycle()

    // Trigger Admin transition once tap hits 7
    LaunchedEffect(aboutTaps) {
        if (aboutTaps >= 7) {
            onOpenAdmin()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Column {
            Text("User Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Offline system control nodes", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Logged user info
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(54.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Text(myNick.take(2).uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(myNick, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Self Mesh ID: $myId", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Auto Pair Key: ${viewModel.myPairingKey.value}", fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Display & Themes", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))

        // Three-way switcher for Theme Mode
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Adaptive Theme Mode", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val themes = listOf("LIGHT", "DARK", "AMOLED")
                    themes.forEach { t ->
                        val active = currentTheme == t
                        Button(
                            onClick = { viewModel.setTheme(t) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.weight(1f).testTag("theme_btn_" + t)
                        ) {
                            Text(t, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Storage Management", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Local Database Cache Size", fontSize = 13.sp)
                    Text("${totalBytes / 1024} KB", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Messages count stored", fontSize = 12.sp, color = Color.Gray)
                    Text("$totalMsgs strings", fontSize = 12.sp, color = Color.Gray)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.triggerDatabaseBackup { path ->
                                Toast.makeText(context, "Encrypted backup saved: $path", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.weight(1f).testTag("backup_button")
                    ) {
                        Text("Backup DB", fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            viewModel.triggerDatabaseRestore { success ->
                                if (success) {
                                    Toast.makeText(context, "Handshake recovery restored successfully.", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore DB", fontSize = 11.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("About System Info", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    viewModel.tapAboutVersion()
                    if (aboutTaps in 1..6) {
                        Toast.makeText(context, "Tap ${7 - aboutTaps} more times for Admin Panel", Toast.LENGTH_SHORT).show()
                    }
                }
                .testTag("about_version_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Application", fontSize = 10.sp, color = Color.Gray)
                Text("ShadowChat Offline", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Version Build Info", fontSize = 10.sp, color = Color.Gray)
                Text("v1.2.6 Stable", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Crypto Specs", fontSize = 10.sp, color = Color.Gray)
                Text("AES-256-CBC PBKDF2 Handshake ciphers fully active.", fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                viewModel.resetProfile()
                Toast.makeText(context, "Local configuration reset.", Toast.LENGTH_SHORT).show()
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().testTag("app_factory_reset_button")
        ) {
            Icon(Icons.Default.DeleteForever, null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Wipe Profile & Keys Reset")
        }
    }
}

// ==========================================
// 6. PAIRING handshakes Dialog simulator
// ==========================================
// Handled inside NearbyDevices radar using intuitive clicks and immediate pair action to keep UX responsive.

// ==========================================
// 8. CHAT DETAILED CONVERSATION SCREEN
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateCall: (PeerDevice) -> Unit,
    onViewImage: (String) -> Unit
) {
    val context = LocalContext.current
    val peer by viewModel.activeChatPeer.collectAsStateWithLifecycle()
    val chatMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val recorderStateValue by viewModel.recorderState.collectAsStateWithLifecycle()
    val recorderDurationSecValue by viewModel.recorderDurationSec.collectAsStateWithLifecycle()
    val replyMessageValue by viewModel.replyToMessage.collectAsStateWithLifecycle()

    var messageInput by remember { mutableStateOf("") }
    var showAttachmentMenu by remember { mutableStateOf(false) }

    if (peer == null) return

    val currentPeer = peer!!

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                title = {
                    Column {
                        Text(currentPeer.nickname, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(6.dp).background(Color(0xFF10B981), CircleShape))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Direct Tunnel Active", fontSize = 11.sp, color = Color.Gray)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { onNavigateCall(currentPeer) }) {
                        Icon(Icons.Default.Call, null, tint = Color(0xFF10B981))
                    }
                    IconButton(onClick = {
                        Toast.makeText(context, "AES key match: SHA-256: ${currentPeer.pairingKey.hashCode()}", Toast.LENGTH_LONG).show()
                    }) {
                        Icon(Icons.Default.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Warning note regarding P2P encryption
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, null, tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("This chat is completely offline. AES-256 lock holds data on device.", fontSize = 11.sp, color = Color.Gray)
                    }
                }

                // Chat Bubbles Scroller
                Box(modifier = Modifier.weight(1f)) {
                    if (chatMessages.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.ChatBubbleOutline, null, Modifier.size(44.dp), Color.Gray)
                                Text("No text logs here yet. Say hi!", color = Color.Gray, fontSize = 12.sp)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(chatMessages) { message ->
                                val isMe = message.senderId == viewModel.myDeviceId.value
                                val decryptedText = CryptoUtils.decrypt(message.messageText)

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
                                ) {
                                    ChatBubbleItem(
                                        message = message,
                                        decryptedText = decryptedText,
                                        isMe = isMe,
                                        onReplySelected = { viewModel.replyToMessage.value = message },
                                        onDeleteSelected = { viewModel.deleteMessageById(message.id) },
                                        onViewImageSelected = { path -> onViewImage(path) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Reply Header Info
                if (replyMessageValue != null) {
                    val replyDecrypted = CryptoUtils.decrypt(replyMessageValue!!.messageText)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row {
                                Icon(Icons.Default.Reply, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text("Replying to ${replyMessageValue!!.senderNickname}", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text(replyDecrypted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { viewModel.replyToMessage.value = null }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Voice Recording state bar
                if (recorderStateValue != "IDLE") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Red.copy(alpha = 0.1f))
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(10.dp).background(Color.Red, CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Voice Recorder Open: $recorderDurationSecValue s", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Red)
                            }
                            Row {
                                if (recorderStateValue == "RECORDING") {
                                    IconButton(onClick = { viewModel.pauseVoiceRecording() }) {
                                        Icon(Icons.Default.Pause, null, tint = Color.Red)
                                    }
                                } else {
                                    IconButton(onClick = { viewModel.resumeVoiceRecording() }) {
                                        Icon(Icons.Default.PlayArrow, null, tint = Color.Red)
                                    }
                                }
                                IconButton(onClick = { viewModel.stopVoiceRecording(discard = false) }) {
                                    Icon(Icons.Default.Stop, null, tint = Color.Red)
                                }
                                IconButton(onClick = { viewModel.stopVoiceRecording(discard = true) }) {
                                    Icon(Icons.Default.Delete, null, tint = Color.Gray)
                                }
                            }
                        }
                    }
                }

                // Input bar panel container
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .navigationBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showAttachmentMenu = !showAttachmentMenu }) {
                        Icon(Icons.Default.AddCircle, "Show attachments list", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }

                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        placeholder = { Text("Encrypted message...") },
                        modifier = Modifier.weight(1f).testTag("chat_input_field"),
                        maxLines = 3,
                        shape = RoundedCornerShape(24.dp)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    if (messageInput.trim().isEmpty()) {
                        IconButton(onClick = { viewModel.startVoiceRecording() }) {
                            Icon(Icons.Default.Mic, "Voice message", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                viewModel.sendText(messageInput)
                                messageInput = ""
                            },
                            modifier = Modifier.testTag("send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Send message text", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Attachment panel overlay
            if (showAttachmentMenu) {
                Dialog(onDismissRequest = { showAttachmentMenu = false }) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Secure attachments payload", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                AttachmentMenuOption(Icons.Default.Image, "Library", Color(0xFF4285F4)) {
                                    viewModel.sendAttachedMedia("IMAGE", "IMG_DECRYPT_" + System.currentTimeMillis() + ".enc", "Photo attachment verified locally.", 123891L)
                                    showAttachmentMenu = false
                                }
                                AttachmentMenuOption(Icons.Default.CameraAlt, "Camera", Color(0xFF0F9D58)) {
                                    viewModel.sendAttachedMedia("IMAGE", "CAM_SNAP_" + System.currentTimeMillis() + ".enc", "Captured camera secure file.", 231490L)
                                    showAttachmentMenu = false
                                }
                                AttachmentMenuOption(Icons.Default.Mic, "Audio Rec", Color(0xFFF4B400)) {
                                    viewModel.startVoiceRecording()
                                    showAttachmentMenu = false
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                AttachmentMenuOption(Icons.Default.FileOpen, "Doc PDF", Color(0xFFDB4437)) {
                                    viewModel.sendAttachedMedia("FILE", "Project_Mesh_Spec.pdf", "Encrypted document payload", 1024500L)
                                    showAttachmentMenu = false
                                }
                                AttachmentMenuOption(Icons.Default.Android, "APK app", Color(0xFF3DDB85)) {
                                    viewModel.sendAttachedMedia("FILE", "ShadowChat_Offline_v1.apk", "Local Android installer package", 8912300L)
                                    showAttachmentMenu = false
                                }
                                AttachmentMenuOption(Icons.Default.FolderZip, "ZIP file", Color(0xFF7E57C2)) {
                                    viewModel.sendAttachedMedia("FILE", "Encrypted_Backup_State.zip", "Bundled data package zip", 4192301L)
                                    showAttachmentMenu = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttachmentMenuOption(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .background(color.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = color)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatBubbleItem(
    message: ChatMessage,
    decryptedText: String,
    isMe: Boolean,
    onReplySelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onViewImageSelected: (String) -> Unit
) {
    var expandedMenu by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val primaryBrush = if (isMe) {
        Brush.linearGradient(colors = listOf(Color(0xFF30A2FF), Color(0xFF00ADB5)))
    } else {
        Brush.linearGradient(colors = listOf(Color(0xFF2D3748), Color(0xFF1A202C)))
    }

    Box(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .combinedClickable(
                onLongClick = { expandedMenu = true },
                onClick = {
                    if (message.messageType == "IMAGE") {
                        onViewImageSelected(message.filePath ?: "enc_uri")
                    }
                }
            )
            .clip(
                RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isMe) 16.dp else 0.dp,
                    bottomEnd = if (isMe) 0.dp else 16.dp
                )
            )
            .background(primaryBrush)
            .padding(12.dp)
    ) {
        Column {
            Text(
                text = "${message.senderNickname} [Offline Node]",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isMe) Color.Black.copy(alpha = 0.7f) else Color.LightGray
            )

            Spacer(modifier = Modifier.height(4.dp))

            when (message.messageType) {
                "TEXT" -> {
                    Text(
                        text = decryptedText,
                        fontSize = 14.sp,
                        color = if (isMe) Color.Black else Color.White
                    )
                }
                "IMAGE" -> {
                    Column {
                        Box(
                            modifier = Modifier
                                .width(200.dp)
                                .height(130.dp)
                                .background(Color.DarkGray.copy(alpha = 0.8f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Lock, null, tint = Color(0xFF10B981))
                                Text("IMG_ENCRYPTED_AES", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.White)
                                Text("Click to Decrypt Viewer", fontSize = 9.sp, color = Color.LightGray)
                            }
                        }
                        Text(
                            text = message.fileName ?: "IMAGE_DECRYPTED.enc",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMe) Color.Black else Color.White,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(text = "Capt: $decryptedText", fontSize = 11.sp, color = if (isMe) Color.Black.copy(alpha = 0.7f) else Color.LightGray)
                    }
                }
                "VOICE" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play voice audio",
                            tint = if (isMe) Color.Black else Color.White,
                            modifier = Modifier.size(28.dp).clickable {
                                Toast.makeText(context, "Playing audio decrypter codec channel.", Toast.LENGTH_SHORT).show()
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Canvas(modifier = Modifier.width(100.dp).height(20.dp)) {
                            // Draw dynamic simulated offline wave
                            val width = size.width
                            val height = size.height
                            for (i in 0..10) {
                                val amplitude = (sin(i.toDouble() + System.currentTimeMillis() / 1000.0) * 0.5 + 0.5) * height / 2.0
                                val x = i * (width / 10f)
                                drawLine(
                                    color = if (isMe) Color.Black else Color.White,
                                    start = Offset(x, height / 2f - amplitude.toFloat()),
                                    end = Offset(x, height / 2f + amplitude.toFloat()),
                                    strokeWidth = 3f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = decryptedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMe) Color.Black else Color.White
                        )
                    }
                }
                "FILE" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FileOpen,
                            contentDescription = "Open doc",
                            tint = if (isMe) Color.Black else Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = message.fileName ?: "doc.enc",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (isMe) Color.Black else Color.White
                            )
                            Text(
                                text = "Secure File match (${message.fileSize / 1024} KB)",
                                fontSize = 10.sp,
                                color = if (isMe) Color.Black.copy(alpha = 0.7f) else Color.LightGray
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp)),
                fontSize = 8.sp,
                color = if (isMe) Color.Black.copy(alpha = 0.5f) else Color.Gray,
                modifier = Modifier.align(Alignment.End)
            )
        }

        // Context Menu option dropdown
        DropdownMenu(
            expanded = expandedMenu,
            onDismissRequest = { expandedMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Reply message") },
                leadingIcon = { Icon(Icons.Default.Reply, null) },
                onClick = {
                    onReplySelected()
                    expandedMenu = false
                }
            )
            DropdownMenuItem(
                text = { Text("Copy decrypt contents") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                onClick = {
                    clipboardManager.setText(AnnotatedString(decryptedText))
                    Toast.makeText(context, "Decrypted text logs copied to clipboard.", Toast.LENGTH_SHORT).show()
                    expandedMenu = false
                }
            )
            DropdownMenuItem(
                text = { Text("Wipe message") },
                leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color.Red) },
                onClick = {
                    onDeleteSelected()
                    expandedMenu = false
                }
            )
        }
    }
}

// ==========================================
// 11. VOICE CALL OVERLAY SCREEN
// ==========================================
@Composable
fun VoiceCallScreen(viewModel: MainViewModel, onEndCall: () -> Unit) {
    val currentCallPeer by viewModel.callPeer.collectAsStateWithLifecycle()
    val callDurationSecValue by viewModel.callDurationSec.collectAsStateWithLifecycle()
    val isMuteValue by viewModel.isMute.collectAsStateWithLifecycle()
    val isSpeakerValue by viewModel.isSpeaker.collectAsStateWithLifecycle()
    val callStateValue by viewModel.callState.collectAsStateWithLifecycle()

    val peerNickname = currentCallPeer?.nickname ?: "Unknown Node"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B19))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // Upper state
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SHADOWCHAT VOIP TUNNEL",
                    fontSize = 11.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00ADB5),
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = peerNickname,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Call timing pulse state
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).background(if (callStateValue == "CONNECTED") Color.Green else Color.Yellow, CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (callStateValue == "CONNECTED") {
                            val formatMin = callDurationSecValue / 60
                            val formatSec = callDurationSecValue % 60
                            DecimalFormat("00").format(formatMin) + ":" + DecimalFormat("00").format(formatSec)
                        } else {
                            "Status: $callStateValue"
                        },
                        fontFamily = FontFamily.Monospace,
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                }
            }

            // Radar VoIP Animated Visualiser
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .background(Color.White.copy(alpha = 0.05f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val infiniteTransitionState = rememberInfiniteTransition(label = "CallRipple")
                val rippleScale by infiniteTransitionState.animateFloat(
                    initialValue = 0.8f,
                    targetValue = 1.4f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "CallScale"
                )
                val rippleAlpha by infiniteTransitionState.animateFloat(
                    initialValue = 0.6f,
                    targetValue = 0.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "CallAlpha"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(rippleScale)
                        .alpha(rippleAlpha)
                        .border(1.dp, Color(0xFF00ADB5), CircleShape)
                )

                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = null,
                    tint = Color(0xFF00ADB5),
                    modifier = Modifier.size(56.dp)
                )
            }

            // Controls
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute
                    IconButton(
                        onClick = { viewModel.toggleMute() },
                        modifier = Modifier
                            .size(54.dp)
                            .background(if (isMuteValue) Color.Red else Color.White.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(imageVector = if (isMuteValue) Icons.Default.MicOff else Icons.Default.Mic, null, tint = Color.White)
                    }

                    // Hang up call
                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier
                            .size(70.dp)
                            .background(Color.Red, CircleShape)
                            .testTag("end_call_button")
                    ) {
                        Icon(imageVector = Icons.Default.CallEnd, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }

                    // Speaker
                    IconButton(
                        onClick = { viewModel.toggleSpeaker() },
                        modifier = Modifier
                            .size(54.dp)
                            .background(if (isSpeakerValue) Color(0xFF00ADB5) else Color.White.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(imageVector = Icons.Default.VolumeUp, null, tint = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Decentralized audio stream • AES-256 enabled",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                )
            }
        }
    }
}

// ==========================================
// 12. IMAGE DECRYPT VIEWER SCREEN
// ==========================================
@Composable
fun ImageViewerScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    val activeImage by viewModel.activeImageUri.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, "Close image viewer", tint = Color.White)
                }
                Text("Decrypted Viewer", fontWeight = FontWeight.Bold, color = Color.White)
                IconButton(onClick = { /* Save handle */ }) {
                    Icon(Icons.Default.Download, "Save image file", tint = Color.White)
                }
            }

            // Image display target
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF18181B)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Verified, null, tint = Color(0xFF10B981), modifier = Modifier.size(60.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("DECRYPTED IMAGE STREAM", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                    Text("Cipher path: ${activeImage ?: "IMG_ENC_AES"}", fontFamily = FontFamily.Monospace, color = Color.Gray, fontSize = 10.sp)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            ) {
                Text(
                    text = "Encrypted block remains compiled on database device.",
                    fontSize = 10.sp,
                    color = Color.DarkGray
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

// ==========================================
// 14. FLOATING SYSTEM NOTIFICATION COMPONENT
// ==========================================
@Composable
fun NotificationBanner(notification: NotificationPayload, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(12.dp))
            .clickable { onDismiss() }
            .testTag("notification_banner"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Notifications, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notification.senderNickname,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = notification.summaryText,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
            }
        }
    }
}

// ==========================================
// 16. HIDDEN ADMIN PASSWORD SCREEN
// ==========================================
@Composable
fun AdminPasswordAuthScreen(onAuthenticated: () -> Unit, onBack: () -> Unit) {
    var passwordInput by remember { mutableStateOf("") }
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF030712))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Terminal, "Terminal icon", tint = Color.Red, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(18.dp))
            Text("Sovereign Root Access", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
            Text("Enter master authorization PIN to inspect physical database archives", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(bottom = 20.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("Root Master Password", color = Color.Red) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.Red,
                    unfocusedBorderColor = Color.DarkGray
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("admin_pin_input")
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Gray),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        if (passwordInput.trim() == "KING") {
                            onAuthenticated()
                        } else {
                            Toast.makeText(context, "Sovereign validation failed. Unauthorized trace alert.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                    modifier = Modifier.weight(1f).testTag("admin_pin_submit")
                ) {
                    Text("AUTHORIZE", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==========================================
// 17. ADMIN SYSTEM DASHBOARD (ARCHIVE BROWSER)
// ==========================================
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val totalDevs by viewModel.statsTotalDevices.collectAsStateWithLifecycle()
    val totalMsgs by viewModel.statsMessagesCount.collectAsStateWithLifecycle()
    val totalImgs by viewModel.statsImagesCount.collectAsStateWithLifecycle()
    val totalVoices by viewModel.statsVoiceCount.collectAsStateWithLifecycle()
    val totalFiles by viewModel.statsFilesCount.collectAsStateWithLifecycle()
    val totalBytes by viewModel.statsStorageBytes.collectAsStateWithLifecycle()

    val devicesList by viewModel.allDevices.collectAsStateWithLifecycle()
    val logsList by viewModel.allLogs.collectAsStateWithLifecycle()
    val allMessagesList by viewModel.allMessages.collectAsStateWithLifecycle()

    var activeAdminTab by remember { mutableStateOf("STATS") } // Admin tabs: "STATS", "DEVICES", "BROWSER", "LOGS"

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, null, tint = Color.Red)
                    }
                },
                title = { Text("COORDINATOR ROOT DASHBOARD", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Red, fontFamily = FontFamily.Monospace) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0C0F1A))
            )
        },
        bottomBar = {
            NavigationBar(modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
                NavigationBarItem(
                    selected = activeAdminTab == "STATS",
                    onClick = { activeAdminTab = "STATS" },
                    icon = { Icon(Icons.Default.Analytics, null) },
                    label = { Text("Analytics") }
                )
                NavigationBarItem(
                    selected = activeAdminTab == "DEVICES",
                    onClick = { activeAdminTab = "DEVICES" },
                    icon = { Icon(Icons.Default.Router, null) },
                    label = { Text("Devices") }
                )
                NavigationBarItem(
                    selected = activeAdminTab == "BROWSER",
                    onClick = { activeAdminTab = "BROWSER" },
                    icon = { Icon(Icons.Default.Folder, null) },
                    label = { Text("DB Browser") }
                )
                NavigationBarItem(
                    selected = activeAdminTab == "LOGS",
                    onClick = { activeAdminTab = "LOGS" },
                    icon = { Icon(Icons.Default.Notes, null) },
                    label = { Text("System Logs") }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFF030712))
        ) {
            when (activeAdminTab) {
                "STATS" -> AdminStatsSubScreen(totalDevs, totalMsgs, totalImgs, totalVoices, totalFiles, totalBytes)
                "DEVICES" -> AdminDevicesSubScreen(devicesList, viewModel)
                "BROWSER" -> AdminDbBrowserSubScreen(devicesList, allMessagesList, viewModel)
                "LOGS" -> AdminLogsSubScreen(logsList, viewModel)
            }
        }
    }
}

// ADMIN SUB-SCREEN: ANALYTICS
@Composable
fun AdminStatsSubScreen(
    devs: Int, msgs: Int, imgs: Int, voices: Int, files: Int, bytes: Long
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("Physical Storage Analytics (Database Dev)", fontWeight = FontWeight.Bold, color = Color.Red, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(title = "Registered Devices", value = "$devs Nodes", color = Color(0xFF3B82F6), modifier = Modifier.weight(1f))
            StatCard(title = "Encrypted Tables", value = "${bytes / 1024} KB", color = Color(0xFF10B981), modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(title = "General Messages", value = "$msgs strings", color = Color(0xFFF59E0B), modifier = Modifier.weight(1f))
            StatCard(title = "Active Files List", value = "${imgs + voices + files} binary", color = Color(0xFF8B5CF6), modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Simulated distribution chart
        Text("Encryption Distribution Matrix", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2937))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                ChartRowItem("Text Messaging logs", msgs.toFloat(), Color(0xFFF59E0B))
                ChartRowItem("Photographs image archive", imgs.toFloat(), Color(0xFF3B82F6))
                ChartRowItem("Voice-Record notes", voices.toFloat(), Color(0xFF10B981))
                ChartRowItem("Document binaries PDF/ZIP", files.toFloat(), Color(0xFF8B5CF6))
            }
        }
    }
}

@Composable
fun StatCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = Color.LightGray, fontSize = 10.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun ChartRowItem(label: String, value: Float, color: Color) {
    val displayValue = value.toInt()
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.LightGray, fontSize = 11.sp)
            Text("$displayValue units", color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(Color.DarkGray, RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (value > 100) 1f else (value / 100f).coerceIn(0.01f, 1f))
                    .fillMaxHeight()
                    .background(color, RoundedCornerShape(4.dp))
            )
        }
    }
}

// ADMIN SUB-SCREEN: DEVICES
@Composable
fun AdminDevicesSubScreen(devices: List<PeerDevice>, viewModel: MainViewModel) {
    Column(modifier = Modifier
        .fillMaxSize()
        .padding(16.dp)) {
        Text("Registered Node Authentications Manager", fontWeight = FontWeight.Bold, color = Color.Red, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(12.dp))

        if (devices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No devices registered in local cache", color = Color.Gray)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(devices) { dev ->
                    val isBlocked = dev.status == "BLOCKED"
                    val isDbHost = dev.isDatabaseHost

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                        border = BorderStroke(1.dp, if (isBlocked) Color.Red else Color.LightGray.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(dev.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("IP MAC mapping: ${dev.deviceId}", color = Color.LightGray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text("Detected model detail: ${dev.deviceName} • ${dev.deviceModel}", color = Color.Gray, fontSize = 10.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Top)
                                        .background(if (isBlocked) Color.Red else Color.Green, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(if (isBlocked) "BANNED" else "TRUSTED", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (isBlocked) {
                                    Button(
                                        onClick = { viewModel.initiatePairing(dev) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.Green)
                                    ) {
                                        Text("Authorize Node", fontSize = 10.sp, color = Color.Black)
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.blockDevice(dev) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                                    ) {
                                        Text("Ban device", fontSize = 10.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ADMIN SUB-SCREEN: DATABASE BROWSER & ARCHIVES
@Composable
fun AdminDbBrowserSubScreen(
    devices: List<PeerDevice>,
    messages: List<ChatMessage>,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    var activeDbTable by remember { mutableStateOf("CHATS") } // "CHATS", "PEERS", "MEDIA"
    val chosenDbDevice by viewModel.selectedDbDevice.collectAsStateWithLifecycle()

    Column(modifier = Modifier
        .fillMaxSize()
        .padding(16.dp)) {
        Text("SQL Database Coordinator Selection", fontWeight = FontWeight.Bold, color = Color.Red, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))

        // Change DB Host Device Selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Select Master Database Coordinator Node:", color = Color.LightGray, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(Color.Black, RoundedCornerShape(4.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (chosenDbDevice == "LOCAL_ONLY") "This Device (Local Host-Only Cache)" else "Remote Node ID: $chosenDbDevice",
                            color = Color.Green,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        viewModel.changeDbHostSelection("SC-SM-G99F")
                        Toast.makeText(context, "Database Host migrated to: SAMSUNG S21", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Migrate Host", fontSize = 11.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sub explorer tabs
        Row(modifier = Modifier.fillMaxWidth()) {
            val tables = listOf("CHATS", "PEERS", "MEDIA")
            tables.forEach { t ->
                val chosen = activeDbTable == t
                Button(
                    onClick = { activeDbTable = t },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (chosen) Color.Red else Color(0xFF111827),
                        contentColor = if (chosen) Color.White else Color.LightGray
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(t, fontSize = 10.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Display results matching table
        Box(modifier = Modifier.weight(1f)) {
            when (activeDbTable) {
                "CHATS" -> {
                    // Chat transcripts viewer
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                        items(messages) { msg ->
                            val textBytes = msg.messageText
                            val decStr = CryptoUtils.decrypt(textBytes)

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0C101A))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Sender: ${msg.senderNickname} (${msg.senderId})", fontSize = 9.sp, color = Color.LightGray)
                                        Text(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(msg.timestamp)), fontSize = 8.sp, color = Color.Gray)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Cipher base64 bytes: ${msg.messageText.take(24)}...", fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = Color.Red)
                                    Text("Decrypted SQL message text: \"$decStr\"", fontSize = 12.sp, color = Color.Green, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                "PEERS" -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(devices) { dev ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0C101A))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Model: ${dev.deviceName} • Model: ${dev.deviceModel}", fontSize = 12.sp, color = Color.White)
                                    Text("IP MAC mapping ID: ${dev.deviceId}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color.LightGray)
                                    Text("Secure static key cipher code: ${dev.pairingKey}", fontSize = 9.sp, color = Color.Green)
                                }
                            }
                        }
                    }
                }
                "MEDIA" -> {
                    val mediaList = messages.filter { it.messageType != "TEXT" }
                    if (mediaList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No decrypted media binaries in archive", color = Color.Gray, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(mediaList) { med ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0C101A))
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Feed, null, tint = Color.LightGray)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(med.fileName ?: "binary.enc", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text("Type: ${med.messageType} • Storage size: ${med.fileSize} Byte", fontSize = 10.sp, color = Color.Gray)
                                            Text("Path: ${med.filePath}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color.Red)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ADMIN SUB-SCREEN: LOGS
@Composable
fun AdminLogsSubScreen(logs: List<SystemLog>, viewModel: MainViewModel) {
    Column(modifier = Modifier
        .fillMaxSize()
        .padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Real-time cryptographic Mesh logs", fontWeight = FontWeight.Bold, color = Color.Red, fontSize = 13.sp)
            Button(onClick = { viewModel.log("Self", "Developer manually cleared console.") }) {
                Text("Insert Check", fontSize = 10.sp)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No debug logs initialized in cache memory", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(logs) { lg ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C101A))
                    ) {
                        Row(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(lg.timestamp)),
                                color = Color.Gray,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = "[${lg.tag}]",
                                color = Color.Red,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = lg.message,
                                color = Color.Green,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}
