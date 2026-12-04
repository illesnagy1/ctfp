package com.ctfp.service

import com.ctfp.domain.dao.RegistrationCodeDAO
import com.ctfp.domain.model.RegistrationCodeTable
import com.ctfp.dto.RegistrationCodeRequest
import com.ctfp.dto.RegistrationCodeResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto

class RegistrationCodeService :
    DefaultService<Int, RegistrationCodeDAO, RegistrationCodeRequest, RegistrationCodeResponse>(
        dao = RegistrationCodeDAO,
        table = RegistrationCodeTable,
        apply = RegistrationCodeDAO::apply,
        toDto = RegistrationCodeDAO::toDto,
    )
