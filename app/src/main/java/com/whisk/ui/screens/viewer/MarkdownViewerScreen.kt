package com.whisk.ui.screens.viewer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whisk.domain.model.Note
import com.whisk.ui.components.EnhancedMarkdownEditor
import com.whisk.ui.components.RenderMarkdownPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownViewerScreen(
    state: MarkdownViewerUiState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onToggleEditMode: () -> Unit,
    onSaveChanges: () -> Unit,
    onImportToVault: () -> Unit,
    onExportAsMarkdown: () -> Unit,
    onBackClick: () -> Unit,
    onOpenNote: (String) -> Unit = {},
    allNotes: List<Note> = emptyList(),
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showMenu by remember { mutableStateOf(false) }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.title.ifBlank { "Markdown Document" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.isEditing) "Editing Mode" else "Viewer Mode • ${state.wordCount} words • ${state.readingTimeMinutes} min read",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Toggle Edit / View mode
                    IconButton(onClick = onToggleEditMode) {
                        Icon(
                            imageVector = if (state.isEditing) Icons.Default.Preview else Icons.Default.Edit,
                            contentDescription = if (state.isEditing) "View Mode" else "Edit Mode",
                            tint = if (state.isEditing) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Save Action
                    IconButton(onClick = onSaveChanges) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Save Changes",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Export as Markdown
                    IconButton(onClick = onExportAsMarkdown) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Export as Markdown",
                        )
                    }

                    // Overflow Menu
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More Options")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (state.isEditing) "Switch to Viewer Mode" else "Switch to Edit Mode") },
                                leadingIcon = { Icon(if (state.isEditing) Icons.Default.Preview else Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onToggleEditMode()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import to Vault") },
                                leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onImportToVault()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export as Markdown (.md)") },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onExportAsMarkdown()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Markdown Content") },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    clipboardManager.setText(AnnotatedString(state.content))
                                    Toast.makeText(context, "Markdown content copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share Markdown") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, state.title)
                                        putExtra(android.content.Intent.EXTRA_TEXT, state.content)
                                        type = "text/markdown"
                                    }
                                    val shareIntent = android.content.Intent.createChooser(sendIntent, "Share Markdown Document")
                                    context.startActivity(shareIntent)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            if (!state.isEditing) {
                ExtendedFloatingActionButton(
                    text = { Text("Edit Markdown", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Edit, contentDescription = "Edit Markdown") },
                    onClick = onToggleEditMode,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (state.isEditing) {
                // EDIT MODE
                EnhancedMarkdownEditor(
                    title = state.title,
                    onTitleChange = onTitleChange,
                    body = state.content,
                    onBodyChange = onContentChange,
                    onLinkClick = { linkTitle: String -> onOpenNote(linkTitle) },
                    allNotes = allNotes,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // VIEWER MODE
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    // Document Header Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = state.title.ifBlank { "Untitled Markdown" },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "📄 ${state.charCount} characters • ${state.wordCount} words • ${state.lineCount} lines",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                OutlinedButton(
                                    onClick = onToggleEditMode,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit Document", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            if (state.isImportedToVault) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "✓ Saved in Whisk Vault",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // Dedicated Markdown Render View
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        if (state.content.isBlank()) {
                            Text(
                                text = "This markdown document is empty.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(vertical = 32.dp),
                            )
                        } else {
                            RenderMarkdownPreview(
                                body = state.content,
                                onLinkClick = { linkTitle -> onOpenNote(linkTitle) },
                            )
                        }
                    }
                }
            }
        }
    }
}
