package com.ctfp.service

import com.ctfp.domain.dao.ChallengeDAO
import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.ChallengeStartTable
import com.ctfp.domain.model.ChallengeTable
import com.ctfp.domain.model.FileOwner
import com.ctfp.domain.model.FileTable
import com.ctfp.domain.model.SubmissionTable
import com.ctfp.domain.model.UserTable
import com.ctfp.dto.ChallengeRequest
import com.ctfp.dto.ChallengeResponse
import com.ctfp.dto.DecayFunction
import com.ctfp.dto.Settings
import com.ctfp.dto.apply
import com.ctfp.dto.toDto
import com.ctfp.service.ScoreboardService.Companion.rankedPlayers
import com.ctfp.service.ScoreboardService.Companion.value
import com.ctfp.storage.FileStorage
import io.ktor.http.HttpStatusCode
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import kotlin.time.Clock

class ChallengeService(
    private val storage: FileStorage,
    /** The current platform settings: start, end and freeze times. */
    val settings: () -> Settings = { Settings() },
) : DefaultService<Int, ChallengeDAO, ChallengeRequest, ChallengeResponse>(
        dao = ChallengeDAO,
        table = ChallengeTable,
        // Create and every kind of update go through here, so this checks the scoring for all of them.
        apply = { dto -> apply(checkScoring(dto)) },
        toDto = ChallengeDAO::toDto,
    ) {
    /** Challenges players may see: visible, already published, and the CTF has started. */
    private fun released(): Op<Boolean> {
        val startsAt = settings().startsAt
        if (startsAt != null && Clock.System.now() < startsAt) return Op.FALSE
        return (ChallengeTable.isVisible eq true) and (ChallengeTable.publishAt lessEq Clock.System.now())
    }

    /** All challenges for admins, only released ones for everyone else; [userId] adds the caller's progress. */
    suspend fun getAll(
        includeUnreleased: Boolean,
        userId: Int? = null,
    ): List<ChallengeResponse> =
        withTransaction {
            val challenges = if (includeUnreleased) ChallengeDAO.all().toList() else ChallengeDAO.find(released()).toList()
            withStats(challenges, userId, admin = includeUnreleased)
        }

    /** Unreleased challenges are a 404 for non-admins, the same as missing ones, so their ids don't leak. */
    suspend fun get(
        id: Int,
        includeUnreleased: Boolean,
        userId: Int? = null,
    ): ChallengeResponse =
        withTransaction {
            val visible = if (includeUnreleased) ChallengeTable.id eq id else (ChallengeTable.id eq id) and released()
            val challenge = ChallengeDAO.find(visible).firstOrNull() ?: throw ApiException(HttpStatusCode.NotFound, "Not found")
            withStats(listOf(challenge), userId, admin = includeUnreleased).single()
        }

    /**
     * Starts [userId]'s clock on a timed challenge (once; later calls keep the first start) and returns the challenge,
     * now with its description. 400 for challenges without a time limit.
     */
    suspend fun start(
        id: Int,
        userId: Int,
    ): ChallengeResponse {
        val challenge = get(id, includeUnreleased = false, userId = userId)
        if (challenge.timeLimit <= 0) throw ApiException(HttpStatusCode.BadRequest, "This challenge isn't timed")
        withTransaction {
            // The player's row lock (as for submissions) runs their starts one at a time, so the first one stands.
            UserTable
                .select(UserTable.id)
                .where { UserTable.id eq userId }
                .forUpdate()
                .toList()
            val mine = (ChallengeStartTable.userId eq userId) and (ChallengeStartTable.challengeId eq id)
            if (ChallengeStartTable.select(ChallengeStartTable.id).where(mine).empty()) {
                ChallengeStartTable.insert {
                    it[ChallengeStartTable.userId] = userId
                    it[challengeId] = id
                }
            }
        }
        return get(id, includeUnreleased = false, userId = userId)
    }

    /** [get], but a timed challenge the player hasn't started is a 404 too: its files wait for Start. */
    suspend fun getUnlocked(
        id: Int,
        includeUnreleased: Boolean,
        userId: Int?,
    ): ChallengeResponse =
        get(id, includeUnreleased, userId).also { (val timeLimit, val startedAt) ->
            if (!includeUnreleased && timeLimit > 0 && startedAt == null) throw ApiException(HttpStatusCode.NotFound, "Not found")
        }

    /**
     * [challenges] with their current value and solver count, counted as on the scoreboard (frozen for non-[admin]s
     * like it), and for [userId] whether they solved each one, how many attempts are left and when they started it.
     * A timed challenge's description and connection info are hidden from players until they start it. Must run inside
     * a transaction.
     */
    private fun withStats(
        challenges: List<ChallengeDAO>,
        userId: Int?,
        admin: Boolean,
    ): List<ChallengeResponse> {
        val ids = challenges.map { it.id.value }
        if (ids.isEmpty()) return emptyList()

        val frozen = settings().freezeAt?.takeUnless { admin }?.let { SubmissionTable.submittedAt lessEq it } ?: Op.TRUE
        val solves =
            (SubmissionTable innerJoin UserTable)
                .select(SubmissionTable.challengeId)
                .where {
                    (SubmissionTable.isCorrect eq true) and (SubmissionTable.challengeId inList ids) and rankedPlayers() and frozen
                }.map { it[SubmissionTable.challengeId].value }
        val solversPerChallenge = solves.groupingBy { it }.eachCount()

        // The caller's own guesses: (challenge id, correct).
        val mine =
            userId?.let {
                SubmissionTable
                    .select(SubmissionTable.challengeId, SubmissionTable.isCorrect)
                    .where { (SubmissionTable.userId eq it) and (SubmissionTable.challengeId inList ids) }
                    .map { row -> row[SubmissionTable.challengeId].value to row[SubmissionTable.isCorrect] }
                    .groupBy({ [challengeId] -> challengeId }, { [_, correct] -> correct })
            }

        val started =
            userId
                ?.let {
                    ChallengeStartTable
                        .select(ChallengeStartTable.challengeId, ChallengeStartTable.startedAt)
                        .where { (ChallengeStartTable.userId eq it) and (ChallengeStartTable.challengeId inList ids) }
                        .associate { row -> row[ChallengeStartTable.challengeId].value to row[ChallengeStartTable.startedAt] }
                }.orEmpty()

        return challenges.map { challenge ->
            val id = challenge.id.value
            val guesses = mine?.get(id).orEmpty()
            val solved = mine?.let { guesses.any { it } }
            val locked = !admin && challenge.timeLimit > 0 && started[id] == null
            challenge.toDto().copy(
                description = challenge.description.takeUnless { locked },
                connectionInfo = challenge.connectionInfo.takeUnless { locked },
                startedAt = started[id],
                value = challenge.value(solversPerChallenge[id] ?: 0),
                solves = solversPerChallenge[id] ?: 0,
                solved = solved,
                attemptsLeft =
                    challenge.maxAttempts
                        .takeIf { solved == false && it > 0 }
                        ?.let { limit -> (limit - guesses.count { !it }).coerceAtLeast(0) },
            )
        }
    }

    // Flags, hints and submissions go with the challenge through ON DELETE CASCADE. Files are polymorphic (no foreign
    // key), so their rows are removed here and their contents once the delete is committed.

    override suspend fun delete(id: Int) {
        val keys =
            withTransaction {
                // Challenge row first: its lock makes a concurrent upload wait, so its file row is seen below.
                ChallengeDAO[id].delete()
                deleteFileRows(listOf(id))
            }
        FileService.deleteStored(storage, keys)
    }

    override suspend fun deleteMany(ids: List<Int>): Int {
        val [deleted, keys] =
            withTransaction {
                // Challenge rows first, see delete().
                val deleted = ChallengeTable.deleteWhere { ChallengeTable.id inList ids }
                deleted to deleteFileRows(ids)
            }
        FileService.deleteStored(storage, keys)
        return deleted
    }

    /** Must run inside a transaction; returns the storage keys of the removed rows. */
    private fun deleteFileRows(challengeIds: List<Int>): List<String> {
        val owned = (FileTable.ownerType eq FileOwner.CHALLENGE) and (FileTable.ownerId inList challengeIds)
        val keys = FileTable.select(FileTable.storageKey).where(owned).map { it[FileTable.storageKey] }
        FileTable.deleteWhere { owned }
        return keys
    }
}

/** What the schema annotations can't say about [challenge]'s scoring; returns it unchanged. */
private fun checkScoring(challenge: ChallengeRequest): ChallengeRequest {
    fun invalid(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, message)

    if (challenge.decayFun != DecayFunction.STATIC) {
        challenge.decayValue ?: invalid("Decay is required unless the value is static")
        val min = challenge.minValue ?: invalid("Minimum value is required unless the value is static")
        if (min > challenge.baseValue) invalid("Minimum value must be at most the value")
    }
    return challenge
}
