package com.ctfp

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import net.lingala.zip4j.ZipFile
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackupRoutesTest {
    private suspend fun ApplicationTestBuilder.export(
        admin: String,
        password: String? = null,
    ): ByteArray {
        val body = if (password == null) "{}" else """{"password":"$password"}"""
        val response = call(HttpMethod.Post, "/v1/admin/export", admin, body)
        assertEquals(HttpStatusCode.OK, response.status)
        return response.bodyAsBytes()
    }

    private suspend fun ApplicationTestBuilder.import(
        admin: String,
        archive: ByteArray,
        password: String? = null,
    ) = client.post("/v1/admin/import") {
        bearerAuth(admin)
        setBody(
            MultiPartFormDataContent(
                formData {
                    password?.let { append("password", it) }
                    append(
                        "file",
                        archive,
                        Headers.build {
                            append(HttpHeaders.ContentType, "application/zip")
                            append(HttpHeaders.ContentDisposition, "filename=\"export.zip\"")
                        },
                    )
                },
            ),
        )
    }

    private suspend fun ApplicationTestBuilder.upload(
        challengeId: Int,
        admin: String,
        bytes: ByteArray,
    ): Int {
        val response =
            client.post("/v1/challenges/$challengeId/files") {
                bearerAuth(admin)
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append(
                                "file",
                                bytes,
                                Headers.build {
                                    append(HttpHeaders.ContentType, "text/plain")
                                    append(HttpHeaders.ContentDisposition, "filename=\"note.txt\"")
                                },
                            )
                        },
                    ),
                )
            }
        assertEquals(HttpStatusCode.Created, response.status)
        return Regex(""""id":(\d+)""").find(response.bodyAsText())!!.groupValues[1].toInt()
    }

    private fun isEncrypted(archive: ByteArray): Boolean {
        val zip = Files.createTempFile("backup-test", ".zip")
        try {
            Files.write(zip, archive)
            return ZipFile(zip.toFile()).isEncrypted
        } finally {
            Files.delete(zip)
        }
    }

    @Test
    fun `only admins can export or import`() =
        testApplication {
            configure()
            startApplication()
            val player = register("backup-player")

            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Post, "/v1/admin/export", null, "{}").status)
            assertEquals(HttpStatusCode.Forbidden, call(HttpMethod.Post, "/v1/admin/export", player, "{}").status)
            assertEquals(HttpStatusCode.Forbidden, import(player, ByteArray(0)).status)
        }

    @Test
    fun `an import brings back rows and uploads, and new rows still get fresh ids`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("backup-admin")
            val challengeId = challengeWithFlag(admin, "backup-me", """{"pattern":"backup-flag"}""")
            val bytes = "note for the archive".toByteArray()
            val fileId = upload(challengeId, admin, bytes)

            val archive = export(admin)
            // Plain: readable by any ZIP tool.
            assertTrue(!isEncrypted(archive))

            // Lose the challenge, its flag and its upload, then import.
            assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Delete, "/v1/challenges/$challengeId", admin).status)
            assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, "/v1/files/$fileId/download", admin).status)

            assertEquals(HttpStatusCode.NoContent, import(admin, archive).status)

            assertContentEquals(bytes, call(HttpMethod.Get, "/v1/files/$fileId/download", admin).bodyAsBytes())
            assertEquals(HttpStatusCode.OK, call(HttpMethod.Get, "/v1/challenges/$challengeId", admin).status)
            // The id counter moved past the imported rows.
            assertTrue(challengeWithFlag(admin, "after-import", """{"pattern":"after-flag"}""") > challengeId)
        }

    @Test
    fun `a password protects the archive and a wrong one imports nothing`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("backup-secret-admin")
            val challengeId = challengeWithFlag(admin, "secret-me", """{"pattern":"secret-flag"}""")

            val archive = export(admin, "s3cret")
            assertTrue(isEncrypted(archive))
            call(HttpMethod.Delete, "/v1/challenges/$challengeId", admin)

            assertEquals(HttpStatusCode.BadRequest, import(admin, archive).status)
            assertEquals(HttpStatusCode.BadRequest, import(admin, archive, "wrong").status)
            assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, "/v1/challenges/$challengeId", admin).status)

            assertEquals(HttpStatusCode.NoContent, import(admin, archive, "s3cret").status)
            assertEquals(HttpStatusCode.OK, call(HttpMethod.Get, "/v1/challenges/$challengeId", admin).status)
        }

    @Test
    fun `something that is not an export is refused`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("backup-junk-admin")

            assertEquals(HttpStatusCode.BadRequest, import(admin, "not a zip".toByteArray()).status)
        }
}
