package com.ctfp

import com.ctfp.domain.dao.UserDAO
import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.SubmissionTable
import com.ctfp.domain.model.UserTable
import com.ctfp.dto.ChallengeResponse
import com.ctfp.dto.FieldProblem
import com.ctfp.dto.Limits
import com.ctfp.dto.SubmissionResponse
import com.ctfp.dto.SubmissionResult
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubmissionRoutesTest {
    private suspend fun ApplicationTestBuilder.post(
        path: String,
        token: String?,
        body: String,
    ) = client.post(path) {
        token?.let { bearerAuth(it) }
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    /** A released challenge with one flag; returns its id. */
    private suspend fun ApplicationTestBuilder.challengeWithFlag(
        admin: String,
        title: String,
        flag: String,
        maxAttempts: Int = 0,
        isVisible: Boolean = true,
    ): Int {
        post(
            "/v1/challenges",
            admin,
            """{"title":"$title","description":null,"isVisible":$isVisible,""" +
                """"publishAt":"2026-01-01T00:00:00Z","maxAttempts":$maxAttempts,"categories":[],"timeLimit":0,$SCORING}""",
        )
        val all = client.get("/v1/challenges") { bearerAuth(admin) }.bodyAsText()
        val id = Json.decodeFromString<List<ChallengeResponse>>(all).single { it.title == title }.id
        assertEquals(HttpStatusCode.Created, post("/v1/challenges/$id/flags", admin, flag).status)
        return id
    }

    private suspend fun ApplicationTestBuilder.submit(
        challengeId: Int,
        token: String?,
        flag: String,
    ) = post("/v1/challenges/$challengeId/submissions", token, """{"flag":"$flag"}""")

    private suspend fun HttpResponse.result() = Json.decodeFromString<SubmissionResult>(bodyAsText())

    @Test
    fun `parallel submissions solve once and stay within max attempts`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("race-admin")
            val solver = register("race-solver")
            val guesser = register("race-guesser")

            fun flag(name: String) = """{"pattern":"flag{$name}","isCaseSensitive":true}"""
            val solveId = challengeWithFlag(admin, "race-solve", flag("race"))
            val limitId = challengeWithFlag(admin, "race-limit", flag("race-limit"), maxAttempts = 3)

            coroutineScope {
                (1..20).map { async { submit(solveId, solver, "flag{race}") } }.awaitAll()
                (1..20).map { async { submit(limitId, guesser, "flag{wrong}") } }.awaitAll()
            }

            suspend fun count(
                user: String,
                challengeId: Int,
                correct: Boolean,
            ): Long {
                val id = userId(user)
                return withTransaction {
                    SubmissionTable
                        .selectAll()
                        .where {
                            (SubmissionTable.userId eq id) and (SubmissionTable.challengeId eq challengeId) and
                                (SubmissionTable.isCorrect eq correct)
                        }.count()
                }
            }
            assertEquals(1, count("race-solver", solveId, correct = true))
            assertEquals(3, count("race-guesser", limitId, correct = false))
        }

    @Test
    fun `players solve challenges with the right flag`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("submit-admin")
            val player = register("submit-player")
            val id = challengeWithFlag(admin, "solvable", """{"pattern":"flag{right}","isCaseSensitive":false}""")

            assertEquals(HttpStatusCode.Unauthorized, submit(id, null, "flag{right}").status)
            assertEquals(SubmissionResult(correct = false), submit(id, player, "flag{wrong}").result())
            // Trimmed, and this flag ignores case.
            assertEquals(SubmissionResult(correct = true), submit(id, player, "  FLAG{Right} ").result())
            assertEquals(SubmissionResult(correct = true, alreadySolved = true), submit(id, player, "anything").result())
            assertEquals("[$id]", client.get("/v1/users/me/solves") { bearerAuth(player) }.bodyAsText())
            assertEquals("[]", client.get("/v1/users/me/solves") { bearerAuth(admin) }.bodyAsText())
        }

    @Test
    fun `wrong guesses are limited by max attempts`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("attempts-admin")
            val player = register("attempts-player")
            val id = challengeWithFlag(admin, "limited", """{"pattern":"secret"}""", maxAttempts = 2)

            assertEquals(SubmissionResult(correct = false, attemptsLeft = 1), submit(id, player, "nope").result())
            assertEquals(SubmissionResult(correct = false, attemptsLeft = 0), submit(id, player, "nope").result())
            val blocked = submit(id, player, "secret")
            assertEquals(HttpStatusCode.Forbidden, blocked.status)
            assertEquals("No attempts left", blocked.problem().detail)
        }

    @Test
    fun `hidden challenges can't be solved by players`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("hidden-submit-admin")
            val player = register("hidden-submit-player")
            val id = challengeWithFlag(admin, "hidden-solvable", """{"pattern":"x"}""", isVisible = false)

            assertEquals(HttpStatusCode.NotFound, submit(id, player, "x").status)
            // Admins can try their own hidden challenges.
            assertEquals(SubmissionResult(correct = true), submit(id, admin, "x").result())
        }

    @Test
    fun `blank, too long and banned submissions are rejected`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("reject-admin")
            val player = register("reject-player")
            val id = challengeWithFlag(admin, "rejecting", """{"pattern":"flag","isCaseSensitive":false}""")

            assertEquals(HttpStatusCode.BadRequest, submit(id, player, "   ").status)
            val tooLong = submit(id, player, "x".repeat(Limits.SUBMITTED_FLAG_MAX + 1))
            assertEquals(HttpStatusCode.BadRequest, tooLong.status)
            val problem = tooLong.problem()
            assertEquals("flag must be at most ${Limits.SUBMITTED_FLAG_MAX} characters", problem.detail)
            assertEquals(listOf(FieldProblem("#/flag", problem.detail!!)), problem.errors)

            withTransaction { UserDAO.find { UserTable.username eq "reject-player" }.single().isBanned = true }
            assertEquals(HttpStatusCode.Unauthorized, submit(id, player, "flag").status)
        }

    @Test
    fun `submissions keep the submitter's ip and user agent`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("origin-admin")
            val player = register("origin-player")
            val other = register("origin-other")
            val id = challengeWithFlag(admin, "origin", """{"pattern":"flag{origin}"}""")

            client.post("/v1/challenges/$id/submissions") {
                bearerAuth(player)
                header(HttpHeaders.XForwardedFor, "203.0.113.7")
                header(HttpHeaders.UserAgent, "Firefox/1" + "x".repeat(Limits.USER_AGENT_MAX))
                contentType(ContentType.Application.Json)
                setBody("""{"flag":"nope"}""")
            }
            submit(id, other, "flag{origin}")

            suspend fun list(
                path: String,
                token: String,
            ) = Json.decodeFromString<List<SubmissionResponse>>(client.get(path) { bearerAuth(token) }.bodyAsText())

            val mine = list("/v1/users/me/submissions", player).single()
            assertEquals("203.0.113.7", mine.ipAddress)
            assertEquals(Limits.USER_AGENT_MAX, mine.userAgent?.length)
            assertEquals(Pair("nope", false), mine.submittedFlag to mine.isCorrect)
            assertEquals("origin", mine.challengeTitle)

            val all = list("/v1/admin/submissions", admin).filter { it.challengeId == id }
            assertEquals(listOf("origin-other", "origin-player"), all.map { it.username })
            assertEquals(HttpStatusCode.Forbidden, client.get("/v1/admin/submissions") { bearerAuth(player) }.status)

            val playerId =
                withTransaction {
                    UserDAO
                        .find { UserTable.username eq "origin-player" }
                        .single()
                        .id.value
                }
            assertEquals(listOf(mine), list("/v1/admin/users/$playerId/submissions", admin))
            assertEquals(HttpStatusCode.Forbidden, client.get("/v1/admin/users/$playerId/submissions") { bearerAuth(player) }.status)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/admin/users/0/submissions") { bearerAuth(admin) }.status)
        }

    @Test
    fun `two challenges may accept the same flag, one challenge only once`() =
        testApplication {
            configure()
            startApplication()
            val admin = registerAdmin("shared-flag-admin")
            val player = register("shared-flag-player")
            val flag = """{"pattern":"flag{shared}","isCaseSensitive":true}"""
            val first = challengeWithFlag(admin, "shared-flag-1", flag)
            val second = challengeWithFlag(admin, "shared-flag-2", flag)

            assertEquals(HttpStatusCode.Conflict, post("/v1/challenges/$first/flags", admin, flag).status)
            assertTrue(submit(first, player, "flag{shared}").result().correct)
            assertTrue(submit(second, player, "flag{shared}").result().correct)
        }
}
