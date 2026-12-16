package com.whisk.data.repository

import com.whisk.data.local.NoteDao
import com.whisk.data.local.ObjectRelationshipEntity
import com.whisk.data.local.ObjectTypeDao
import com.whisk.data.local.RelationshipDao
import com.whisk.data.rag.repository.IndexingRepository
import com.whisk.domain.model.ObjectRelationship
import com.whisk.domain.model.RelationshipDetail
import com.whisk.domain.model.RelationshipType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RelationshipRepository(
    private val relationshipDao: RelationshipDao,
    private val noteDao: NoteDao,
    private val objectTypeDao: ObjectTypeDao,
    private val indexingRepository: IndexingRepository? = null,
    private val activeVaultIdProvider: () -> String = { "vault_personal" },
) {

    fun getRelationshipsForObject(objectId: String): Flow<List<RelationshipDetail>> = flow {
        val vaultId = activeVaultIdProvider()
        val initialNotes = noteDao.getAllNotesDirectByVaultId(vaultId).associateBy { it.id }
        if (objectId !in initialNotes) {
            emit(emptyList())
            return@flow
        }

        relationshipDao.getRelationshipsForObject(objectId).collect { entities ->
            val notesMap = noteDao.getAllNotesDirectByVaultId(vaultId).associateBy { it.id }
            val typeDefs = objectTypeDao.getAllObjectTypeDefinitionsDirect().associateBy { it.id }
            val details = entities.mapNotNull { entity ->
                val isSource = entity.sourceObjectId == objectId
                val otherId = if (isSource) entity.targetObjectId else entity.sourceObjectId
                val otherNote = notesMap[otherId] ?: return@mapNotNull null
                val relType = RelationshipType.fromString(entity.relationshipType)
                val typeDef = typeDefs[otherNote.typeId]
                RelationshipDetail(
                    relationshipId = entity.id,
                    isSource = isSource,
                    otherObjectId = otherId,
                    otherObjectTitle = otherNote.title,
                    otherObjectType = otherNote.typeId,
                    otherObjectIcon = typeDef?.icon ?: "description",
                    relationshipType = relType,
                    displayLabel = if (isSource) relType.displayName else relType.reciprocalName,
                    createdAt = entity.createdAt,
                )
            }
            emit(details)
        }
    }

    suspend fun addRelationship(
        sourceObjectId: String,
        targetObjectId: String,
        relationshipType: RelationshipType,
    ): Boolean {
        if (sourceObjectId == targetObjectId) return false
        val vaultId = activeVaultIdProvider()
        if (noteDao.getNoteByIdInVault(sourceObjectId, vaultId) == null ||
            noteDao.getNoteByIdInVault(targetObjectId, vaultId) == null
        ) return false

        relationshipDao.insertRelationship(
            ObjectRelationshipEntity(
                id = UUID.randomUUID().toString(),
                sourceObjectId = sourceObjectId,
                targetObjectId = targetObjectId,
                relationshipType = relationshipType.name,
                createdAt = System.currentTimeMillis(),
            ),
        )
        indexingRepository?.deleteIndexingState(sourceObjectId)
        indexingRepository?.deleteIndexingState(targetObjectId)
        return true
    }

    suspend fun removeRelationship(id: String) {
        val vaultId = activeVaultIdProvider()
        val rel = relationshipDao.getAllRelationshipsDirect().firstOrNull { relation ->
            relation.id == id &&
                noteDao.getNoteByIdInVault(relation.sourceObjectId, vaultId) != null &&
                noteDao.getNoteByIdInVault(relation.targetObjectId, vaultId) != null
        } ?: return
        relationshipDao.deleteRelationshipById(id)
        indexingRepository?.deleteIndexingState(rel.sourceObjectId)
        indexingRepository?.deleteIndexingState(rel.targetObjectId)
    }

    suspend fun removeRelationshipsBetween(objA: String, objB: String) {
        val vaultId = activeVaultIdProvider()
        if (noteDao.getNoteByIdInVault(objA, vaultId) == null ||
            noteDao.getNoteByIdInVault(objB, vaultId) == null
        ) return
        relationshipDao.deleteRelationshipsBetweenObjects(objA, objB)
        indexingRepository?.deleteIndexingState(objA)
        indexingRepository?.deleteIndexingState(objB)
    }

    fun getAllRelationships(): Flow<List<ObjectRelationship>> = flow {
        val vaultId = activeVaultIdProvider()
        relationshipDao.getAllRelationships().collect { entities ->
            val noteIds = noteDao.getAllNotesDirectByVaultId(vaultId).map { it.id }.toSet()
            emit(
                entities.filter { it.sourceObjectId in noteIds && it.targetObjectId in noteIds }
                    .map { it.toDomain() },
            )
        }
    }
}
