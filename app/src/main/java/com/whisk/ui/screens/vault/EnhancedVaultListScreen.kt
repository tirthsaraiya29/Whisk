package com.whisk.ui.screens.vault

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.whisk.vault.EnhancedMultiVaultManager
import com.whisk.vault.EnhancedVaultWorkspace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedVaultListScreen(
    modifier: Modifier = Modifier,
    multiVaultManager: EnhancedMultiVaultManager,
    onVaultSelected: (EnhancedVaultWorkspace) -> Unit,
    onBackClicked: () -> Unit = {},
) {
    val vaults by multiVaultManager.vaults.collectAsState()
    val activeVault by multiVaultManager.activeVault.collectAsState()

    var showAddVaultDialog by remember { mutableStateOf(false) }
    var vaultToUnlock by remember { mutableStateOf<EnhancedVaultWorkspace?>(null) }
    var unlockErrorMessage by remember { mutableStateOf<String?>(null) }
    var unlockPasswordInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vault Workspaces") },
                navigationIcon = {
                    IconButton(onClick = onBackClicked) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddVaultDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Vault")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(vaults) { vault ->
                EnhancedVaultItem(
                    vault = vault,
                    isSelected = vault.id == activeVault?.id,
                    onClick = {
                        if (vault.isLocked) {
                            unlockPasswordInput = ""
                            unlockErrorMessage = null
                            vaultToUnlock = vault
                        } else {
                            val switched = multiVaultManager.switchVault(vault.id)
                            if (switched) {
                                onVaultSelected(vault)
                            }
                        }
                    }
                )
            }
        }
    }

    if (showAddVaultDialog) {
        CreateVaultDialog(
            onDismiss = { showAddVaultDialog = false },
            onCreate = { name, description, icon, password ->
                val newVault = multiVaultManager.createVault(
                    name = name,
                    description = description,
                    icon = icon,
                    isLocked = !password.isNullOrBlank(),
                    password = password.takeIf { !it.isNullOrBlank() }
                )
                showAddVaultDialog = false
                if (!newVault.isLocked) {
                    multiVaultManager.switchVault(newVault.id)
                    onVaultSelected(newVault)
                }
            }
        )
    }

    vaultToUnlock?.let { vault ->
        AlertDialog(
            onDismissRequest = { vaultToUnlock = null },
            title = { Text("Unlock Vault: ${vault.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the PIN/Password to grant workspace access to this vault.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = unlockPasswordInput,
                        onValueChange = { unlockPasswordInput = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = unlockErrorMessage != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    unlockErrorMessage?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val unlocked = multiVaultManager.unlockVault(vault.id, unlockPasswordInput)
                        if (unlocked) {
                            multiVaultManager.switchVault(vault.id)
                            vaultToUnlock = null
                            onVaultSelected(vault)
                        } else {
                            unlockErrorMessage = "Incorrect password. Password must match the vault's access PIN."
                        }
                    }
                ) {
                    Text("Unlock & Switch")
                }
            },
            dismissButton = {
                TextButton(onClick = { vaultToUnlock = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CreateVaultDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, icon: String, password: String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("📁") }
    var password by remember { mutableStateOf("") }
    var isPasswordProtected by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Vault") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Vault Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it },
                    label = { Text("Icon (Emoji)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isPasswordProtected,
                        onCheckedChange = { isPasswordProtected = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enable Vault PIN / Password Access", style = MaterialTheme.typography.bodyMedium)
                }
                if (isPasswordProtected) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Access Password (min 8 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Note: Vault protection restricts workspace access. Note body encryption is managed per locked note with Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMessage = "Vault name cannot be empty."
                        return@Button
                    }
                    if (isPasswordProtected && password.length < 8) {
                        errorMessage = "Password must be at least 8 characters long."
                        return@Button
                    }
                    onCreate(name, description, icon, password.takeIf { isPasswordProtected })
                }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun EnhancedVaultItem(
    vault: EnhancedVaultWorkspace,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        elevation = if (isSelected) CardDefaults.cardElevation(defaultElevation = 8.dp) else CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.surface,
            contentColor = if (isSelected)
                MaterialTheme.colorScheme.onPrimaryContainer
            else
                MaterialTheme.colorScheme.onSurface,
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${vault.icon} ${vault.name}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (vault.isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked Vault",
                    tint = MaterialTheme.colorScheme.error
                )
            } else {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = "Unlocked Vault",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
