package com.ctfp.domain.model

import org.jetbrains.exposed.v1.core.dao.id.IntIdTable
import org.jetbrains.exposed.v1.datetime.CurrentTimestamp
import org.jetbrains.exposed.v1.datetime.timestamp

object MagicLinkTable : IntIdTable() {
    val userId = reference("user_id", UserTable)

    /** Not used yet. Store the SHA-256 of the link's token, never the token, as PasswordResetService does. */
    val token = varchar("token", 255).uniqueIndex()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val expiresAt = timestamp("expires_at")
    val usedAt = timestamp("used_at").nullable()
}
