package jpfdantas.contactpoints.email.internal

import jakarta.validation.Valid
import jpfdantas.contactpoints.common.ActorContextResolver
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import jpfdantas.contactpoints.email.CreateEmailInput
import jpfdantas.contactpoints.email.EmailOutput
import jpfdantas.contactpoints.email.EmailService
import jpfdantas.contactpoints.email.ListEmailsInput
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/contact-points/emails")
class EmailController(
    private val emailService: EmailService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createEmail(
        @Valid @RequestBody request: CreateEmailRequest,
    ): GoogleDataResponse<EmailResponse> {
        val result =
            emailService.createEmail(
                CreateEmailInput(
                    personId = request.personId,
                    emailAddress = request.emailAddress,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result.toResponse())
    }

    @GetMapping
    fun listEmails(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<EmailResponse> =
        GooglePageResponse.from(
            emailService
                .listByPerson(
                    ListEmailsInput(
                        personId = personId,
                        pageable = pageable,
                    ),
                ).map { it.toResponse() },
        )

    private fun EmailOutput.toResponse(): EmailResponse =
        EmailResponse(
            id = id,
            personId = personId,
            emailAddress = emailAddress,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
