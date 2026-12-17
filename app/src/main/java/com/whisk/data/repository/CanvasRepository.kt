package com.whisk.data.repository

import com.whisk.data.local.CanvasDao
import com.whisk.data.local.CanvasEntity
import com.whisk.domain.model.CanvasCard
import com.whisk.domain.model.CanvasConnection
import com.whisk.domain.model.CanvasDrawingElement
import com.whisk.domain.model.SpatialCanvas
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

class CanvasRepository(
    private val canvasDao: CanvasDao,
    private val activeVaultId: Flow<String> = flowOf("vault_personal"),
) {

    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allCanvases: Flow<List<SpatialCanvas>> = activeVaultId.flatMapLatest { vaultId ->
        canvasDao.getAllCanvasesByVaultId(vaultId)
    }.map { entities -> entities.map(::toDomain) }

    private fun toDomain(entity: CanvasEntity): SpatialCanvas {
        val cards: List<CanvasCard> = runCatching { json.decodeFromString<List<CanvasCard>>(entity.cardsJson) }
            .getOrDefault(emptyList())
        val connections: List<CanvasConnection> = runCatching {
            json.decodeFromString<List<CanvasConnection>>(entity.connectionsJson)
        }.getOrDefault(emptyList())
        val drawings: List<CanvasDrawingElement> = runCatching {
            json.decodeFromString<List<CanvasDrawingElement>>(entity.drawingsJson)
        }.getOrDefault(emptyList())
        return SpatialCanvas(
            id = entity.id,
            title = entity.title,
            cards = cards,
            connections = connections,
            drawings = drawings,
            updatedAt = entity.updatedAt,
        )
    }

    suspend fun getCanvasById(id: String): SpatialCanvas? {
        val vaultId = activeVaultId.first()
        if (vaultId == "__vault_locked__") return null
        val entity = canvasDao.getCanvasByIdInVault(id, vaultId) ?: return null
        return toDomain(entity)
    }

    suspend fun saveCanvas(canvas: SpatialCanvas) {
        val vaultId = activeVaultId.first()
        require(vaultId != "__vault_locked__") { "Cannot modify a canvas while its vault is locked" }
        val existing = canvasDao.getCanvasById(id = canvas.id)
        require(existing == null || existing.vaultId == vaultId) {
            "Cannot overwrite a canvas owned by another vault"
        }
        canvasDao.insertCanvas(
            CanvasEntity(
                id = canvas.id,
                title = canvas.title,
                cardsJson = json.encodeToString(canvas.cards),
                connectionsJson = json.encodeToString(canvas.connections),
                drawingsJson = json.encodeToString(canvas.drawings),
                updatedAt = System.currentTimeMillis(),
                vaultId = vaultId,
            ),
        )
    }

    suspend fun deleteCanvas(id: String) {
        val vaultId = activeVaultId.first()
        if (vaultId != "__vault_locked__") canvasDao.deleteCanvasInVault(id, vaultId)
    }
}
