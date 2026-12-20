package com.mentorhub.enrollments.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.api.model.CorrectedEnrolledStudent;
import org.springframework.boot.jackson.JacksonMixin;

/** Leaves the link, its expiry and {@code invitationReused} out when no invitation took the place of the old one. */
@JacksonMixin(CorrectedEnrolledStudent.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
abstract class CorrectedEnrolledStudentJsonMixin {}
