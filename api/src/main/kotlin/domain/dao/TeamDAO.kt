package com.ctfp.domain.dao

import com.ctfp.domain.model.SubmissionTable
import com.ctfp.domain.model.TeamMemberTable
import com.ctfp.domain.model.TeamTable
import org.jetbrains.exposed.v1.core.dao.id.EntityID

class TeamDAO(
    id: EntityID<Int>,
) : TimestampedEntity(id, TeamTable) {
    companion object : TimestampedEntityClass<TeamDAO>(TeamTable)

    var name by TeamTable.name
    var owner by UserDAO referencedOn TeamTable.ownerId
    var country by TeamTable.country
    var website by TeamTable.website
    var isHidden by TeamTable.isHidden
    var isBanned by TeamTable.isBanned

    val members by UserDAO via TeamMemberTable
    val submissions by SubmissionDAO optionalReferrersOn SubmissionTable.teamId
}
