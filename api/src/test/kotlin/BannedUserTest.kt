package com.ctfp

import com.ctfp.domain.dao.UserDAO
import com.ctfp.domain.db.withTransaction
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** A ban takes effect at once, even for tokens issued before it. Players have no hint routes yet (hints are admin only). */
class BannedUserTest {
    @Test
    fun `a token issued before the ban is rejected`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("preban-admin")
            val banned = register("preban-player")
            val active = register("preban-control")
            val id = challengeWithFlag(admin, "banned-challenge", """{"pattern":"banned-flag"}""")
            val submit = "/v1/challenges/$id/submissions"
            val download = "/v1/files/999999/download"

            // Before the ban the requests get through authentication: a miss on the file, the profile.
            assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, download, banned).status)
            assertEquals(HttpStatusCode.OK, call(HttpMethod.Get, "/v1/users/me", banned).status)

            withTransaction { UserDAO[userId("preban-player")].isBanned = true }

            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Post, submit, banned, """{"flag":"banned-flag"}""").status)
            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Get, download, banned).status)
            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Get, "/v1/users/me", banned).status)
            // Only the banned user is affected.
            assertEquals(HttpStatusCode.OK, call(HttpMethod.Post, submit, active, """{"flag":"banned-flag"}""").status)
        }
}
