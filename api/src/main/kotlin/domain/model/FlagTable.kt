package com.ctfp.domain.model

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.IntIdTable
import org.jetbrains.exposed.v1.datetime.CurrentTimestamp
import org.jetbrains.exposed.v1.datetime.timestamp

object FlagTable : IntIdTable() {
    val challengeId = reference("challenge_id", ChallengeTable, onDelete = ReferenceOption.CASCADE)
    val pattern = varchar("pattern", 255)
    val isCaseSensitive = bool("is_case_sensitive")
    val isRegex = bool("is_regex").default(false)
    val sortOrder = integer("sort_order").default(1)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    init {
        // Per challenge: two challenges may accept the same answer. Also serves lookups by challenge.
        uniqueIndex("uq_flag_challenge_pattern", challengeId, pattern)
    }
}
