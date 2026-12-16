package com.whisk.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "canvases",
    indices = [Index(value = ["vaultId"])],
)
data class CanvasEntity(
    @PrimaryKey val id: String,
    val title: String,
    val cardsJson: String,
    val connectionsJson: String,
    @ColumnInfo(defaultValue = "'[]'") val drawingsJson: String = "[]",
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "'vault_personal'") val vaultId: String = "vault_personal",
)
