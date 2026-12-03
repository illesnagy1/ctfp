package com.ctfp.service

import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.FileTable
import com.ctfp.dto.Settings
import com.ctfp.plugins.allTables
import com.ctfp.storage.FileStorage
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigRenderOptions
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.hocon.Hocon
import kotlinx.serialization.hocon.decodeFromConfig
import kotlinx.serialization.hocon.encodeToConfig
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.deleteAll
import org.jetbrains.exposed.v1.jdbc.select
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.writeText

/**
 * Keeps the [Settings] in memory and persists them as HOCON to [file]. A missing file means defaults; it is created
 * on the first update. Reads are served from memory, so edits made to the file by hand need a restart.
 */
@OptIn(ExperimentalSerializationApi::class)
class SettingsService(
    private val file: Path,
) {
    private val hocon = Hocon { encodeDefaults = true }
    private val mutex = Mutex()

    @Volatile
    var current: Settings = load()
        private set

    fun getSettings(): Settings = current

    suspend fun updateSettings(settings: Settings): Settings =
        mutex.withLock {
            validate(settings)
            withContext(Dispatchers.IO) { write(settings) }
            current = settings
            settings
        }

    /**
     * Empties every table, users included, and deletes the uploaded files from [storage]. The schema and the settings
     * stay. The caller's own account goes too, so nobody is logged in afterwards.
     */
    suspend fun resetAll(storage: FileStorage) {
        val keys =
            withTransaction {
                val keys = FileTable.select(FileTable.storageKey).map { it[FileTable.storageKey] }
                // sortTablesByReferences lists referenced tables first, so reversed, no foreign key blocks a delete.
                SchemaUtils.sortTablesByReferences(allTables.asList()).asReversed().forEach { it.deleteAll() }
                keys
            }
        // After the commit: a failed delete must not leave rows pointing at files that are already gone.
        keys.forEach { storage.delete(it) }
    }

    private fun load(): Settings =
        if (file.exists()) {
            hocon.decodeFromConfig(ConfigFactory.parseFile(file.toFile()).resolve())
        } else {
            Settings()
        }

    /** Writes to a sibling temp file and moves it into place, so a crash never leaves a half-written file. */
    private fun write(settings: Settings) {
        file.toAbsolutePath().parent?.createDirectories()
        val rendered =
            hocon
                .encodeToConfig(settings)
                .root()
                .render(ConfigRenderOptions.defaults().setOriginComments(false).setJson(false))
        val tmp = file.resolveSibling("${file.name}.tmp")
        tmp.writeText(rendered)
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** What [Settings]' `@JsonSchema` limits can't say; RequestValidation checks those. */
    private fun validate(settings: Settings) {
        (val ctfName, val startsAt, val endsAt) = settings
        if (ctfName.isBlank()) {
            throw ApiException(HttpStatusCode.BadRequest, "ctfName must not be blank")
        }
        if (startsAt != null && endsAt != null && endsAt <= startsAt) {
            throw ApiException(HttpStatusCode.BadRequest, "endsAt must be after startsAt")
        }
    }
}
