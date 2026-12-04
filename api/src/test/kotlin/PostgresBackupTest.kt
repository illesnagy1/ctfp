package com.ctfp

import com.ctfp.config.PostgresConfig
import com.ctfp.domain.model.ChallengeTable
import com.ctfp.plugins.migrate
import com.ctfp.service.BackupService
import com.ctfp.storage.LocalFileStorage
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertAndGetId
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.Assume.assumeTrue
import org.testcontainers.DockerClientFactory
import org.testcontainers.postgresql.PostgreSQLContainer
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** The import's id-counter resync is dialect SQL: this runs it on PostgreSQL. Skipped without Docker or Podman. */
class PostgresBackupTest {
    @Test
    fun `after an import PostgreSQL hands out ids past the imported rows`() {
        assumeTrue("needs Docker or Podman", DockerClientFactory.instance().isDockerAvailable)
        PostgreSQLContainer("postgres:18-alpine").use { postgres ->
            postgres.start()
            migrate(PostgresConfig(embedded = false, url = postgres.jdbcUrl, user = postgres.username, password = postgres.password))
            Database.connect(postgres.jdbcUrl, user = postgres.username, password = postgres.password)

            // An explicit id, as an import writes them: the serial counter knows nothing about it.
            val explicitId = 500
            transaction {
                ChallengeTable.insert {
                    it[id] = explicitId
                    it[title] = "pg-backup"
                    it[maxAttempts] = 0
                    it[categories] = emptyList()
                    it[timeLimit] = 0
                    it[baseValue] = 100
                }
            }

            val dir = Files.createTempDirectory("pg-backup-test")
            val service = BackupService(LocalFileStorage(dir.resolve("uploads")))
            val archive = dir.resolve("export.zip")
            runBlocking {
                service.export(archive, "pw")
                service.import(archive, "pw")
            }

            val next =
                transaction {
                    ChallengeTable
                        .insertAndGetId {
                            it[title] = "after-import"
                            it[maxAttempts] = 0
                            it[categories] = emptyList()
                            it[timeLimit] = 0
                            it[baseValue] = 100
                        }.value
                }
            assertTrue(next > explicitId, "next id $next should be past $explicitId")
        }
    }
}
