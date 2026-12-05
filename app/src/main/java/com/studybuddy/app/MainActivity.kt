@file:OptIn(ExperimentalMaterial3Api::class)

package com.studybuddy.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.ThemeMode
import com.studybuddy.app.ui.AppRoute
import com.studybuddy.app.ui.StudyBuddyViewModel
import com.studybuddy.app.ui.screens.BacklogScreen
import com.studybuddy.app.ui.screens.DataScreen
import com.studybuddy.app.ui.screens.ImportScreen
import com.studybuddy.app.ui.screens.PlanScreen
import com.studybuddy.app.ui.screens.RevisionScreen
import com.studybuddy.app.ui.screens.SyllabusScreen
import com.studybuddy.app.ui.screens.TimelineScreen
import com.studybuddy.app.ui.screens.TodayScreen
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.StudyBuddyTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StudyBuddyApp()
        }
    }
}

private data class BottomTab(
    val route: AppRoute,
    val label: String,
    val icon: ImageVector,
    val badge: Int = 0
)

@Composable
fun StudyBuddyApp(vm: StudyBuddyViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh date automatically whenever the app returns to the foreground (midnight rollover fix)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshToday()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Pending SAF payloads passed into Import / Data screens
    var pickedCurriculumJson by remember { mutableStateOf<String?>(null) }
    var pickedBackupJson by remember { mutableStateOf<String?>(null) }

    fun readUriText(uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } catch (e: Exception) {
        vm.showToast("Could not read file: ${e.message}")
        null
    }

    val openCurriculumLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pickedCurriculumJson = readUriText(uri)
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pickedBackupJson = readUriText(uri)
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val (_, json) = vm.buildBackupJson()
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                vm.showToast("Backup saved successfully.")
            } catch (e: Exception) {
                vm.showToast("Export failed: ${e.message}")
            }
        }
    }

    fun shareBackupFile() {
        try {
            val (filename, json) = vm.buildBackupJson()
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, filename)
            file.writeText(json, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Study Buddy backup")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Study Buddy backup"))
        } catch (e: Exception) {
            vm.showToast("Could not open share sheet: ${e.message}")
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.dismissToast()
        }
    }

    // Native Android Back gesture handling (fixes v1 Capacitor instant-exit bug)
    BackHandler(enabled = drawerState.isOpen || (state.hasCurriculum && state.effectiveRoute != AppRoute.TODAY)) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            state.effectiveRoute != AppRoute.TODAY -> vm.navigate(AppRoute.TODAY)
        }
    }

    StudyBuddyTheme(themeMode = state.settings.theme) {
        val palette = LocalStudyPalette.current
        val showNav = state.ready && state.hasCurriculum
        val route = state.effectiveRoute

        val bottomTabs = listOf(
            BottomTab(AppRoute.TODAY, "Today", Icons.Rounded.Today),
            BottomTab(AppRoute.BACKLOG, "Backlog", Icons.Rounded.Inbox, state.missedLectures.size),
            BottomTab(AppRoute.REVISION, "Revision", Icons.Rounded.Replay, state.dueRevisions.size),
            BottomTab(AppRoute.TIMELINE, "Timeline", Icons.Rounded.CalendarMonth),
            BottomTab(AppRoute.SYLLABUS, "Syllabus", Icons.Rounded.Checklist)
        )

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = showNav,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = palette.surface) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Study Buddy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    Text(
                        text = "Offline NORCET planner",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textFaint,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = palette.border)
                    Spacer(Modifier.height(8.dp))
                    NavigationDrawerItem(
                        label = { Text("Plan & Pacing") },
                        selected = route == AppRoute.PLAN,
                        onClick = {
                            vm.navigate(AppRoute.PLAN)
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Data & Backup") },
                        selected = route == AppRoute.DATA,
                        onClick = {
                            vm.navigate(AppRoute.DATA)
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        ) {
            Scaffold(
                containerColor = palette.bg,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = palette.bg,
                            titleContentColor = palette.textPrimary
                        ),
                        navigationIcon = {
                            if (showNav) {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = "Study Buddy",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (state.hasCurriculum) {
                                    val ends = state.planStats.finishDate?.let { " · ends ${DateUtils.formatDate(it, false)}" } ?: ""
                                    Text(
                                        text = "${DateUtils.formatDate(state.today)}$ends",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textFaint
                                    )
                                }
                            }
                        },
                        actions = {
                            if (state.ready) {
                                IconButton(onClick = vm::toggleTheme) {
                                    Icon(
                                        imageVector = if (state.settings.theme == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = "Toggle theme",
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (showNav) {
                        NavigationBar(containerColor = palette.surface) {
                            for (tab in bottomTabs) {
                                NavigationBarItem(
                                    selected = route == tab.route,
                                    onClick = { vm.navigate(tab.route) },
                                    icon = {
                                        if (tab.badge > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge {
                                                        Text(if (tab.badge > 9) "9+" else tab.badge.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (!state.ready) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        when (route) {
                            AppRoute.IMPORT -> ImportScreen(
                                state = state,
                                externalFileJson = pickedCurriculumJson,
                                onExternalFileConsumed = { pickedCurriculumJson = null },
                                onPickJsonFile = { openCurriculumLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                onLoadDemoRaw = { vm.loadDemoCurriculumRaw() },
                                onCommitImport = { raw -> vm.importCurriculum(raw) }
                            )
                            AppRoute.TODAY -> TodayScreen(
                                state = state,
                                onToggleLecture = vm::toggleLectureWatched,
                                onSetStudentName = vm::setStudentName,
                                onSetDayHours = vm::setDayHours,
                                onSkipToday = vm::skipToday,
                                onCatchUp = vm::catchUpFromToday,
                                onNavigate = vm::navigate,
                                onDismissMilestone = vm::dismissMilestonePopup
                            )
                            AppRoute.BACKLOG -> BacklogScreen(
                                state = state,
                                onParkOnOffDay = vm::parkLectureOnOffDay,
                                onReturnFromOffDay = vm::returnLectureFromOffDay,
                                onShiftSchedule = vm::shiftScheduleFromBacklog
                            )
                            AppRoute.REVISION -> RevisionScreen(
                                state = state,
                                onReviewLecture = vm::reviewLecture,
                                onSkipLecture = vm::skipLectureReview,
                                onDropLecture = vm::dropLectureRevision,
                                onSetIntervals = vm::setRevisionIntervals,
                                onToggleTopicQuestions = vm::setTopicQuestionsDone
                            )
                            AppRoute.TIMELINE -> TimelineScreen(
                                state = state,
                                onToggleLecture = vm::toggleLectureWatched
                            )
                            AppRoute.SYLLABUS -> SyllabusScreen(
                                state = state,
                                onMarkPreDone = vm::markPreDone,
                                onMoveTopic = vm::moveTopic
                            )
                            AppRoute.PLAN -> PlanScreen(
                                state = state,
                                onUnlockPlan = vm::unlockPlan,
                                onSetPlanPassword = vm::setPlanPassword,
                                onLockNow = vm::lockPlanNow,
                                onUpdatePlan = vm::updatePlan,
                                onMoveSubject = vm::moveSubject,
                                onSetSubjectIncluded = vm::setSubjectIncluded,
                                onSetSubjectBuffer = vm::setSubjectBuffer,
                                onToggleLeaveDate = vm::toggleLeaveDate,
                                onAddLeaveRange = vm::addLeaveDates,
                                onClearAllLeave = vm::clearAllLeaveDates,
                                onNotify = vm::showToast
                            )
                            AppRoute.DATA -> DataScreen(
                                state = state,
                                importedBackupRaw = pickedBackupJson,
                                onImportedBackupConsumed = { pickedBackupJson = null },
                                onExportSaveFile = {
                                    val (filename, _) = vm.buildBackupJson()
                                    createBackupLauncher.launch(filename)
                                },
                                onExportShareSheet = ::shareBackupFile,
                                onPickRestoreFile = { openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                onValidateBackup = vm::validateBackupJson,
                                onRestoreBackup = vm::restoreBackup,
                                onRemovePlanLock = vm::clearPlanPassword,
                                onEraseAll = vm::eraseAllData,
                                onNavigate = vm::navigate
                            )
                        }
                    }
                }
            }
        }
    }
}
