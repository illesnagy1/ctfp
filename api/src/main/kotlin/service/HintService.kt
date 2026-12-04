package com.ctfp.service

import com.ctfp.domain.dao.HintDAO
import com.ctfp.domain.db.withTransaction
import com.ctfp.domain.model.HintTable
import com.ctfp.dto.HintRequest
import com.ctfp.dto.HintResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq

class HintService :
    DefaultService<Int, HintDAO, HintRequest, HintResponse>(
        dao = HintDAO,
        table = HintTable,
        apply = HintDAO::apply,
        toDto = HintDAO::toDto,
    ) {
    suspend fun getAllForChallenge(challengeId: Int): List<HintResponse> =
        withTransaction {
            HintDAO
                .find { HintTable.challengeId eq challengeId }
                .orderBy(HintTable.id to SortOrder.ASC)
                .map { it.toDto() }
        }
}
