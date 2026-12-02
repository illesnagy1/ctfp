package com.ctfp.plugins

import com.ctfp.config.jwtConfig
import com.ctfp.config.mailConfig
import com.ctfp.config.settingsFileConfig
import com.ctfp.config.uploadsConfig
import com.ctfp.controller.adminUser
import com.ctfp.controller.auth
import com.ctfp.controller.challenge
import com.ctfp.controller.emailTemplate
import com.ctfp.controller.file
import com.ctfp.controller.flag
import com.ctfp.controller.hint
import com.ctfp.controller.notification
import com.ctfp.controller.page
import com.ctfp.controller.registrationCode
import com.ctfp.controller.scoreboard
import com.ctfp.controller.settings
import com.ctfp.controller.submission
import com.ctfp.controller.team
import com.ctfp.controller.user
import com.ctfp.service.AdminUserService
import com.ctfp.service.AuthService
import com.ctfp.service.ChallengeService
import com.ctfp.service.EmailTemplateService
import com.ctfp.service.FileService
import com.ctfp.service.FlagService
import com.ctfp.service.HintService
import com.ctfp.service.NotificationService
import com.ctfp.service.PageService
import com.ctfp.service.PasswordResetService
import com.ctfp.service.RegistrationCodeService
import com.ctfp.service.ScoreboardService
import com.ctfp.service.SettingsService
import com.ctfp.service.SubmissionService
import com.ctfp.service.TeamService
import com.ctfp.service.UserService
import com.ctfp.service.helper.PasswordHasher
import com.ctfp.service.helper.mailSender
import com.ctfp.storage.LocalFileStorage
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.http.content.file
import io.ktor.server.http.content.static
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.openapi.hide
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlin.io.path.Path

fun Application.configureRouting() {
    routing {
        val hasher = PasswordHasher()
        val userService = UserService(hasher)
        val uploads = environment.config.uploadsConfig()
        val storage = LocalFileStorage(Path(uploads.dir))
        val settingsService = SettingsService(Path(environment.config.settingsFileConfig().file))
        val challengeService = ChallengeService(storage, settingsService::getSettings)
        val submissionService = SubmissionService(challengeService)
        val mail = environment.config.mailConfig()
        val passwordResets = PasswordResetService(hasher, mailSender(mail), mail.publicUrl, this@configureRouting)
        val authService = AuthService(environment.config.jwtConfig(), hasher, settingsService)

        route("v1") {
            challenge(challengeService)
            auth(authService, passwordResets)
            emailTemplate(EmailTemplateService())
            file(FileService(storage, challengeService, uploads.maxBytes))
            flag(FlagService())
            hint(HintService())
            notification(NotificationService())
            page(PageService())
            registrationCode(RegistrationCodeService())
            settings(settingsService)
            submission(submissionService)
            scoreboard(ScoreboardService(settingsService::getSettings))
            team(TeamService())
            user(userService, submissionService, authService)
            adminUser(AdminUserService(hasher))
        }
    }
}
