package com.ctfp.service

import com.ctfp.domain.db.clearAllTables
import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.FileTable
import com.ctfp.plugins.allTables
import com.ctfp.storage.FileStorage
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.jetbrains.exposed.v1.core.ArrayColumnType
import org.jetbrains.exposed.v1.core.BooleanColumnType
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.EntityIDColumnType
import org.jetbrains.exposed.v1.core.EnumerationColumnType
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.StringColumnType
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.dao.id.IdTable
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import org.jetbrains.exposed.v1.core.vendors.currentDialect
import org.jetbrains.exposed.v1.datetime.KotlinInstantColumnType
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Clock
import kotlin.time.Instant

private const val FORMAT = 1
private const val BATCH_SIZE = 500
private const val NOT_AN_EXPORT = "Not a valid export archive"

/** What `manifest.json` in an export says: which format, when, and every table's columns, so an import can refuse another schema. */
@Serializable
private data class Manifest(
    val format: Int,
    val createdAt: String,
    val tables: Map<String, List<String>>,
)

/**
 * Exports everything to one ZIP, optionally AES-256 encrypted, and imports it again:
 * `manifest.json`, `data/<table>.jsonl` (one JSON object per row, so it works on H2 and PostgreSQL alike) and
 * `files/<storage key>` for every upload. Settings are not part of it, they live in their own file.
 */
class BackupService(
    private val storage: FileStorage,
) {
    private val json = Json

    /** Writes the archive to [target]; encrypted when [password] isn't empty. */
    suspend fun export(
        target: Path,
        password: String?,
    ) = withContext(Dispatchers.IO) {
        val secret = password?.takeIf { it.isNotEmpty() }?.toCharArray()
        val params =
            ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                if (secret != null) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }
        val tables = SchemaUtils.sortTablesByReferences(allTables.asList())
        val out = Files.newOutputStream(target).buffered()
        (if (secret != null) ZipOutputStream(out, secret) else ZipOutputStream(out)).use { zip ->
            withTransaction {
                for (table in tables) {
                    zip.entry("data/${table.tableName}.jsonl", params) { sink ->
                        table.selectAll().forEach { row ->
                            val line = buildJsonObject { for (c in table.columns) put(c.name, row[c].toJson()) }
                            sink.write(json.encodeToString(JsonObject.serializer(), line).toByteArray())
                            sink.write('\n'.code)
                        }
                    }
                }
                for (key in FileTable.select(FileTable.storageKey).map { it[FileTable.storageKey] }) {
                    zip.entry("files/$key", params) { sink -> storage.open(key).use { it.copyTo(sink) } }
                }
                val manifest = Manifest(FORMAT, Clock.System.now().toString(), schema(tables))
                zip.entry("manifest.json", params) { it.write(json.encodeToString(manifest).toByteArray()) }
            }
        }
    }

    /**
     * Replaces everything with the archive at [archive]. All or nothing for the database; a wrong password, another
     * schema or a damaged archive changes nothing.
     */
    suspend fun import(
        archive: Path,
        password: String?,
    ) {
        try {
            val zip = openArchive(archive, password)
            val tables = SchemaUtils.sortTablesByReferences(allTables.asList())
            requireSameSchema(zip, tables)

            val [oldKeys, newKeys] =
                withTransaction {
                    val old = FileTable.select(FileTable.storageKey).map { it[FileTable.storageKey] }
                    clearAllTables()
                    for (table in tables) {
                        restore(zip, table)
                    }
                    resyncIds(tables)
                    val new = FileTable.select(FileTable.storageKey).map { it[FileTable.storageKey] }
                    // Inside the transaction: a missing file rolls everything back.
                    for (key in new) {
                        restoreUpload(zip, key)
                    }
                    old to new
                }
            // After the commit; files an import brings back under the same key stay.
            (oldKeys - newKeys.toSet()).forEach { storage.delete(it) }
        } catch (e: ZipException) {
            val wrongPassword = e.type == ZipException.Type.WRONG_PASSWORD
            throw ApiException(HttpStatusCode.BadRequest, if (wrongPassword) "Wrong password" else NOT_AN_EXPORT, e)
        }
    }

    private fun openArchive(
        archive: Path,
        password: String?,
    ): ZipFile {
        val zip = ZipFile(archive.toFile(), password?.takeIf { it.isNotEmpty() }?.toCharArray())
        if (!zip.isValidZipFile) throw ApiException(HttpStatusCode.BadRequest, NOT_AN_EXPORT)
        if (zip.isEncrypted && password.isNullOrEmpty()) {
            throw ApiException(HttpStatusCode.BadRequest, "The archive is password protected")
        }
        return zip
    }

    private fun requireSameSchema(
        zip: ZipFile,
        tables: List<Table>,
    ) {
        val manifest = json.decodeFromString<Manifest>(zip.readText("manifest.json"))
        val sameTables = manifest.tables.mapValues { it.value.toSet() } == schema(tables).mapValues { it.value.toSet() }
        if (manifest.format != FORMAT || !sameTables) {
            throw ApiException(HttpStatusCode.Conflict, "The archive was made by another version of the app: its tables differ")
        }
    }

    private suspend fun restoreUpload(
        zip: ZipFile,
        key: String,
    ) {
        val header =
            zip.getFileHeader("files/$key")
                ?: throw ApiException(HttpStatusCode.BadRequest, "The archive is missing the upload $key")
        zip.getInputStream(header).use { storage.put(key, it) }
    }

    /** Inserts the rows of [table] from the archive; ids are kept, since other rows and the uploads point at them. */
    @Suppress("UNCHECKED_CAST") // columns are set from their own declared types
    private fun JdbcTransaction.restore(
        zip: ZipFile,
        table: Table,
    ) {
        val header =
            zip.getFileHeader("data/${table.tableName}.jsonl")
                ?: throw ApiException(HttpStatusCode.BadRequest, "The archive has no data for ${table.tableName}")
        zip.getInputStream(header).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.chunked(BATCH_SIZE).forEach { chunk ->
                val rows = chunk.map { json.parseToJsonElement(it).jsonObject }
                table.batchInsert(rows, shouldReturnGeneratedValues = false) { row ->
                    for (column in table.columns) {
                        val value =
                            row[column.name]
                                ?: throw ApiException(HttpStatusCode.BadRequest, "A ${table.tableName} row lacks ${column.name}")
                        this[column as Column<Any?>] = column.columnType.fromJson(value, column.name)
                    }
                }
            }
        }
    }

    /** The rows came in with their ids, so the counters that hand out new ones must move past them. */
    @Suppress("UNCHECKED_CAST") // every table here has Int ids, as scalarFromJson assumes
    private fun JdbcTransaction.resyncIds(tables: List<Table>) {
        for (table in tables.filterIsInstance<IdTable<Int>>()) {
            val max = table.id.max()
            val next = (table.select(max).single()[max]?.value ?: 0) + 1
            val name = identity(table)
            // Exposed has no API to move a counter, so this part is dialect SQL.
            if (currentDialect is PostgreSQLDialect) {
                exec("SELECT setval(pg_get_serial_sequence('$name', 'id'), $next, false)") { }
            } else {
                exec("ALTER TABLE $name ALTER COLUMN id RESTART WITH $next")
            }
        }
    }
}

