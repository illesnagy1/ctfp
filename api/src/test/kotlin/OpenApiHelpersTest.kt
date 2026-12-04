package com.ctfp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What `operation`, `mergePatchOf` and `mergePatchesOf` (controller/helper) put in the generated OpenAPI document. */
class OpenApiHelpersTest {
    private val doc: JsonObject by lazy { Json.parseToJsonElement(buildOpenApi("test")).jsonObject }

    private fun operation(
        path: String,
        method: String,
    ) = doc
        .getValue("paths")
        .jsonObject
        .getValue(path)
        .jsonObject
        .getValue(method)
        .jsonObject

    private fun patchSchema(operation: JsonObject) =
        operation
            .getValue("requestBody")
            .jsonObject
            .getValue("content")
            .jsonObject
            .getValue("application/merge-patch+json")
            .jsonObject
            .getValue("schema")
            .jsonObject

    @Test
    fun `operation names the route and documents its errors as problem details`() {
        val listPages = operation("/v1/pages", "get")
        assertEquals("listPages", listPages.getValue("operationId").jsonPrimitive.content)

        val responses = listPages.getValue("responses").jsonObject
        // The ones named, plus the 429 and 500 any route can send.
        for (status in listOf("401", "403", "429", "500")) {
            val content =
                responses
                    .getValue(status)
                    .jsonObject
                    .getValue("content")
                    .jsonObject
            assertTrue("application/problem+json" in content, "$status is documented as problem details")
        }
    }

    @Test
    fun `mergePatchOf documents the body as a patch with nothing required`() {
        val route = operation("/v1/users/me", "patch")
        assertTrue(
            route
                .getValue("requestBody")
                .jsonObject
                .getValue("required")
                .jsonPrimitive.content
                .toBoolean(),
        )
        assertEquals("#/components/schemas/UserUpdatePatch", patchSchema(route).getValue("\$ref").jsonPrimitive.content)

        // Named after the request, and every field optional.
        val schemas =
            doc
                .getValue("components")
                .jsonObject
                .getValue("schemas")
                .jsonObject
        val patch = schemas.getValue("UserUpdatePatch").jsonObject
        assertEquals("UserUpdatePatch", patch.getValue("title").jsonPrimitive.content)
        assertFalse("required" in patch, "a patch has no required fields")
    }

    @Test
    fun `mergePatchesOf documents an object of patches keyed by id`() {
        val values = patchSchema(operation("/v1/admin/users", "patch")).getValue("additionalProperties").jsonObject
        assertEquals("#/components/schemas/AdminUserUpdatePatch", values.getValue("\$ref").jsonPrimitive.content)
    }
}
