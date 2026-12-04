package com.ctfp

import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The admin-only create / list / get / update / delete routes that share one shape: pages, teams, notifications, hints,
 * email templates and registration codes.
 */
class AdminCrudRoutesTest {
    /**
     * Runs the whole life of one resource. [marker] and [updatedMarker] are text that appears in the response only for
     * the created and the updated body. [duplicate] is true when the resource has a unique field, so a second create
     * must conflict.
     */
    private suspend fun ApplicationTestBuilder.crud(
        path: String,
        admin: String,
        player: String,
        created: String,
        updated: String,
        marker: String,
        updatedMarker: String,
        duplicate: Boolean,
        listQuery: String = "",
    ) {
        val list = "$path$listQuery"
        assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Get, list, null).status)
        assertEquals(HttpStatusCode.Forbidden, call(HttpMethod.Get, list, player).status)
        assertEquals(HttpStatusCode.Forbidden, call(HttpMethod.Post, path, player, created).status)

        assertEquals(HttpStatusCode.Created, call(HttpMethod.Post, path, admin, created).status)
        if (duplicate) assertEquals(HttpStatusCode.Conflict, call(HttpMethod.Post, path, admin, created).status)

        val items = Json.parseToJsonElement(call(HttpMethod.Get, list, admin).bodyAsText()).jsonArray.map { it.jsonObject }
        val id = items.first { marker in it.toString() }["id"]!!.jsonPrimitive.int
        val item = "$path/$id"

        val fetched = call(HttpMethod.Get, item, admin)
        assertEquals(HttpStatusCode.OK, fetched.status)
        assertTrue(marker in fetched.bodyAsText())

        assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Put, item, admin, updated).status)
        val after = call(HttpMethod.Get, item, admin).bodyAsText()
        assertTrue(updatedMarker in after)
        assertFalse(marker in after)

        assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Delete, item, admin).status)
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, item, admin).status)
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Delete, item, admin).status)
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Put, item, admin, updated).status)
        assertEquals(HttpStatusCode.BadRequest, call(HttpMethod.Get, "$path/not-a-number", admin).status)
    }

    private fun page(
        route: String,
        body: String,
    ) = """{"title":"crud page","route":"$route","format":"markdown","body":"$body"}"""

    @Test
    fun `pages`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-page-admin")
            crud(
                "/v1/pages",
                admin,
                register("crud-page-player"),
                created = page("/crud-page", "page-body-a"),
                updated = page("/crud-page", "page-body-b"),
                marker = "page-body-a",
                updatedMarker = "page-body-b",
                duplicate = true,
            )
        }

    @Test
    fun `teams`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-team-admin")
            val owner = userId("crud-team-admin")

            fun team(country: String) = """{"name":"crud team","ownerId":$owner,"country":"$country","website":null}"""
            crud(
                "/v1/teams",
                admin,
                register("crud-team-player"),
                created = team("HU"),
                updated = team("DE"),
                marker = """"country":"HU"""",
                updatedMarker = """"country":"DE"""",
                duplicate = true,
            )
        }

    @Test
    fun `notifications`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-notification-admin")

            fun notification(message: String) =
                """{"title":"crud notification","message":"$message","type":"INFO","pushAt":"2026-01-01T00:00:00Z"}"""
            crud(
                "/v1/notifications",
                admin,
                register("crud-notification-player"),
                created = notification("note-a"),
                updated = notification("note-b"),
                marker = "note-a",
                updatedMarker = "note-b",
                duplicate = false,
            )
        }

    @Test
    fun `hints`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-hint-admin")
            val challenge = challengeWithFlag(admin, "crud-hint-challenge", """{"pattern":"crud-hint-flag"}""")

            fun hint(body: String) = """{"challengeId":$challenge,"body":"$body","cost":5}"""
            crud(
                "/v1/hints",
                admin,
                register("crud-hint-player"),
                created = hint("hint-a"),
                updated = hint("hint-b"),
                marker = "hint-a",
                updatedMarker = "hint-b",
                duplicate = false,
                listQuery = "?challengeId=$challenge",
            )
            assertEquals(HttpStatusCode.BadRequest, call(HttpMethod.Get, "/v1/hints", admin).status)
        }

    @Test
    fun `email templates`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-mail-admin")

            fun template(body: String) = """{"subject":"crud subject","body":"$body"}"""
            crud(
                "/v1/email-templates",
                admin,
                register("crud-mail-player"),
                created = template("mail-a"),
                updated = template("mail-b"),
                marker = "mail-a",
                updatedMarker = "mail-b",
                duplicate = true,
            )
        }

    @Test
    fun `registration codes`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("crud-code-admin")

            fun code(maxUses: Int) = """{"code":"crud-code","maxUses":$maxUses,"expiresAt":"2099-01-01T00:00:00Z"}"""
            crud(
                "/v1/registration-codes",
                admin,
                register("crud-code-player"),
                created = code(4242),
                updated = code(4343),
                marker = """"maxUses":4242""",
                updatedMarker = """"maxUses":4343""",
                duplicate = true,
            )
        }
}
