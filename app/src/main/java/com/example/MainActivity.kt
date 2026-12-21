package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.ui.MainViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromGoogle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.example.ui.navigation.AppDestination
import com.example.ui.screens.AddPaymentScreen
import com.example.ui.screens.AddVehicleScreen
import com.example.ui.screens.AllTransactionsScreen
import com.example.ui.screens.DailyReportScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MonthlyYearlyReportScreen
import com.example.ui.screens.RangeReportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VehicleHistoryScreen
import com.example.ui.theme.PubuduSweetsTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val settingsStore = remember(context) { SettingsDataStore(context.applicationContext) }
            val appSettings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            val credentialManager = remember(context) { CredentialManager.create(context) }
            val scope = rememberCoroutineScope()

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            PubuduSweetsTheme(themeMode = appSettings.themeMode) {
                val user = currentUser
                if (user == null) {
                    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                } else {
                    val uid = user.uid
                    key(uid) {
                        val viewModel: MainViewModel = viewModel(
                            key = uid,
                            factory = MainViewModel.Factory(context, uid),
                        )
                        val settings by viewModel.settings.collectAsStateWithLifecycle()
                        PubuduSweetsApp(
                            viewModel = viewModel,
                            settings = settings,
                            userEmail = user.email,
                            userDisplayName = user.displayName,
                            onSignOut = {
                                signOutFromGoogle(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = { currentUser = null },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PubuduSweetsApp(
    viewModel: MainViewModel,
    settings: AppSettings,
    userEmail: String?,
    userDisplayName: String?,
    onSignOut: () -> Unit,
) {
    val dashboardStats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(syncError) {
        syncError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSyncError()
        }
    }

    if (currentDestination != AppDestination.DASHBOARD) {
        BackHandler {
            currentDestination = AppDestination.DASHBOARD
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 840.dp

        val navigateTo: (AppDestination) -> Unit = { dest ->
            currentDestination = dest
            if (!isExpandedScreen) {
                scope.launch { drawerState.close() }
            }
        }

        val mainContent: @Composable () -> Unit = {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 0.dp,
                    ) {
                        Column {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                navigationIcon = {
                                    if (!isExpandedScreen) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("open_drawer_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Menu,
                                                contentDescription = stringResource(R.string.cd_open_menu),
                                            )
                                        }
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = currentDestination.title,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = settings.shopName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                actions = {
                                    if (currentDestination != AppDestination.SETTINGS) {
                                        IconButton(
                                            onClick = { navigateTo(AppDestination.SETTINGS) },
                                            modifier = Modifier.testTag("topbar_settings_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Settings,
                                                contentDescription = "Settings",
                                            )
                                        }
                                    }
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                },
                bottomBar = {
                    if (!isExpandedScreen) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                AppDestination.bottomBarItems.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.title,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.shortTitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp),
                    ) {
                        Crossfade(
                            targetState = currentDestination,
                            animationSpec = tween(durationMillis = 180),
                            label = "screen_transition",
                        ) { destination ->
                            when (destination) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    stats = dashboardStats,
                                    settings = settings,
                                    onNavigate = navigateTo,
                                )
                                AppDestination.ADD_VEHICLE -> AddVehicleScreen(
                                    viewModel = viewModel,
                                    onGoToPayment = { navigateTo(AppDestination.ADD_PAYMENT) },
                                    onRegisteredOnly = { navigateTo(AppDestination.VEHICLE_HISTORY) },
                                )
                                AppDestination.ADD_PAYMENT -> AddPaymentScreen(
                                    viewModel = viewModel,
                                    onSavedNavigateHome = { navigateTo(AppDestination.DASHBOARD) },
                                )
                                AppDestination.VEHICLE_HISTORY -> VehicleHistoryScreen(
                                    viewModel = viewModel,
                                    onAddPaymentForVehicle = { vehicle ->
                                        viewModel.selectVehicleForPayment(vehicle)
                                        navigateTo(AppDestination.ADD_PAYMENT)
                                    },
                                    onNavigateToAddVehicle = { navigateTo(AppDestination.ADD_VEHICLE) },
                                )
                                AppDestination.ALL_TRANSACTIONS -> AllTransactionsScreen(
                                    viewModel = viewModel,
                                    onAddPayment = { navigateTo(AppDestination.ADD_PAYMENT) },
                                )
                                AppDestination.DAILY_REPORTS -> DailyReportScreen(viewModel = viewModel)
                                AppDestination.RANGE_REPORTS -> RangeReportScreen(viewModel = viewModel)
                                AppDestination.MONTHLY_REPORTS -> MonthlyYearlyReportScreen(viewModel = viewModel)
                                AppDestination.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    userEmail = userEmail,
                                    userDisplayName = userDisplayName,
                                    onSignOut = onSignOut,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isExpandedScreen) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.width(268.dp),
                    ) {
                        DrawerContent(
                            settings = settings,
                            userEmail = userEmail,
                            currentDestination = currentDestination,
                            onSelect = navigateTo,
                            onSignOut = onSignOut,
                        )
                    }
                },
                content = mainContent,
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.width(288.dp),
                    ) {
                        DrawerContent(
                            settings = settings,
                            userEmail = userEmail,
                            currentDestination = currentDestination,
                            onSelect = navigateTo,
                            onSignOut = onSignOut,
                        )
                    }
                },
                content = mainContent,
            )
        }
    }
}

@Composable
private fun DrawerContent(
    settings: AppSettings,
    userEmail: String?,
    currentDestination: AppDestination,
    onSelect: (AppDestination) -> Unit,
    onSignOut: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.pubudu_app_icon_1797850766755),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = settings.shopName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "LKR Ledger • Cloud Sync",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(10.dp))

        val sections = listOf("Overview", "Operations", "Records", "Reports", "System")
        sections.forEach { sectionName ->
            val items = AppDestination.entries.filter { it.section == sectionName }
            if (items.isNotEmpty()) {
                Text(
                    text = sectionName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
                items.forEach { dest ->
                    val selected = dest == currentDestination
                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = dest.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        selected = selected,
                        onClick = { onSelect(dest) },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.title,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(8.dp))
        if (!userEmail.isNullOrBlank()) {
            Text(
                text = userEmail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }
        NavigationDrawerItem(
            label = { Text("Sign Out", style = MaterialTheme.typography.bodyMedium) },
            selected = false,
            onClick = onSignOut,
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = "Sign Out",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            },
            shape = RoundedCornerShape(10.dp),
            colors = NavigationDrawerItemDefaults.colors(
                unselectedTextColor = MaterialTheme.colorScheme.error,
                unselectedIconColor = MaterialTheme.colorScheme.error,
            ),
        )
    }
}
