package com.ctfp.service

import com.ctfp.config.enum.UserRole
import com.ctfp.domain.dao.ChallengeDAO
import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.SubmissionTable
import com.ctfp.domain.model.UserTable
import com.ctfp.dto.DecayFunction
import com.ctfp.dto.ScoreboardEntry
import com.ctfp.dto.Settings
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.select
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.time.Instant

/**
 * Ranks players by points: each solved challenge is worth its current value, which decays with the number of players
 * who solved it, for everyone who solved it (dynamic scoring), never below its minimum. Hidden, banned and admin
 * accounts aren't ranked and don't count as solvers.
 */
class ScoreboardService(
    private val settings: () -> Settings = { Settings() },
) {
    /** The ranking; frozen at the settings' `freezeAt` unless [live] (for admins). */
    suspend fun get(live: Boolean = false): List<ScoreboardEntry> = compute(settings().freezeAt.takeUnless { live })

    private suspend fun compute(frozenAt: Instant?): List<ScoreboardEntry> =
        withTransaction {
            val players =
                UserTable
                    .select(UserTable.id, UserTable.username, UserTable.country)
                    .where { rankedPlayers() }
                    .associate { it[UserTable.id].value to (it[UserTable.username] to it[UserTable.country]) }

            // One correct submission per player and challenge (later guesses are refused once solved).
            val solves =
                SubmissionTable
                    .select(SubmissionTable.userId, SubmissionTable.challengeId, SubmissionTable.submittedAt)
                    .where {
                        (SubmissionTable.isCorrect eq true) and
                            (frozenAt?.let { SubmissionTable.submittedAt lessEq it } ?: Op.TRUE)
                    }.map {
                        Solve(
                            it[SubmissionTable.userId].value,
                            it[SubmissionTable.challengeId].value,
                            it[SubmissionTable.submittedAt],
                        )
                    }.filter { it.userId in players }

            val solversPerChallenge = solves.groupingBy { it.challengeId }.eachCount()
            val values =
                ChallengeDAO
                    .forIds(solversPerChallenge.keys.toList())
                    .associate { it.id.value to it.value(solversPerChallenge.getValue(it.id.value)) }

            val byPlayer = solves.groupBy { it.userId }
            players
                .map { (id, info) ->
                    val mine = byPlayer[id].orEmpty()
                    ScoreboardEntry(
                        userId = id,
                        username = info.first,
                        country = info.second,
                        solves = mine.size,
                        points = mine.sumOf { values.getValue(it.challengeId) },
                        lastSolveAt = mine.maxOfOrNull { it.at },
                    )
                }.sortedWith(
                    compareByDescending<ScoreboardEntry> { it.points }
                        .thenBy(nullsLast()) { it.lastSolveAt }
                        .thenBy { it.username.lowercase() },
                )
        }

    private data class Solve(
        val userId: Int,
        val challengeId: Int,
        val at: Instant,
    )

    companion object {
        /** Accounts that are ranked and count as solvers: not hidden, banned or admin. */
        fun rankedPlayers(): Op<Boolean> =
            (UserTable.isHidden eq false) and (UserTable.isBanned eq false) and (UserTable.role neq UserRole.ADMIN)

        /**
         * The challenge's value once [solvers] players have solved it. The first solver gets the full value; `decayValue`
         * scales how fast it drops: per solve (linear), by the log of the solves, or by their square (parabolic).
         */
        fun ChallengeDAO.value(solvers: Int): Int {
            val decay = decayValue ?: 0
            val after = (solvers - 1).coerceAtLeast(0).toDouble()
            val decayed =
                when (DecayFunction.valueOf(decayFun.uppercase())) {
                    DecayFunction.STATIC -> return baseValue
                    DecayFunction.LINEAR -> baseValue - decay * after
                    DecayFunction.LOGARITHMIC -> baseValue - decay * ln(1 + after)
                    DecayFunction.PARABOLIC -> baseValue - decay * after * after
                }
            return decayed.roundToInt().coerceAtLeast(minValue ?: 0).coerceAtMost(baseValue)
        }
    }
}
