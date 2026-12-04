package com.ctfp

import com.ctfp.dto.AuthResponse
import com.ctfp.dto.Settings
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsRoutesTest {
    @Test
    fun `settings are public but only admins can update them`() =
        testApplication {
            configure()
            val register =
                client.post("/v1/auth/register") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"settings-user","email":"settings-user@example.com","password":"correct-horse"}""")
                }
            val token = Json.decodeFromString<AuthResponse>(register.bodyAsText()).token
            val body = """{"ctfName":"Hacked"}"""

            assertEquals(HttpStatusCode.OK, client.get("/v1/settings").status)
            assertEquals(
                HttpStatusCode.Unauthorized,
                client
                    .put("/v1/admin/settings") {
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }.status,
            )
            assertEquals(
                HttpStatusCode.Forbidden,
                client
                    .put("/v1/admin/settings") {
                        bearerAuth(token)
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }.status,
            )
        }

    @Test
    fun `the rules keep their markdown and line breaks`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("settings-rules-admin")
            val previous = call(HttpMethod.Get, "/v1/settings").bodyAsText()
            try {
                val rules =
                    """
                    # Rules

                    - No "DoS"
                    - Be nice: `a = b`
                    """.trimIndent()
                val settings = Json.encodeToString(Settings(rules = rules))
                assertEquals(HttpStatusCode.OK, call(HttpMethod.Put, "/v1/admin/settings", admin, settings).status)
                assertEquals(rules, Json.decodeFromString<Settings>(call(HttpMethod.Get, "/v1/settings").bodyAsText()).rules)

                val tooLong = Json.encodeToString(Settings(rules = "x".repeat(Settings.MAX_RULES_LENGTH + 1)))
                assertEquals(HttpStatusCode.BadRequest, call(HttpMethod.Put, "/v1/admin/settings", admin, tooLong).status)
            } finally {
                call(HttpMethod.Put, "/v1/admin/settings", admin, previous)
            }
        }

    @Test
    fun `an admin update is returned and persists`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("settings-admin")
            // Settings are global; put back exactly what was there.
            val previous = call(HttpMethod.Get, "/v1/settings").bodyAsText()
            try {
                val body = """{"ctfName":"Renamed","ctfDescription":"About it","registrationOpen":false,"maxTeamSize":7}"""
                val updated = call(HttpMethod.Put, "/v1/admin/settings", admin, body)
                assertEquals(HttpStatusCode.OK, updated.status)
                val expected = Settings(ctfName = "Renamed", ctfDescription = "About it", registrationOpen = false, maxTeamSize = 7)
                assertEquals(expected, Json.decodeFromString<Settings>(updated.bodyAsText()))
                // Public read sees it too.
                assertEquals(expected, Json.decodeFromString<Settings>(call(HttpMethod.Get, "/v1/settings").bodyAsText()))
            } finally {
                call(HttpMethod.Put, "/v1/admin/settings", admin, previous)
            }
            val restored = call(HttpMethod.Get, "/v1/settings").bodyAsText()
            assertEquals(Json.decodeFromString<Settings>(previous), Json.decodeFromString<Settings>(restored))
        }
}
