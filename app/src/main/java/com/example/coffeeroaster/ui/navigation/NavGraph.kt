package com.example.coffeeroaster.ui.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.coffeeroaster.data.backup.BackupData
import com.example.coffeeroaster.data.backup.BackupManager
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.model.SessionToProfileConverter
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.ui.components.CoffeeBottomBar
import com.example.coffeeroaster.ui.components.CoffeeTopBar
import com.example.coffeeroaster.ui.components.RestorePreviewDialog
import com.example.coffeeroaster.ui.screens.beans.BeanDetailScreen
import com.example.coffeeroaster.ui.screens.beans.BeanEditScreen
import com.example.coffeeroaster.ui.screens.beans.BeanLibraryScreen
import com.example.coffeeroaster.ui.screens.history.HistoryScreen
import com.example.coffeeroaster.ui.screens.history.SessionDetailScreen
import com.example.coffeeroaster.ui.screens.profiles.ProfileEditScreen
import com.example.coffeeroaster.ui.screens.roast.RoastScreen
import com.example.coffeeroaster.ui.viewmodel.BeanDetailViewModel
import com.example.coffeeroaster.ui.viewmodel.BeanEditViewModel
import com.example.coffeeroaster.ui.viewmodel.BeanLibraryViewModel
import com.example.coffeeroaster.ui.viewmodel.CoffeeRoasterViewModelFactory
import com.example.coffeeroaster.ui.viewmodel.HistoryViewModel
import com.example.coffeeroaster.ui.viewmodel.ProfileEditViewModel
import com.example.coffeeroaster.ui.viewmodel.RoastViewModel
import com.example.coffeeroaster.ui.viewmodel.SessionDetailViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TheCoffeeRoasterApp(
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val database = remember { AppDatabase.getInstance(context) }
    val repository = remember { CoffeeRoasterRepositoryImpl(database) }
    val factory = remember { CoffeeRoasterViewModelFactory(repository, context) }
    val activeRoastManager = remember { ActiveRoastManager.getInstance(context) }
    val activeState by activeRoastManager.state.collectAsState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val navItems = getBottomNavItems()
    val activeTabRoute = when {
        currentRoute?.startsWith("beans") == true || currentRoute?.startsWith("profiles") == true -> Screen.BEAN_LIBRARY
        currentRoute?.startsWith("history") == true -> Screen.HISTORY
        currentRoute == Screen.ROAST -> Screen.ROAST
        else -> Screen.BEAN_LIBRARY
    }
    val currentItem = navItems.find { it.route == activeTabRoute }
    val isTopBarVisible = currentRoute in listOf(Screen.BEAN_LIBRARY, Screen.ROAST, Screen.HISTORY)
    val currentScreenTitle = currentItem?.title ?: "The Coffee Roaster"

    var pendingRestoreData by remember { mutableStateOf<BackupData?>(null) }
    var backupErrorText by remember { mutableStateOf<String?>(null) }

    // SAF Create Document launcher for Export
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val jsonString = BackupManager.exportBackupJson(database)
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(jsonString.toByteArray(Charsets.UTF_8))
                    }
                    withContext(Dispatchers.Main) {
                        snackbarHostState.showSnackbar("Backup successfully exported.")
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        backupErrorText = "Export failed: ${e.localizedMessage}"
                    }
                }
            }
        }
    }

    // SAF Open Document launcher for Restore
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val jsonString = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        inputStream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: ""
                    val parsedBackup = BackupManager.parseAndValidateBackup(jsonString)
                    withContext(Dispatchers.Main) {
                        pendingRestoreData = parsedBackup
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        backupErrorText = "Invalid Backup File: ${e.localizedMessage}"
                    }
                }
            }
        }
    }

    // Error Alert Dialog for Backup/Restore failures
    if (backupErrorText != null) {
        AlertDialog(
            onDismissRequest = { backupErrorText = null },
            title = { Text("Backup Error") },
            text = { Text(backupErrorText!!) },
            confirmButton = {
                TextButton(onClick = { backupErrorText = null }) {
                    Text("OK")
                }
            }
        )
    }

    // Restore Preview & Confirmation Dialog
    if (pendingRestoreData != null) {
        val backupToRestore = pendingRestoreData!!
        RestorePreviewDialog(
            backupData = backupToRestore,
            onDismiss = { pendingRestoreData = null },
            onConfirmRestore = {
                pendingRestoreData = null
                scope.launch(Dispatchers.IO) {
                    try {
                        BackupManager.restoreBackupDataTransactionally(database, backupToRestore)
                        withContext(Dispatchers.Main) {
                            snackbarHostState.showSnackbar("Application data successfully restored.")
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            backupErrorText = "Restore failed: ${e.localizedMessage}"
                        }
                    }
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (isTopBarVisible) {
                CoffeeTopBar(
                    title = currentScreenTitle,
                    isRoastActive = activeState.isActive,
                    onBackupClick = {
                        if (!activeState.isActive) {
                            exportLauncher.launch(BackupManager.generateDefaultBackupFilename())
                        }
                    },
                    onRestoreClick = {
                        if (!activeState.isActive) {
                            restoreLauncher.launch(arrayOf("application/json", "*/*"))
                        }
                    }
                )
            }
        },
        bottomBar = {
            CoffeeBottomBar(
                currentRoute = activeTabRoute,
                onNavigateToDestination = { item ->
                    when (item.route) {
                        Screen.BEAN_LIBRARY -> {
                            navController.popBackStack(Screen.BEAN_LIBRARY, inclusive = false)
                        }
                        Screen.ROAST -> {
                            if (currentRoute != Screen.ROAST) {
                                navController.navigate(Screen.ROAST) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = false
                                    }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            }
                        }
                        Screen.HISTORY -> {
                            if (currentRoute == "history/detail/{sessionId}") {
                                navController.popBackStack(Screen.HISTORY, inclusive = false)
                            } else if (currentRoute != Screen.HISTORY) {
                                navController.navigate(Screen.HISTORY) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = false
                                    }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            }
                        }
                    }
                }
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.BEAN_LIBRARY,
            modifier = Modifier.padding(innerPadding)
        ) {
            // Bean Library Tab
            composable(Screen.BEAN_LIBRARY) {
                val libraryViewModel: BeanLibraryViewModel = viewModel(factory = factory)
                BeanLibraryScreen(
                    viewModel = libraryViewModel,
                    onAddBeanClick = {
                        navController.navigate("beans/edit/-1")
                    },
                    onBeanClick = { beanId ->
                        navController.navigate("beans/detail/$beanId")
                    }
                )
            }

            // Bean Detail
            composable(
                route = "beans/detail/{beanId}",
                arguments = listOf(navArgument("beanId") { type = NavType.LongType })
            ) { entry ->
                val beanId = entry.arguments?.getLong("beanId") ?: -1L
                val detailViewModel: BeanDetailViewModel = viewModel(factory = factory)
                val roastViewModel: RoastViewModel = viewModel(factory = factory)
                BeanDetailScreen(
                    beanId = beanId,
                    viewModel = detailViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onEditBean = { id -> navController.navigate("beans/edit/$id") },
                    onAddProfile = { id -> navController.navigate("profiles/edit/$id/-1") },
                    onEditProfile = { bId, pId -> navController.navigate("profiles/edit/$bId/$pId") },
                    onSessionClick = { sessionId -> navController.navigate("history/detail/$sessionId") },
                    onStartRoast = { bId, pId ->
                        roastViewModel.prepareRoastFromProfile(bId, pId)
                        navController.navigate(Screen.ROAST) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = false
                            }
                            launchSingleTop = true
                            restoreState = false
                        }
                    },
                    onStartManualRoast = { bId ->
                        roastViewModel.prepareManualRoast(bId)
                        navController.navigate(Screen.ROAST) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = false
                            }
                            launchSingleTop = true
                            restoreState = false
                        }
                    }
                )
            }

            // Bean Edit / Add
            composable(
                route = "beans/edit/{beanId}",
                arguments = listOf(navArgument("beanId") { type = NavType.LongType })
            ) { entry ->
                val beanId = entry.arguments?.getLong("beanId") ?: -1L
                val editViewModel: BeanEditViewModel = viewModel(factory = factory)
                BeanEditScreen(
                    beanId = beanId,
                    viewModel = editViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onSaveSuccess = { savedBeanId ->
                        navController.popBackStack()
                        if (beanId <= 0L) {
                            navController.navigate("beans/detail/$savedBeanId")
                        }
                    }
                )
            }

            // Profile Edit / Add
            composable(
                route = "profiles/edit/{beanId}/{profileId}",
                arguments = listOf(
                    navArgument("beanId") { type = NavType.LongType },
                    navArgument("profileId") { type = NavType.LongType }
                )
            ) { entry ->
                val beanId = entry.arguments?.getLong("beanId") ?: -1L
                val profileId = entry.arguments?.getLong("profileId") ?: -1L
                val profileViewModel: ProfileEditViewModel = viewModel(factory = factory)
                ProfileEditScreen(
                    profileId = profileId,
                    beanId = beanId,
                    viewModel = profileViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onSaveSuccess = { navController.popBackStack() }
                )
            }

            // Roast Tab
            composable(Screen.ROAST) {
                val roastViewModel: RoastViewModel = viewModel(factory = factory)
                RoastScreen(
                    viewModel = roastViewModel,
                    onSessionSaved = {
                        navController.navigate(Screen.HISTORY) {
                            popUpTo(Screen.BEAN_LIBRARY) {
                                saveState = false
                            }
                        }
                    }
                )
            }

            // History Tab
            composable(Screen.HISTORY) {
                val historyViewModel: HistoryViewModel = viewModel(factory = factory)
                HistoryScreen(
                    viewModel = historyViewModel,
                    onSessionClick = { sessionId ->
                        navController.navigate("history/detail/$sessionId")
                    }
                )
            }

            // Session Detail
            composable(
                route = "history/detail/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
            ) { entry ->
                val sessionId = entry.arguments?.getLong("sessionId") ?: -1L
                val sessionDetailViewModel: SessionDetailViewModel = viewModel(factory = factory)
                SessionDetailScreen(
                    sessionId = sessionId,
                    viewModel = sessionDetailViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onConvertToProfile = { sessionData ->
                        val (draftProfile, steps) = SessionToProfileConverter.convertSessionToDraftProfile(sessionData)
                        CoroutineScope(Dispatchers.Main).launch {
                            val newProfileId = repository.saveProfileWithSteps(draftProfile, steps)
                            val bId = if (draftProfile.beanId > 0) draftProfile.beanId else 1L
                            navController.navigate("profiles/edit/$bId/$newProfileId")
                        }
                    }
                )
            }
        }
    }
}
