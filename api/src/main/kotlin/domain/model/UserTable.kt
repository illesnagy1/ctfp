package com.ctfp.domain.model

import com.ctfp.config.enum.UserRole
import com.ctfp.dto.Limits

object UserTable : TimestampedTable() {
    val codeId = optReference("code_id", RegistrationCodeTable)
    val username = varchar("username", 64).uniqueIndex()
    val email = varchar("email", 255).uniqueIndex()
    val passwordHash = varchar("password_hash", 255)

    /** Goes up on a password change or reset; tokens carrying an older one are refused (see configureSecurity). */
    val tokenVersion = integer("token_version").default(0)
    val language = varchar("language", Limits.LANGUAGE_TAG_MAX).nullable()
    val country = varchar("country", 2).nullable()
    val website = varchar("website", 255).nullable()
    val role = enumeration("role", UserRole::class)
    val isVerified = bool("is_verified").default(false)
    val isHidden = bool("is_hidden").default(false)
    val isBanned = bool("is_banned").default(false)
    val totpSecret = varchar("totp_secret", 255).nullable()
    val totpEnabled = bool("totp_enabled").default(false)
    val soundEnabled = bool("sound_enabled").default(true)

    val visibilitySettings = text("visibility_settings").nullable()

    /** Goes up on every write to the account; its ETag, so a stale edit can be refused (If-Match, RFC 9110). */
    val version = integer("version").default(0)

    init {
        // Counting a registration code's uses.
        index("idx_user_code", false, codeId)
    }
}
