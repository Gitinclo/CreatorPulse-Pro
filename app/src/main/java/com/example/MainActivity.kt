package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.example.ai.GeminiStudioRepository
import com.example.auth.AuthScreen
import com.example.auth.configureAppCheck
import com.example.auth.signOut
import com.example.billing.PlayBillingRepository
import com.example.data.StudioPreferencesStore
import com.example.data.StudioRepository
import com.example.network.CompanionBackendContract
import com.example.ui.StudioViewModel
import com.example.ui.components.StudioBadgeChip
import com.example.ui.screens.ComplianceAndBillingScreen
import com.example.ui.screens.LiveLabAndScoutScreen
import com.example.ui.screens.PipelineStudioScreen
import com.example.ui.screens.RenderDeckScreen
import com.example.ui.theme.CreatorPulseTheme
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioObsidian
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class StudioNavTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    PIPELINE("Studio", Icons.Rounded.AutoAwesome, "nav_studio"),
    RENDER("Render", Icons.Rounded.HighQuality, "nav_render"),
    LIVE_LAB("Live Lab", Icons.Rounded.GraphicEq, "nav_live_lab"),
    COMPLIANCE("Compliance", Icons.Rounded.Shield, "nav_compliance")
}

@UnstableApi
class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: App Check MUST run before setContent, ViewModels, or any Firebase operation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            CreatorPulseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CreatorPulseRoot(widthSizeClass = widthSizeClass)
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun CreatorPulseRoot(widthSizeClass: WindowWidthSizeClass) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = signedInUser.uid
        key(uid) {
            AuthenticatedStudioShell(
                currentUserId = uid,
                displayName = signedInUser.displayName ?: signedInUser.email ?: "Creator",
                widthSizeClass = widthSizeClass
            )
        }
    }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String,
    displayName: String,
    widthSizeClass: WindowWidthSizeClass
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                StudioViewModel(
                    userId = currentUserId,
                    appContext = appCtx,
                    studioRepo = StudioRepository(db),
                    aiRepo = GeminiStudioRepository(),
                    prefsStore = StudioPreferencesStore(appCtx),
                    billingRepo = PlayBillingRepository(appCtx),
                    companionContract = CompanionBackendContract()
                )
            }
        }
    )

    val workspace by viewModel.workspace.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val rightsState by viewModel.rightsLedgerState.collectAsStateWithLifecycle()
    val settings by viewModel.clientSettings.collectAsStateWithLifecycle()
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val billingSnapshot by viewModel.billingSnapshot.collectAsStateWithLifecycle()
    val effectiveTier by viewModel.effectiveTier.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeTab = StudioNavTab.entries[selectedTabIndex.coerceIn(0, StudioNavTab.entries.lastIndex)]
    val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = StudioCarbonSlate,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Column {
                        Text(
                            text = "CreatorPulse Pro",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$displayName • ${workspace.activeProject.targetFrameRate} FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    StudioBadgeChip(
                        text = effectiveTier.title,
                        tint = ElectricCyan
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { signOut(credentialManager = credentialManager, scope = scope) },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out of CreatorPulse Pro"
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (!useNavigationRail) {
                NavigationBar(
                    containerColor = StudioCarbonSlate,
                    modifier = Modifier.border(1.dp, StudioHairlineBorder)
                ) {
                    StudioNavTab.entries.forEachIndexed { idx, tab ->
                        NavigationBarItem(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = StudioCarbonSlate,
                    modifier = Modifier
                        .fillMaxHeight()
                        .border(1.dp, StudioHairlineBorder)
                ) {
                    Spacer(Modifier.weight(0.2f))
                    StudioNavTab.entries.forEachIndexed { idx, tab ->
                        NavigationRailItem(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(22.dp)) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(StudioObsidian),
                contentAlignment = Alignment.TopCenter
            ) {
                when (activeTab) {
                    StudioNavTab.PIPELINE -> PipelineStudioScreen(
                        workspace = workspace,
                        projectsState = projectsState,
                        viewModel = viewModel
                    )
                    StudioNavTab.RENDER -> RenderDeckScreen(
                        workspace = workspace,
                        settings = settings,
                        viewModel = viewModel
                    )
                    StudioNavTab.LIVE_LAB -> LiveLabAndScoutScreen(
                        workspace = workspace,
                        settings = settings,
                        viewModel = viewModel
                    )
                    StudioNavTab.COMPLIANCE -> ComplianceAndBillingScreen(
                        workspace = workspace,
                        settings = settings,
                        profile = profile,
                        rightsState = rightsState,
                        billingSnapshot = billingSnapshot,
                        effectiveTier = effectiveTier,
                        viewModel = viewModel,
                        onSignOutAfterErasure = {
                            signOut(credentialManager = credentialManager, scope = scope)
                        }
                    )
                }
            }
        }
    }
}
