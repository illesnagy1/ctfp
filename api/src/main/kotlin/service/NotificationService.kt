package com.ctfp.service

import com.ctfp.domain.dao.NotificationDAO
import com.ctfp.domain.model.NotificationTable
import com.ctfp.dto.NotificationRequest
import com.ctfp.dto.NotificationResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto

class NotificationService :
    DefaultService<Int, NotificationDAO, NotificationRequest, NotificationResponse>(
        dao = NotificationDAO,
        table = NotificationTable,
        apply = NotificationDAO::apply,
        toDto = NotificationDAO::toDto,
    )
