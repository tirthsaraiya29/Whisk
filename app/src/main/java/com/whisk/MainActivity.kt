package com.whisk

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import com.whisk.ai.LocalGemmaManager
import com.whisk.ai.RemoteAiManager
import com.whisk.data.local.PreferencesManager
import com.whisk.data.local.WhiskDatabase
import com.whisk.data.rag.embedding.EmbeddingModelManager
import com.whisk.data.rag.indexer.DocumentIndexer
import com.whisk.data.rag.repository.IndexingRepository
import com.whisk.data.rag.repository.RelatedKnowledgeRepository
import com.whisk.data.rag.repository.VectorRepository
import com.whisk.domain.rag.retrieval.HybridSearchEngine
import com.whisk.data.repository.CanvasRepository
import com.whisk.data.repository.ChatRepository
import com.whisk.data.repository.DailyNotesRepository
import com.whisk.data.repository.DatabaseViewRepository
import com.whisk.data.repository.ExportImportRepository
import com.whisk.data.repository.GitHubRepository
import com.whisk.data.repository.GraphRepository
import com.whisk.data.repository.McpRepository
import com.whisk.data.repository.NotesRepository
import com.whisk.data.repository.ObjectTypeRepository
import com.whisk.data.repository.PropertyRepository
import com.whisk.data.repository.RelationshipRepository
import com.whisk.diagnostic.VaultHealthScanner
import com.whisk.domain.model.Note
import com.whisk.vault.EnhancedMultiVaultManager
import com.whisk.widget.DailyNoteWidget
import com.whisk.widget.QuickCaptureWidget
import kotlinx.coroutines.Dispatchers
import com.whisk.ui.components.CommandPalette
import com.whisk.ui.components.SidebarDrawer
import com.whisk.ui.components.WhiskBottomBar
import com.whisk.ui.screens.ai.AiViewModel
import com.whisk.ui.screens.ai.AiWorkspaceScreen
import com.whisk.ui.screens.canvas.CanvasViewModel
import com.whisk.ui.screens.canvas.SpatialCanvasScreen
import com.whisk.ui.screens.daily.DailyNotesScreen
import com.whisk.ui.screens.daily.DailyNotesViewModel
import com.whisk.ui.screens.github.GitHubBrowserScreen
import com.whisk.ui.screens.github.GitHubViewModel
import com.whisk.ui.screens.graph.GraphViewModel
import com.whisk.ui.screens.graph.KnowledgeGraphScreen
import com.whisk.ui.screens.notes.NoteDetailScreen
import com.whisk.ui.screens.notes.NoteDetailViewModel
import com.whisk.ui.screens.notes.NotesListScreen
import com.whisk.ui.screens.notes.NotesViewModel
import com.whisk.ui.screens.onboarding.OnboardingScreen
import com.whisk.ui.screens.projects.ProjectWorkspaceScreen
import com.whisk.ui.screens.projects.ProjectWorkspaceViewModel
import com.whisk.ui.screens.properties.PropertyManagementScreen
import com.whisk.ui.screens.properties.PropertyManagementViewModel
import com.whisk.ui.screens.search.SearchScreen
import com.whisk.ui.screens.search.SearchViewModel
import com.whisk.ui.screens.settings.SettingsScreen
import com.whisk.ui.screens.settings.SettingsViewModel
import com.whisk.ui.screens.tasks.TasksScreen
import com.whisk.ui.screens.tasks.TasksViewModel
import com.whisk.ui.screens.types.ObjectTypeManagementScreen
import com.whisk.ui.screens.types.ObjectTypeManagementViewModel
import com.whisk.ui.screens.viewer.MarkdownViewerScreen
import com.whisk.ui.screens.viewer.MarkdownViewerViewModel
import com.whisk.ui.screens.views.DatabaseViewsScreen
import com.whisk.ui.screens.views.DatabaseViewsViewModel
import com.whisk.ui.screens.vault.EnhancedVaultListScreen
import kotlinx.coroutines.flow.MutableStateFlow

import com.whisk.ui.screens.vault.EnhancedVaultListScreen
import com.whisk.ui.theme.WhiskTheme
import kotlinx.coroutines.launch

@Suppress("UNCHECKED_CAST")
inline fun <reified T : ViewModel> viewModelFactory(crossinline creator: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }

class MainActivity : FragmentActivity() {

    private lateinit var database: WhiskDatabase
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var multiVaultManager: EnhancedMultiVaultManager
    private lateinit var notesRepository: NotesRepository
    private lateinit var propertyRepository: PropertyRepository
    private lateinit var objectTypeRepository: ObjectTypeRepository
    private lateinit var relationshipRepository: RelationshipRepository
    private lateinit var graphRepository: GraphRepository
    private lateinit var canvasRepository: CanvasRepository
    private lateinit var gitHubRepository: GitHubRepository
    private lateinit var mcpRepository: McpRepository
    private lateinit var exportImportRepository: ExportImportRepository
    private lateinit var chatRepository: ChatRepository
    private lateinit var databaseViewRepository: DatabaseViewRepository
    private lateinit var dailyNotesRepository: DailyNotesRepository
    private lateinit var localGemmaManager: LocalGemmaManager
    private lateinit var remoteAiManager: RemoteAiManager
    private lateinit var vectorRepository: VectorRepository
    private lateinit var indexingRepository: IndexingRepository
    private lateinit var embeddingModelManager: EmbeddingModelManager
    private lateinit var documentIndexer: DocumentIndexer
    private lateinit var hybridSearchEngine: HybridSearchEngine
    private lateinit var relatedKnowledgeRepository: RelatedKnowledgeRepository

