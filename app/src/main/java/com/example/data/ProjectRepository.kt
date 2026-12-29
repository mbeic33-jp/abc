package com.example.data

import com.example.core.model.ProjectData
import com.example.core.model.ProjectSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Single source of truth for local project persistence, unifying Room snapshots
 * with on-disk image and thumbnail storage.
 */
class ProjectRepository(
    private val dao: ProjectDao,
    private val imageManager: ImageManager
) {
    val summaries: Flow<List<ProjectSummary>> = dao.observeAll().map { entities ->
        entities.map { e ->
            ProjectSummary(
                id = e.id,
                name = e.name,
                description = e.description,
                thumbnailPath = e.thumbnailPath,
                updatedAtMs = e.updatedAtMs,
                isLocked = e.isLocked,
                pointCount = e.pointCount,
                collisionCount = e.collisionCount,
                hasPrediction = e.hasPrediction
            )
        }
    }

    suspend fun createProject(name: String, description: String = ""): ProjectData =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val project = ProjectData(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { "تحلیل جدید" },
                description = description.trim(),
                createdAtMs = now,
                updatedAtMs = now
            )
            saveProject(project, thumbnailPath = null)
            project
        }

    suspend fun saveProject(project: ProjectData, thumbnailPath: String? = null) =
        withContext(Dispatchers.IO) {
            val updated = project.copy(updatedAtMs = System.currentTimeMillis())
            val existingThumb = thumbnailPath ?: dao.getById(updated.id)?.thumbnailPath
            val entity = ProjectEntity(
                id = updated.id,
                name = updated.name,
                description = updated.description,
                thumbnailPath = existingThumb,
                updatedAtMs = updated.updatedAtMs,
                isLocked = updated.calibration.isLocked,
                pointCount = updated.points.size,
                collisionCount = updated.ellipseCollisions.size + updated.circleCollisions.size,
                hasPrediction = updated.prediction.hasEnoughData,
                snapshotJson = ProjectJsonCodec.encode(updated)
            )
            dao.upsert(entity)
        }

    suspend fun loadProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        val entity = dao.getById(id) ?: return@withContext null
        runCatching { ProjectJsonCodec.decode(entity.snapshotJson) }.getOrNull()
    }

    suspend fun duplicateProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        val original = loadProject(id) ?: return@withContext null
        val newId = UUID.randomUUID().toString()
        val (newImg, newThumb) = imageManager.copyProjectImages(original.id, newId)
        val copy = original.copy(
            id = newId,
            name = "${original.name} (کپی)",
            createdAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis(),
            calibration = original.calibration.copy(imagePath = newImg)
        )
        saveProject(copy, thumbnailPath = newThumb)
        copy
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
        imageManager.deleteProjectFiles(id)
    }
}
