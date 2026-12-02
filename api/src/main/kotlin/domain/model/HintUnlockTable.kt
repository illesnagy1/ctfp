package com.ctfp.domain.model

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.IntIdTable
import org.jetbrains.exposed.v1.datetime.CurrentTimestamp
import org.jetbrains.exposed.v1.datetime.timestamp

object HintUnlockTable : IntIdTable() {
    val hintId = reference("hint_id", HintTable, onDelete = ReferenceOption.CASCADE)
    val userId = reference("user_id", UserTable)
    val teamId = reference("team_id", TeamTable).nullable()
    val unlockedAt = timestamp("unlocked_at").defaultExpression(CurrentTimestamp)

    init {
        uniqueIndex(hintId, userId)
        uniqueIndex(hintId, teamId)
        // The unique indexes lead with the hint, so they can't find a user's unlocks.
        index("idx_hintunlock_user", false, userId)
    }
}
