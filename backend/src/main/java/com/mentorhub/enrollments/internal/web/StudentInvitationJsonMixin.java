package com.mentorhub.enrollments.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.api.model.StudentInvitation;
import org.springframework.boot.jackson.JacksonMixin;

/** Leaves the expiry and the latest email out of the JSON where they do not apply; the DTO has no nullable property. */
@JacksonMixin(StudentInvitation.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
abstract class StudentInvitationJsonMixin {}
