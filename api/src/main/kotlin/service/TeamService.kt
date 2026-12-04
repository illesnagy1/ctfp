package com.ctfp.service

import com.ctfp.domain.dao.TeamDAO
import com.ctfp.domain.model.TeamTable
import com.ctfp.dto.TeamRequest
import com.ctfp.dto.TeamResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto

class TeamService :
    DefaultService<Int, TeamDAO, TeamRequest, TeamResponse>(
        dao = TeamDAO,
        table = TeamTable,
        apply = TeamDAO::apply,
        toDto = TeamDAO::toDto,
    )
