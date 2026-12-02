package com.ctfp

import com.ctfp.config.PostgresConfig
import com.ctfp.config.enum.UserRole
import com.ctfp.domain.model.ChallengeTable
import com.ctfp.domain.model.SubmissionTable
import com.ctfp.domain.model.UserTable
import com.ctfp.plugins.allTables
import com.ctfp.plugins.migrate
import org.jetbrains.exposed.v1.core.ExperimentalDatabaseMigrationApi
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertAndGetId
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import org.junit.Assume.assumeTrue
import org.testcontainers.DockerClientFactory
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The schema as production gets it: the Flyway migrations on PostgreSQL, which the H2 tests never run. Needs Docker or
 * Podman (for Podman: DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock); skipped without one.
 */
class PostgresSchemaTest {
    @OptIn(ExperimentalDatabaseMigrationApi::class)
    @Test
    fun `the migrations build the schema the tables describe`() {
        assumeTrue("needs Docker or Podman", DockerClientFactory.instance().isDockerAvailable)
        PostgreSQLContainer(POSTGRES_IMAGE).use { postgres ->
            postgres.start()
            migrate(PostgresConfig(embedded = false, url = postgres.jdbcUrl, user = postgres.username, password = postgres.password))
            val database = Database.connect(postgres.jdbcUrl, user = postgres.username, password = postgres.password)

            // As in GenerateMigration: SERIAL ids make their own sequences, which Exposed misreports as missing.
            val missing =
                transaction(database) { MigrationUtils.statementsRequiredForDatabaseMigration(*allTables) }
                    .filterNot { it.startsWith("CREATE SEQUENCE") }
            assertEquals(emptyList(), missing)

            // The partial unique index behind SubmissionService's row lock, which H2 skips: one solve per player.
            transaction(database) {
                val user =
                    UserTable.insertAndGetId {
                        it[username] = "pg-solver"
                        it[email] = "pg-solver@example.com"
                        it[passwordHash] = "unused"
                        it[role] = UserRole.USER
                    }
                val challenge =
                    ChallengeTable.insertAndGetId {
                        it[title] = "pg-challenge"
                        it[maxAttempts] = 0
                        it[categories] = emptyList()
                        it[timeLimit] = 0
                        it[baseValue] = 100
                    }

                fun solve() =
                    SubmissionTable.insert {
                        it[userId] = user
                        it[challengeId] = challenge
                        it[submittedFlag] = "flag"
                        it[isCorrect] = true
                    }
                solve()
                assertFailsWith<ExposedSQLException> { solve() }
            }
        }
    }

    private companion object {
        /** The major version compose.yaml runs. */
        const val POSTGRES_IMAGE = "postgres:18-alpine"
    }
}
