package com.mentorhub.enrollments.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.api.model.EnrolledStudent;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.jackson.JacksonMixin;

/** Leaves the last name out when the student has none; the required {@code firstName} is still sent as {@code null}. */
@JacksonMixin(EnrolledStudent.class)
abstract class EnrolledStudentJsonMixin {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    abstract @Nullable String getLastName();
}
