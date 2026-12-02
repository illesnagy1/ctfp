package com.ctfp

import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every admin-only write route rejects guests with 401 and players with 403. */
class AuthorizationTest {
    // Ids don't exist: the auth check must run before anything looks them up.
    private val adminRoutes =
        listOf(
            HttpMethod.Post to "/v1/challenges",
            HttpMethod.Put to "/v1/challenges",
            HttpMethod.Delete to "/v1/challenges",
            HttpMethod.Put to "/v1/challenges/999999",
            HttpMethod.Delete to "/v1/challenges/999999",
            HttpMethod.Get to "/v1/challenges/999999/flags",
            HttpMethod.Post to "/v1/challenges/999999/flags",
            HttpMethod.Put to "/v1/flags/999999",
            HttpMethod.Delete to "/v1/flags/999999",
            HttpMethod.Post to "/v1/challenges/999999/files",
            HttpMethod.Delete to "/v1/files/999999",
            HttpMethod.Get to "/v1/admin/submissions",
            HttpMethod.Get to "/v1/admin/users",
            HttpMethod.Post to "/v1/admin/users",
            HttpMethod.Put to "/v1/admin/users",
            HttpMethod.Patch to "/v1/admin/users",
            HttpMethod.Get to "/v1/admin/users/999999",
            HttpMethod.Put to "/v1/admin/users/999999",
            // Banning is a patch or an update of `isBanned`.
            HttpMethod.Patch to "/v1/admin/users/999999",
            HttpMethod.Delete to "/v1/admin/users/999999",
            HttpMethod.Put to "/v1/admin/settings",
        )

    @Test
    fun `guests get 401 and players 403 on admin routes`() =
        testApplication {
            configure()
            startApplication()
            val player = register("authz-player")

            for ((method, path) in adminRoutes) {
                // An invalid body: if validation ran first this would be a 400.
                val body = "[]".takeIf { method != HttpMethod.Get }
                assertEquals(HttpStatusCode.Unauthorized, call(method, path, body = body).status, "guest $method $path")
                assertEquals(HttpStatusCode.Forbidden, call(method, path, player, body).status, "player $method $path")
            }
        }
}