    private var exportZipLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let {
            contentResolver.openOutputStream(it)?.use { stream ->
                lifecycleScope.launch {
                    exportImportRepository.exportVaultToZip(stream)
                    Toast.makeText(this@MainActivity, "Vault backup exported successfully", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private var importZipLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            lifecycleScope.launch {
                val count = exportImportRepository.importVaultFromZip(it)
                Toast.makeText(this@MainActivity, "Imported $count notes into vault", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var pendingExportContent: String? = null

    private var exportMarkdownLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        uri?.let { destUri ->
            pendingExportContent?.let { content ->
                lifecycleScope.launch {
                    val success = exportImportRepository.writeMarkdownToUri(destUri, content)
                    if (success) {
                        Toast.makeText(this@MainActivity, "Exported markdown file", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, "Failed to export markdown", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    var openMarkdownLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { fileUri ->
            onOpenMarkdownUri?.invoke(fileUri)
        }
    }

    private var onOpenMarkdownUri: ((Uri) -> Unit)? = null

    fun registerOpenMarkdownCallback(callback: (Uri) -> Unit) {
        onOpenMarkdownUri = callback
    }

    fun launchExportMarkdown(title: String, content: String) {
        pendingExportContent = if (content.trimStart().startsWith("# ")) content else "# $title\n\n$content"
        val fileName = "${title.ifBlank { "Note" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.md"
        exportMarkdownLauncher.launch(fileName)
    }

    val pendingIntentUri = MutableStateFlow<Uri?>(null)
    val pendingIntentText = MutableStateFlow<Pair<String, String>?>(null)
    val pendingNavigationRoute = MutableStateFlow<String?>(null)

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkAndRequestNotificationPermission()

        val app = application as WhiskApplication

        // Retrieve Core Singletons from WhiskApplication
        database = app.database
        preferencesManager = app.preferencesManager
        multiVaultManager = app.multiVaultManager
        val secureStorageManager = app.secureStorageManager
        val taskSchedulerManager = app.taskSchedulerManager
        vectorRepository = app.vectorRepository
        indexingRepository = app.indexingRepository
        embeddingModelManager = app.embeddingModelManager
        notesRepository = app.notesRepository
        localGemmaManager = app.localGemmaManager

        propertyRepository = PropertyRepository(
            database.propertyDao(),
            database.noteDao(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        objectTypeRepository = ObjectTypeRepository(
            database.objectTypeDao(),
            database.noteDao(),
            database.propertyDao(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        relationshipRepository = RelationshipRepository(
            database.relationshipDao(),
            database.noteDao(),
            database.objectTypeDao(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        graphRepository = GraphRepository(
            database.noteDao(),
            database.relationshipDao(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        canvasRepository = CanvasRepository(database.canvasDao(), multiVaultManager.activeVault.map { if (it == null || it.isLocked) "__vault_locked__" else it.id })
        gitHubRepository = GitHubRepository()

        val mcpToolServerHub = com.whisk.data.mcp.McpToolServerHub(notesRepository)
        mcpRepository = McpRepository(mcpToolServerHub = mcpToolServerHub, secureStorageManager = secureStorageManager)

        exportImportRepository = ExportImportRepository(
            this,
            database,
            notesRepository,
            embeddingModelManager,
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        chatRepository = ChatRepository(database.chatDao())
        databaseViewRepository = DatabaseViewRepository(database.databaseViewDao())
        dailyNotesRepository = DailyNotesRepository(
            database,
            database.dailyNoteDao(),
            database.activityEventDao(),
            database.noteDao(),
            database.taskDao(),
            multiVaultManager.activeVault.map { if (it == null || it.isLocked) "__vault_locked__" else it.id },
        )
        remoteAiManager = RemoteAiManager()

        val knowledgeAnalysisEngine = com.whisk.domain.rag.intelligence.KnowledgeAnalysisEngine(
            database.noteDao(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )

        documentIndexer = DocumentIndexer(
            database.noteDao(),
            database.relationshipDao(),
            vectorRepository,
            indexingRepository,
            embeddingModelManager,
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        hybridSearchEngine = HybridSearchEngine(
            database.noteDao(),
            vectorRepository,
            embeddingModelManager.getDelegatingProvider(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )
        relatedKnowledgeRepository = RelatedKnowledgeRepository(
            database.noteDao(),
            database.relationshipDao(),
            vectorRepository,
            embeddingModelManager.getDelegatingProvider(),
            activeVaultIdProvider = { multiVaultManager.activeVault.value?.takeUnless { it.isLocked }?.id ?: "__vault_locked__" },
        )

        // Enqueue background vault indexing
        com.whisk.data.rag.indexer.VaultIndexingWorker.enqueueIndexing(this)

        // Eager native ONNX pre-warming on Dispatchers.Default to eliminate 120ms freeze on first query
        lifecycleScope.launch(Dispatchers.Default) {
            try {
                embeddingModelManager.initializeModel()
            } catch (_: Exception) {}
        }

        // Silent background update check once per 24 hours
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val autoCheck = app.preferencesManager.autoCheckUpdates.first()
                val lastCheck = app.preferencesManager.lastUpdateCheckTime.first()
                val now = System.currentTimeMillis()
                if (autoCheck && (now - lastCheck > 24 * 60 * 60 * 1000L || lastCheck == 0L)) {
                    app.appUpdateManager.checkForUpdates(isManualCheck = false)
                }
            } catch (_: Exception) {}
        }

        handleIntent(intent)

        setContent {
            val themeMode by preferencesManager.themeMode.collectAsStateWithLifecycle(initialValue = "SYSTEM")
            val isFirstLaunch by preferencesManager.isFirstLaunch.collectAsStateWithLifecycle(initialValue = true)

            WhiskTheme(themeMode = themeMode) {
                WhiskApp(
                    notesRepository = notesRepository,
                    propertyRepository = propertyRepository,
                    objectTypeRepository = objectTypeRepository,
                    relationshipRepository = relationshipRepository,
                    graphRepository = graphRepository,
                    canvasRepository = canvasRepository,
                    gitHubRepository = gitHubRepository,
                    mcpRepository = mcpRepository,
                    exportImportRepository = exportImportRepository,
                    chatRepository = chatRepository,
                    databaseViewRepository = databaseViewRepository,
                    dailyNotesRepository = dailyNotesRepository,
                    localGemmaManager = localGemmaManager,
                    remoteAiManager = remoteAiManager,
                    preferencesManager = preferencesManager,
                    multiVaultManager = multiVaultManager,
                    appUpdateManager = app.appUpdateManager,
                    documentIndexer = documentIndexer,
                    hybridSearchEngine = hybridSearchEngine,
                    indexingRepository = indexingRepository,
                    embeddingModelManager = embeddingModelManager,
                    relatedKnowledgeRepository = relatedKnowledgeRepository,
                    knowledgeAnalysisEngine = knowledgeAnalysisEngine,
                    isFirstLaunch = isFirstLaunch,
                    onExportZip = { exportZipLauncher.launch("Whisk_Vault_Backup.zip") },
                ) {
                    importZipLauncher.launch(arrayOf("application/zip", "text/plain", "text/markdown"))
                }
            }
        }
    }

    private var onShortcutCommandPalette: (() -> Unit)? = null
    private var onShortcutNewNote: (() -> Unit)? = null

    fun registerShortcuts(onCommandPalette: () -> Unit, onNewNote: () -> Unit) {
        onShortcutCommandPalette = onCommandPalette
        onShortcutNewNote = onNewNote
    }

    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            val isModifier = event.isCtrlPressed || (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q && event.isMetaPressed)
            if (isModifier) {
                if (event.keyCode == android.view.KeyEvent.KEYCODE_K) {
                    onShortcutCommandPalette?.invoke()
                    return true
                } else if (event.keyCode == android.view.KeyEvent.KEYCODE_N) {
                    onShortcutNewNote?.invoke()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as? WhiskApplication)?.appUpdateManager?.onResumeCheckPermission()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                val uri = intent.data ?: intent.clipData?.getItemAt(0)?.uri
                if (uri != null) {
                    pendingIntentUri.value = uri
                }
            }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val streamUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    ?: intent.clipData?.getItemAt(0)?.uri
                    ?: intent.data
                if (streamUri != null) {
                    pendingIntentUri.value = streamUri
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
                    val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: "Quick Capture"
                    if (sharedText.isNotBlank()) {
                        pendingIntentText.value = Pair(sharedSubject, sharedText)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val clipData = intent.clipData
                if (clipData != null && clipData.itemCount > 0) {
                    val firstUri = clipData.getItemAt(0).uri
                    if (firstUri != null) {
                        pendingIntentUri.value = firstUri
                    }
                }
            }
            QuickCaptureWidget.ACTION_QUICK_CAPTURE -> {
                lifecycleScope.launch {
                    try {
                        val activeVault = multiVaultManager.activeVault.value?.id ?: "vault_personal"
                        if (activeVault != "__vault_locked__") {
                            val todayNote = dailyNotesRepository.getOrCreateDailyNote()
                            val timestamp = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                            val newEntry = "\n\n### Quick Capture ($timestamp)\n- "
                            val updatedNote = todayNote.copy(
                                body = todayNote.body + newEntry,
                                updatedAt = System.currentTimeMillis()
                            )
                            notesRepository.saveNote(updatedNote)
                            Toast.makeText(this@MainActivity, "Appended entry to today's daily note", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {}
                    pendingNavigationRoute.value = "daily_notes"
                }
            }
            DailyNoteWidget.ACTION_OPEN_DAILY_NOTE -> {
                pendingNavigationRoute.value = "daily_notes"
            }
        }
    }
}

@Composable
fun WhiskApp(
    notesRepository: NotesRepository,
    propertyRepository: PropertyRepository,
    objectTypeRepository: ObjectTypeRepository,
    relationshipRepository: RelationshipRepository,
    graphRepository: GraphRepository,
    canvasRepository: CanvasRepository,
    gitHubRepository: GitHubRepository,
    mcpRepository: McpRepository,
    exportImportRepository: ExportImportRepository,
    chatRepository: ChatRepository,
    databaseViewRepository: DatabaseViewRepository,
    dailyNotesRepository: DailyNotesRepository,
    localGemmaManager: LocalGemmaManager,
    remoteAiManager: RemoteAiManager,
    preferencesManager: PreferencesManager,
    multiVaultManager: EnhancedMultiVaultManager,
    appUpdateManager: com.whisk.data.update.AppUpdateManager,
    documentIndexer: DocumentIndexer,
    hybridSearchEngine: HybridSearchEngine,
    indexingRepository: IndexingRepository,
    embeddingModelManager: EmbeddingModelManager,
    relatedKnowledgeRepository: RelatedKnowledgeRepository,
    knowledgeAnalysisEngine: com.whisk.domain.rag.intelligence.KnowledgeAnalysisEngine,
    isFirstLaunch: Boolean,
    onExportZip: () -> Unit,
    onImportZip: () -> Unit,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    var showCommandPalette by remember { mutableStateOf(value = false) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "notes"

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val allNotes by notesRepository.allNotes.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = androidx.compose.ui.platform.LocalContext.current

    val globalUpdateStatus by appUpdateManager.updateStatus.collectAsStateWithLifecycle()

    com.whisk.ui.components.AppUpdateDialog(
        status = globalUpdateStatus,
        onStartDownload = { info -> appUpdateManager.startDownload(scope, info) },
        onCancelDownload = { appUpdateManager.cancelDownload() },
        onSkipVersion = { tag -> appUpdateManager.skipVersion(scope, tag) },
        onDismiss = { appUpdateManager.dismissUpdate() },
        onOpenPermissionSettings = { appUpdateManager.openUnknownAppsSettings() },
        onLaunchInstaller = { file -> appUpdateManager.launchInstaller(file) },
    )

    // Observe incoming intent Uris, text, or route navigation from external apps or widgets
    val pendingUri by (context as? MainActivity)?.pendingIntentUri?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val pendingText by (context as? MainActivity)?.pendingIntentText?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val pendingRoute by (context as? MainActivity)?.pendingNavigationRoute?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }

    LaunchedEffect(pendingRoute) {
        val route = pendingRoute
        if (route != null) {
            navController.navigate(route) {
                launchSingleTop = true
            }
            (context as? MainActivity)?.pendingNavigationRoute?.value = null
        }
    }

    LaunchedEffect(pendingUri, isFirstLaunch) {
        val uri = pendingUri
        if (uri != null) {
            navController.navigate("markdown_viewer?uri=${Uri.encode(uri.toString())}") {
                launchSingleTop = true
            }
            (context as? MainActivity)?.pendingIntentUri?.value = null
        }
    }

    LaunchedEffect(pendingText, isFirstLaunch) {
        val textPair = pendingText
        if (textPair != null) {
            val (title, body) = textPair
            com.whisk.ui.screens.markdown.SharedDocumentHolder.setPendingDocument(title, body)
            navController.navigate("markdown_viewer") {
                launchSingleTop = true
            }
            (context as? MainActivity)?.pendingIntentText?.value = null
        }
    }

    // Register callback for external file picker
    LaunchedEffect(Unit) {
        (context as? MainActivity)?.registerOpenMarkdownCallback { fileUri ->
            navController.navigate("markdown_viewer?uri=${Uri.encode(fileUri.toString())}")
        }
    }

    // Register hardware keyboard shortcuts (Ctrl+K, Ctrl+N)
    LaunchedEffect(Unit) {
        (context as? MainActivity)?.registerShortcuts(
            onCommandPalette = { showCommandPalette = true },
            onNewNote = {
                scope.launch {
                    val newNote = Note(title = "Untitled Note", body = "")
                    notesRepository.saveNote(newNote)
                    navController.navigate("note_detail/${newNote.id}")
                }
            }
        )
    }

    // Seed Welcome Note & Object Types
    LaunchedEffect(Unit) {
        objectTypeRepository.seedBuiltInObjectTypes()
        if (isFirstLaunch) {
            notesRepository.seedWelcomeNoteIfEmpty()
        }
    }

    val hintsDismissed by preferencesManager.hintsDismissed.collectAsStateWithLifecycle(initialValue = emptyMap())

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f),
        drawerContent = {
            SidebarDrawer(
                notes = allNotes,
                currentNoteId = navBackStackEntry?.arguments?.getString("noteId"),
                onSelectNote = { noteId -> navController.navigate("note_detail/$noteId") },
                onNewNote = {
                    scope.launch {
                        val newNote = Note(title = "Untitled Note", body = "")
                        notesRepository.saveNote(newNote)
                        navController.navigate("note_detail/${newNote.id}")
                    }
                },
                onNavigate = { route -> navController.navigate(route) },
                onCloseDrawer = { scope.launch { drawerState.close() } },
                multiVaultManager = multiVaultManager,
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = if (isFirstLaunch) "onboarding" else "notes",
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    slideInHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    ) { it / 4 } + fadeIn()
                },
                exitTransition = { fadeOut() },
                popEnterTransition = { fadeIn() },
                popExitTransition = {
                    slideOutHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    ) { it / 4 } + fadeOut()
                },
            ) {
            // 0. First-Time Onboarding Destination
            composable("onboarding") {
                OnboardingScreen(
                    onCompleteOnboarding = {
                        scope.launch {
                            preferencesManager.setFirstLaunchCompleted()
                            navController.navigate("notes") {
                                popUpTo("onboarding") { inclusive = true }
                            }
                        }
                    },
                )
            }

            // 1. Notes List Destination
            composable("notes") {
                val viewModel: NotesViewModel = viewModel(
                    factory = viewModelFactory { NotesViewModel(notesRepository) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                NotesListScreen(
                    state = state,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onCommandPaletteClick = { showCommandPalette = true },
                    onNoteClick = { noteId -> navController.navigate("note_detail/$noteId") },
                    onNewNoteClick = {
                        scope.launch {
                            val newId = viewModel.createNewNote()
                            navController.navigate("note_detail/$newId")
                        }
                    },
                    onFilterChange = { filter -> viewModel.setFilter(filter) },
                    onSearchQueryChange = { query -> viewModel.setSearchQuery(query) },
                    onTogglePin = { note -> viewModel.togglePin(note) },
                    onToggleFavorite = { note -> viewModel.toggleFavorite(note) },
                    onToggleSelect = { id -> viewModel.toggleNoteSelection(id) },
                    onLongClickNote = { id -> viewModel.enterMultiSelectMode(id) },
                    onClearMultiSelect = { viewModel.clearMultiSelect() },
                    onBatchDelete = { viewModel.batchDeleteSelected() },
                    onRestoreNote = { id -> viewModel.restore(id) },
                    showHint = isFirstLaunch && !(hintsDismissed["links"] ?: false),
                    onDismissHint = {
                        scope.launch { preferencesManager.dismissHint("links") }
                    },
                    onOpenExternalMarkdown = {
                        (context as? MainActivity)?.openMarkdownLauncher?.launch(arrayOf("text/markdown", "text/x-markdown", "text/plain", "*/*"))
                    },
                )
            }

            // 2. Note Detail / Editor Destination
            composable(
                route = "note_detail/{noteId}",
                arguments = listOf(
                    navArgument("noteId") { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
                val viewModel: NoteDetailViewModel = viewModel(
                    key = noteId,
                    factory = viewModelFactory {
                        NoteDetailViewModel(
                            notesRepository = notesRepository,
                            propertyRepository = propertyRepository,
                            objectTypeRepository = objectTypeRepository,
                            relationshipRepository = relationshipRepository,
                            relatedKnowledgeRepository = relatedKnowledgeRepository,
                            noteId = noteId,
                        )
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(state.isDeleted) {
                    if (state.isDeleted) navController.popBackStack()
                }

                NoteDetailScreen(
                    state = state,
                    onTitleChange = { title, body -> viewModel.updateContent(title, body) },
                    onBackClick = {
                        viewModel.flushPendingSave()
                        navController.popBackStack()
                    },
                    onToggleFavorite = { viewModel.toggleFavorite() },
                    onDeleteNote = { viewModel.deleteNote() },
                    onOpenNote = { targetIdOrTitle ->
                        scope.launch {
                            val target = notesRepository.getNoteByTitle(targetIdOrTitle) ?: notesRepository.getNoteById(targetIdOrTitle)
                            target?.let { (id) -> navController.navigate("note_detail/$id") }
                        }
                    },
                    onOpenAiWithNote = { navController.navigate("ai?noteId=$noteId") },
                    onUpdatePropertyValue = { defId, textVal, numVal, boolVal, listVal ->
                        viewModel.updatePropertyValue(defId, textVal, numVal, boolVal, listVal)
                    },
                    onDeletePropertyValue = { defId -> viewModel.deletePropertyValue(defId) },
                    onManageProperties = { navController.navigate("properties") },
                    onChangeObjectType = { newTypeId -> viewModel.changeObjectType(newTypeId) },
                    onAddRelationship = { targetId, relType -> viewModel.addRelationship(targetId, relType) },
                    onRemoveRelationship = { relId -> viewModel.removeRelationship(relId) },
                    onQueryObjects = { query, typeId -> viewModel.queryObjectsForPicker(query, typeId) },
                    onOpenProjectWorkspace = { projectId -> navController.navigate("project_workspace/$projectId") },
                    onConvertUnlinkedMention = { matchedText, targetTitle -> viewModel.convertUnlinkedMention(matchedText, targetTitle) },
                    onCreateNoteFromBrokenLink = { targetTitle ->
                        viewModel.createNoteFromBrokenLink(targetTitle) { createdId ->
                            navController.navigate("note_detail/$createdId")
                        }
                    },
                    onTogglePin = { viewModel.togglePin() },
                    onDuplicateNote = { viewModel.duplicateNote { newId -> navController.navigate("note_detail/$newId") } },
                    onUpdateAccentColor = { color -> viewModel.updateAccentColor(color) },
                    onToggleBiometricLock = { viewModel.toggleBiometricLock() },
                    onUnlockNote = { viewModel.unlockNote() },
                    onExportMarkdown = {
                        val note = state.note
                        if (note != null && note.isLocked && !state.isUnlocked) {
                            Toast.makeText(context, "Cannot export a locked note while locked", Toast.LENGTH_SHORT).show()
                        } else {
                            (context as? MainActivity)?.launchExportMarkdown(note?.title ?: "Note", note?.body ?: "")
                        }
                    },
                    allNotes = allNotes,
                )
            }

            // Dedicated Markdown Viewer Destination
            composable(
                route = "markdown_viewer?uri={uri}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri")

                val viewModel: MarkdownViewerViewModel = viewModel(
                    factory = viewModelFactory {
                        MarkdownViewerViewModel(
                            exportImportRepository = exportImportRepository,
                            notesRepository = notesRepository,
                        )
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(uriString) {
                    if (!uriString.isNullOrBlank()) {
                        val uri = Uri.parse(uriString)
                        viewModel.loadFromUri(context, uri)
                    } else {
                        val pendingDoc = com.whisk.ui.screens.markdown.SharedDocumentHolder.consumePendingDocument()
                        val title = pendingDoc?.title ?: "Markdown Document"
                        val content = pendingDoc?.content ?: ""
                        viewModel.loadFromRawContent(title, content)
                    }
                }

                MarkdownViewerScreen(
                    state = state,
                    onTitleChange = { newTitle -> viewModel.updateTitle(newTitle) },
                    onContentChange = { newContent -> viewModel.updateContent(newContent) },
                    onToggleEditMode = { viewModel.toggleEditMode() },
                    onSaveChanges = {
                        viewModel.saveChanges(
                            context = context,
                            onSuccess = { Toast.makeText(context, "Saved changes", Toast.LENGTH_SHORT).show() },
                            onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() },
                        )
                    },
                    onImportToVault = {
                        viewModel.importToVault { noteId ->
                            Toast.makeText(context, "Imported note to vault", Toast.LENGTH_SHORT).show()
                            navController.navigate("note_detail/$noteId")
                        }
                    },
                    onExportAsMarkdown = {
                        (context as? MainActivity)?.launchExportMarkdown(state.title, state.content)
                    },
                    onBackClick = { navController.popBackStack() },
                    onOpenNote = { target ->
                        scope.launch {
                            val targetNote = notesRepository.getNoteByTitle(target) ?: notesRepository.getNoteById(target)
                            targetNote?.let { navController.navigate("note_detail/${it.id}") }
                        }
                    },
                    allNotes = allNotes,
                )
            }

            // 3. Search Destination
            composable("search") {
                val viewModel: SearchViewModel = viewModel(
                    factory = viewModelFactory {
                        SearchViewModel(
                            notesRepository,
                            propertyRepository,
                            objectTypeRepository,
                            knowledgeAnalysisEngine,
                        )
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                SearchScreen(
                    state = state,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onQueryChange = { q -> viewModel.updateQuery(q) },
                    onSetPropertyFilter = { filter -> viewModel.setPropertyFilter(filter) },
                    onSelectType = { typeId -> viewModel.selectTypeId(typeId) },
                    onNoteClick = { noteId -> navController.navigate("note_detail/$noteId") },
                )
            }

            // 4. Knowledge Graph Destination
            composable("graph") {
                val viewModel: GraphViewModel = viewModel(
                    factory = viewModelFactory { GraphViewModel(graphRepository) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                KnowledgeGraphScreen(
                    state = state,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onNodeSelect = { node -> viewModel.selectNode(node) },
                    onOpenNote = { noteId -> navController.navigate("note_detail/$noteId") },
                    onResetGraph = { viewModel.loadGlobalGraph() },
                    onToggleOrphans = { viewModel.toggleShowOrphans() },
                )
            }

            // 5. Spatial Canvas Destination
            composable("canvas") {
                val viewModel: CanvasViewModel = viewModel(
                    factory = viewModelFactory { CanvasViewModel(canvasRepository, notesRepository) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                SpatialCanvasScreen(
                    state = state,
                    onAddTextCard = { viewModel.addTextCard("Idea Card", "Double tap or drag card around spatial canvas") },
                    onAddNoteCard = { note -> viewModel.addNoteCard(note) },
                    onUpdateCardPos = { id, x, y -> viewModel.updateCardPosition(id, x, y) },
                    onDeleteCard = { id -> viewModel.deleteCard(id) },
                    onCreateCanvas = { viewModel.createNewCanvas() },
                    onSelectCanvas = { canvasId -> viewModel.selectCanvas(canvasId) },
                    onRetryLoad = { viewModel.loadCanvases() },
                    onUpdateDrawings = { elements -> viewModel.updateDrawingElements(elements) },
                ) { noteId ->
                    navController.navigate("note_detail/$noteId")
                }
            }

            // 6. Tasks Checklist Destination
            composable("tasks") {
                val viewModel: TasksViewModel = viewModel(
                    factory = viewModelFactory { TasksViewModel(notesRepository) },
                )
                val tasks by viewModel.tasks.collectAsStateWithLifecycle(initialValue = emptyList())

                TasksScreen(
                    tasks = tasks,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onToggleTask = { taskId, status -> viewModel.toggleTask(taskId, status) },
                    onOpenNote = { noteId -> navController.navigate("note_detail/$noteId") },
                )
            }

            // 7. AI Workspace Destination
            composable(
                route = "ai?noteId={noteId}",
                arguments = listOf(
                    navArgument("noteId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { backStackEntry ->
                val context = androidx.compose.ui.platform.LocalContext.current
                val noteId = backStackEntry.arguments?.getString("noteId")
                val viewModel: AiViewModel = viewModel(
                    key = noteId ?: "ai_global",
                    factory = viewModelFactory {
                        AiViewModel(
                            localGemmaManager = localGemmaManager,
                            remoteAiManager = remoteAiManager,
                            preferencesManager = preferencesManager,
                            chatRepository = chatRepository,
                            hybridSearchEngine = hybridSearchEngine,
                            documentIndexer = documentIndexer,
                            indexingRepository = indexingRepository,
                        ).apply {
                            if (!noteId.isNullOrBlank()) {
                                loadNoteContext(notesRepository, noteId)
                            }
                        }
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                AiWorkspaceScreen(
                    state = state,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSendMessage = { text -> viewModel.sendMessage(text) },
                    onStopGeneration = { viewModel.stopGeneration() },
                    onDownloadModel = { viewModel.downloadLocalModel() },
                    onSwitchProvider = { provider -> viewModel.switchProvider(provider) },
                    onClearHistory = { viewModel.clearHistory() },
                    onStartNewSession = { viewModel.startNewSession() },
                    onLoadSession = { session -> viewModel.loadSession(session) },
                    onDeleteSession = { id -> viewModel.deleteSession(id) },
                    onToggleRag = { enabled -> viewModel.toggleVaultRag(enabled) },
                    onSetScopeType = { scopeType -> viewModel.setSearchScope(scopeType) },
                    onApplyEdit = { edit ->
                        scope.launch {
                            val currentNote = state.contextPayload.activeNote
                            if (currentNote != null) {
                                val trimmed = edit.trim()
                                val cleanText = if (trimmed.startsWith("```") && trimmed.endsWith("```") && trimmed.length > 6) {
                                    val firstLineEnd = trimmed.indexOf('\n')
                                    if (firstLineEnd != -1) {
                                        trimmed.substring(firstLineEnd + 1, trimmed.length - 3).trim()
                                    } else trimmed
                                } else trimmed
                                val updatedText = cleanText.ifBlank { edit }
                                val updated = currentNote.copy(body = currentNote.body + "\n\n" + updatedText)
                                notesRepository.saveNote(updated)
                                Toast.makeText(context, "Applied edit to '${currentNote.title}'", Toast.LENGTH_SHORT).show()
                            }
                            viewModel.dismissEditPreview()
                        }
                    },
                    onDismissEdit = { viewModel.dismissEditPreview() },
                    onOpenNote = { targetNoteIdOrTitle ->
                        scope.launch {
                            val target = notesRepository.getNoteByTitle(targetNoteIdOrTitle) ?: notesRepository.getNoteById(targetNoteIdOrTitle)
                            target?.let { (id) -> navController.navigate("note_detail/$id") }
                        }
                    },
                )
            }

            // 8. GitHub & MCP Destination
            composable("github") {
                val viewModel: GitHubViewModel = viewModel(
                    factory = viewModelFactory { GitHubViewModel(gitHubRepository, mcpRepository, preferencesManager) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                GitHubBrowserScreen(
                    state = state,
                    onSearchQueryChange = { q -> viewModel.searchRepositories(q) },
                    onSelectRepo = { repo -> viewModel.selectRepository(repo) },
                    onInvokeMcpTool = { name, args -> viewModel.invokeMcpTool(name, args) },
                ) {
                    viewModel.toggleGitDiagram(open = true)
                }
            }

            // 9. Settings Destination
            composable("settings") {
                val app = context.applicationContext as WhiskApplication
                val viewModel: SettingsViewModel = viewModel(
                    factory = viewModelFactory {
                        SettingsViewModel(
                            preferencesManager,
                            exportImportRepository,
                            documentIndexer,
                            embeddingModelManager,
                            app.appUpdateManager,
                        )
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                SettingsScreen(
                    state = state,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onThemeChange = { mode -> viewModel.setThemeMode(mode) },
                    onSaveAiConfig = { config -> viewModel.saveAiConfig(config) },
                    onSaveGitHubToken = { token -> viewModel.saveGitHubToken(token) },
                    onResetOnboarding = {
                        viewModel.resetOnboarding()
                        navController.navigate("onboarding")
                    },
                    onExportBackup = onExportZip,
                    onImportBackup = onImportZip,
                    onIndexWorkspace = { force -> viewModel.indexWorkspace(force) },
                    onClearRagIndex = { viewModel.clearRagIndex() },
                    onNavigateToProperties = { navController.navigate("properties") },
                    onNavigateToTypes = { navController.navigate("object_types") },
                    onRunVaultHealthScanner = {
                        scope.launch {
                            Toast.makeText(context, "Scanning vault health...", Toast.LENGTH_SHORT).show()
                            val scanner = VaultHealthScanner(notesRepository)
                            val report = scanner.scan()
                            if (report.isClean) {
                                Toast.makeText(context, "Vault Health Score: 100/100 (Optimal)", Toast.LENGTH_LONG).show()
                            } else {
                                if (report.brokenLinks.isNotEmpty()) {
                                    val count = scanner.repairBrokenLinks(report.brokenLinks.mapNotNull { it.targetTitle })
                                    Toast.makeText(context, "Auto-repaired $count broken links! Health Score: ${report.healthScore}/100", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "Vault Health Score: ${report.healthScore}/100 (${report.totalIssues} issues found)", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    onCheckForUpdates = { viewModel.checkForUpdates() },
                    onToggleAutoCheckUpdates = { enabled -> viewModel.setAutoCheckUpdates(enabled) },
                    onStartDownload = { info -> viewModel.startDownload(info) },
                    onCancelDownload = { viewModel.cancelDownload() },
                    onSkipVersion = { tag -> viewModel.skipVersion(tag) },
                    onDismissUpdate = { viewModel.dismissUpdate() },
                    onOpenPermissionSettings = { viewModel.openUnknownAppsSettings() },
                    onLaunchInstaller = { file -> viewModel.launchInstaller(file) },
                )
            }

            // 10. Properties Management Destination
            composable("properties") {
                val viewModel: PropertyManagementViewModel = viewModel(
                    factory = viewModelFactory { PropertyManagementViewModel(propertyRepository) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                PropertyManagementScreen(
                    state = state,
                    onBackClick = { navController.popBackStack() },
                    onOpenCreateDialog = { viewModel.openCreateDialog() },
                    onCloseCreateDialog = { viewModel.closeCreateDialog() },
                    onCreateProperty = { name, type, desc, options -> viewModel.createProperty(name, type, desc, options) },
                    onOpenEditDialog = { prop -> viewModel.openEditDialog(prop) },
                    onCloseEditDialog = { viewModel.closeEditDialog() },
                    onUpdateProperty = { id, name, type, desc, options, archived -> viewModel.updateProperty(id, name, type, desc, options, archived) },
                    onOpenDeleteConfirmation = { prop -> viewModel.openDeleteConfirmation(prop) },
                    onCloseDeleteConfirmation = { viewModel.closeDeleteConfirmation() },
                    onDeleteProperty = { id -> viewModel.deleteProperty(id) },
                    onToggleArchive = { prop -> viewModel.toggleArchive(prop) },
                )
            }

            // 11. Object Type Registry Destination
            composable("object_types") {
                val viewModel: ObjectTypeManagementViewModel = viewModel(
                    factory = viewModelFactory { ObjectTypeManagementViewModel(objectTypeRepository) },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                ObjectTypeManagementScreen(
                    state = state,
                    onBackClick = { navController.popBackStack() },
                    onOpenCreateDialog = { viewModel.openCreateDialog() },
                    onCloseCreateDialog = { viewModel.closeCreateDialog() },
                    onCreateCustomType = { name, icon, desc -> viewModel.createCustomType(name, icon, desc) },
                    onOpenDeleteConfirmation = { typeDef -> viewModel.openDeleteConfirmation(typeDef) },
                    onCloseDeleteConfirmation = { viewModel.closeDeleteConfirmation() },
                    onDeleteCustomType = { typeId, action, reassignId -> viewModel.deleteCustomType(typeId, action, reassignId) },
                )
            }

            // 12. Project Workspace Destination
            composable(
                route = "project_workspace/{projectId}",
                arguments = listOf(
                    navArgument("projectId") { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val viewModel: ProjectWorkspaceViewModel = viewModel(
                    key = projectId,
                    factory = viewModelFactory {
                        ProjectWorkspaceViewModel(
                            projectId = projectId,
                            notesRepository = notesRepository,
                            propertyRepository = propertyRepository,
                            relationshipRepository = relationshipRepository,
                            objectTypeRepository = objectTypeRepository,
                            chatRepository = chatRepository,
                            gitHubRepository = gitHubRepository,
                        )
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                ProjectWorkspaceScreen(
                    state = state,
                    onBackClick = { navController.popBackStack() },
                    onUpdateContent = { title, desc, body -> viewModel.updateProjectContent(title, desc, body) },
                    onUpdateStatus = { status -> viewModel.updateStatus(status) },
                    onUpdateRepoRef = { repoRef -> viewModel.updateRepoRef(repoRef) },
                    onCreateTask = { taskTitle -> viewModel.createProjectTask(taskTitle) },
                    onToggleTask = { taskId, status -> viewModel.toggleTask(taskId, status) },
                    onAddRelationship = { targetId, relType -> viewModel.addRelationship(targetId, relType) },
                    onRemoveRelationship = { relId -> viewModel.removeRelationship(relId) },
                    onQueryObjects = { query, typeId -> viewModel.queryObjectsForPicker(query, typeId) },
                    onOpenObject = { id -> navController.navigate("note_detail/$id") },
                    onStartAiSession = { callback -> viewModel.startNewAiSession(callback) },
                    onOpenAiSession = { sessionId -> navController.navigate("ai?noteId=$projectId") },
                )
            }

            // 13. Database Views Destination
            composable("database_views") {
                val viewModel: DatabaseViewsViewModel = viewModel(
                    factory = viewModelFactory {
                        DatabaseViewsViewModel(databaseViewRepository, notesRepository, propertyRepository)
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                DatabaseViewsScreen(
                    state = state,
                    onSelectView = { view -> viewModel.selectView(view) },
                    onCreateView = { name, viewType -> viewModel.createView(name, viewType) },
                    onDuplicateView = { viewId -> viewModel.duplicateView(viewId) },
                    onDeleteView = { viewId -> viewModel.deleteView(viewId) },
                    onOpenNote = { id -> navController.navigate("note_detail/$id") },
                    onUpdatePropertyValue = { noteId, defId, textVal, numVal, boolVal, listVal ->
                        viewModel.updatePropertyValue(noteId, defId, textVal, numVal, boolVal, listVal)
                    },
                    onMoveNoteToGroup = { noteId, newGroup -> viewModel.updateNoteGroupStatus(noteId, newGroup) },
                    onCreateInGroup = { group -> viewModel.createNoteInGroup(group) },
                    onCreateOnDate = { dateKey -> viewModel.createNoteOnDate(dateKey) },
                    onMenuClick = { scope.launch { drawerState.open() } },
                )
            }

            // 14. Daily Notes Destination
            composable("daily_notes") {
                val viewModel: DailyNotesViewModel = viewModel(
                    factory = viewModelFactory {
                        DailyNotesViewModel(dailyNotesRepository, notesRepository, localGemmaManager, remoteAiManager)
                    },
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                DailyNotesScreen(
                    state = state,
                    onDateSelect = { dateKey -> viewModel.loadDate(dateKey) },
                    onPrevDay = { viewModel.goToPreviousDay() },
                    onNextDay = { viewModel.goToNextDay() },
                    onGoToToday = { viewModel.goToToday() },
                    onUpdateJournal = { title, body -> viewModel.updateJournalContent(title, body) },
                    onToggleTask = { taskId, chk -> viewModel.toggleTask(taskId, chk) },
                    onGenerateAiReflection = { viewModel.generateDailyReflection() },
                    onApplyAiSuggestion = { viewModel.applyAiSuggestion() },
                    onDismissAiSuggestion = { viewModel.dismissAiSuggestion() },
                    onOpenNote = { noteId -> navController.navigate("note_detail/$noteId") },
                    onMenuClick = { scope.launch { drawerState.open() } },
                    allNotes = allNotes,
                )
            }
            
            // 15. Vaults Destination
            composable("vaults") {
                EnhancedVaultListScreen(
                    multiVaultManager = multiVaultManager,
                    onVaultSelected = { vault ->
                        multiVaultManager.switchVault(vault.id)
                        navController.popBackStack()
                    },
                    onBackClicked = { navController.popBackStack() }
                )
            }
        }

        // Brutalist Bottom Navigation Bar
        val bottomBarRoutes = remember {
            setOf("notes", "search", "graph", "settings", "database_views", "daily_notes", "canvas", "tasks", "github")
        }
        val isBottomBarVisible = ((currentRoute in bottomBarRoutes) || currentRoute.startsWith("ai")) && drawerState.isClosed
        if (isBottomBarVisible) {
            val selectedRoute = if (currentRoute.startsWith("ai")) "ai" else currentRoute
            WhiskBottomBar(
                currentRoute = selectedRoute,
                onNavigate = { route ->
                    navController.navigate(route) {
                        popUpTo("notes") {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onQuickAdd = {
                    scope.launch {
                        val newNote = Note(title = "Untitled Note", body = "")
                        notesRepository.saveNote(newNote)
                        navController.navigate("note_detail/${newNote.id}")
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Command Palette Modal
        if (showCommandPalette) {
            CommandPalette(
                onDismiss = { showCommandPalette = false },
                onNavigate = { route -> navController.navigate(route) },
                onNewNote = {
                    scope.launch {
                        val newNote = Note(title = "Untitled Note", body = "")
                        notesRepository.saveNote(newNote)
                        navController.navigate("note_detail/${newNote.id}")
                    }
                },
                onExportBackup = onExportZip,
            ) { templateNote ->
                scope.launch {
                    notesRepository.saveNote(templateNote)
                    navController.navigate("note_detail/${templateNote.id}")
                }
            }
        }
    }
}
}
