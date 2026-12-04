package com.ctfp.controller

import com.ctfp.controller.helper.operation
import com.ctfp.dto.ExportRequest
import com.ctfp.plugins.adminOnly
import com.ctfp.service.ApiException
import com.ctfp.service.BackupService
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpStatusCode.Companion.BadRequest
import io.ktor.http.HttpStatusCode.Companion.Conflict
import io.ktor.http.HttpStatusCode.Companion.Forbidden
import io.ktor.http.HttpStatusCode.Companion.Unauthorized
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.http.content.LocalPathContent
import io.ktor.server.http.content.suppressCompression
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.time.Clock

/** Our own limits are the disk's; this only stops Ktor from cutting the archive part short. */
private const val MAX_IMPORT_BYTES = 8L * 1024 * 1024 * 1024

fun Route.backup(service: BackupService) {
    adminOnly {
        // Responds with the ZIP; the password goes in the body, never in a URL.
        post("/admin/export") {
            val password = call.receive<ExportRequest>().password
            val file =
                withContext(Dispatchers.IO) {
                    Files.createTempFile("ctfp-export-", ".zip")
                }
            try {
                service.export(file, password)
                val name = "ctfp-export-${Clock.System.now()}.zip"
                call.response.header(
                    HttpHeaders.ContentDisposition,
                    ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name).toString(),
                )
                // Already compressed, and encrypted when it has a password.
                call.suppressCompression()
                call.respond(LocalPathContent(file, ContentType.Application.Zip))
            } finally {
                withContext(Dispatchers.IO + NonCancellable) {
                    Files.deleteIfExists(file)
                }
            }
        }.operation("exportData", BadRequest, Unauthorized, Forbidden)

        // multipart/form-data with one `file` part (an export) and an optional `password` field. Replaces all data.
        post("/admin/import") {
            val file =
                withContext(Dispatchers.IO) {
                    Files.createTempFile("ctfp-import-", ".zip")
                }
            try {
                var password: String? = null
                var received = false
                call.receiveMultipart(formFieldLimit = MAX_IMPORT_BYTES).forEachPart { part ->
                    try {
                        if (part is PartData.FileItem && part.name == "file" && !received) {
                            withContext(Dispatchers.IO) {
                                part.provider().toInputStream().use { Files.copy(it, file, StandardCopyOption.REPLACE_EXISTING) }
                            }
                            received = true
                        } else if (part is PartData.FormItem && part.name == "password") {
                            password = part.value
                        }
                    } finally {
                        part.release()
                    }
                }
                if (!received) throw ApiException(BadRequest, "Missing `file` part")

                service.import(file, password)

                call.respond(HttpStatusCode.NoContent)
            } finally {
                withContext(Dispatchers.IO + NonCancellable) {
                    Files.deleteIfExists(file)
                }
            }
        }.operation("importData", BadRequest, Unauthorized, Forbidden, Conflict)
    }
}
