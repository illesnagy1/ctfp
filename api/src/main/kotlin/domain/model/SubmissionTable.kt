package com.ctfp.domain.model

import com.ctfp.dto.Limits
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.IntIdTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.datetime.CurrentTimestamp
import org.jetbrains.exposed.v1.datetime.timestamp

object SubmissionTable : IntIdTable() {
    val userId = reference("user_id", UserTable)
    val teamId = optReference("team_id", TeamTable)
    val challengeId = reference("challenge_id", ChallengeTable, onDelete = ReferenceOption.CASCADE)
    val flagId = optReference("flag_id", FlagTable, onDelete = ReferenceOption.SET_NULL)

    /** What was submitted, trimmed; kept for wrong guesses too, so admins can review them. */
    val submittedFlag = text("submitted_flag")

    /** Its own column: [flagId] goes null when the matched flag is deleted, but the solve still counts. */
    val isCorrect = bool("is_correct")
    val submittedAt = timestamp("submitted_at").defaultExpression(CurrentTimestamp)

    val ipAddress = varchar("ip_address", Limits.IP_ADDRESS_MAX).nullable()
    val userAgent = varchar("user_agent", Limits.USER_AGENT_MAX).nullable()

    init {
        index("idx_submissions_user_challenge", false, userId, challengeId)
        // Solve counts and the scoreboard group by challenge; deleting a challenge cascades through it.
        index("idx_submission_challenge", false, challengeId)
        index("idx_submission_team", false, teamId)
        // Backstop for the row lock in SubmissionService.submit: one solve per player and challenge. H2 skips partial
        // indexes, so this only exists on Postgres.
        uniqueIndex("uq_submissions_user_challenge_solved", userId, challengeId) { isCorrect eq true }
    }
}
