package com.ctfp.domain.model

object TeamTable : TimestampedTable() {
    val name = varchar("name", 64).uniqueIndex()
    val ownerId = reference("owner_id", UserTable)
    val country = varchar("country", 2).nullable()
    val website = varchar("website", 255).nullable()
    val isHidden = bool("is_hidden").default(false)
    val isBanned = bool("is_banned").default(false)
}
