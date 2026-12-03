package com.ctfp

import com.ctfp.domain.db.withTransaction
import com.ctfp.plugins.allTables
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResetRoutesTest {
    @Test
    fun `only admins can reset`() =
        testApplication {
            configure()
            startApplication()
            val player = register("reset-player")

            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Post, "/v1/admin/reset").status)
            assertEquals(HttpStatusCode.Forbidden, call(HttpMethod.Post, "/v1/admin/reset", player).status)
        }

    @Test
    fun `a reset empties every table, so even the admin's own token stops working`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("reset-admin")
            challengeWithFlag(admin, "reset-me", """{"pattern":"reset-flag"}""")
            register("reset-bystander")

            assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Post, "/v1/admin/reset", admin).status)

            val rows = withTransaction { allTables.associate { it.tableName to it.selectAll().count() } }
            assertTrue(rows.values.all { it == 0L }, "tables left with rows: ${rows.filterValues { it > 0 }}")
            assertEquals(HttpStatusCode.Unauthorized, call(HttpMethod.Post, "/v1/admin/reset", admin).status)
        }
}