private fun schema(tables: List<Table>) = tables.associate { it.tableName to it.columns.map { c -> c.name } }

private fun ZipOutputStream.entry(
    name: String,
    params: ZipParameters,
    write: (OutputStream) -> Unit,
) {
    params.fileNameInZip = name
    putNextEntry(params)
    write(this)
    closeEntry()
}

private fun ZipFile.readText(name: String): String {
    val header = getFileHeader(name) ?: throw ApiException(HttpStatusCode.BadRequest, NOT_AN_EXPORT)
    return getInputStream(header).use { it.readBytes().decodeToString() }
}

private fun Any?.toJson(): JsonElement =
    when (this) {
        null -> JsonNull
        is EntityID<*> -> value.toJson()
        is Boolean -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is Enum<*> -> JsonPrimitive(name)
        is List<*> -> JsonArray(map { it.toJson() })
        else -> JsonPrimitive(toString()) // text, and instants as ISO-8601
    }

private fun IColumnType<*>.fromJson(
    value: JsonElement,
    column: String,
): Any? =
    when {
        value is JsonNull -> null
        this is ArrayColumnType<*, *> -> value.jsonArray.map { delegate.fromJson(it, column) }
        else -> scalarFromJson(value.jsonPrimitive, column)
    }

@Suppress("UNCHECKED_CAST") // see the EntityIDColumnType case
private fun IColumnType<*>.scalarFromJson(
    text: JsonPrimitive,
    column: String,
): Any? =
    when (val type = this) {
        // Ids and foreign keys are EntityIDs of the table they belong to; all tables use Int ids.
        is EntityIDColumnType<*> -> {
            EntityID(text.int, type.idColumn.table as IdTable<Int>)
        }

        is IntegerColumnType -> {
            text.int
        }

        is LongColumnType -> {
            text.long
        }

        is BooleanColumnType -> {
            text.boolean
        }

        is EnumerationColumnType<*> -> {
            type.klass.java.enumConstants
                .first { it.name == text.content }
        }

        is KotlinInstantColumnType -> {
            Instant.parse(text.content)
        }

        is StringColumnType -> {
            text.content
        }

        else -> {
            error("Export doesn't know the column type of $column (${type::class.simpleName}); add it to BackupService")
        }
    }
