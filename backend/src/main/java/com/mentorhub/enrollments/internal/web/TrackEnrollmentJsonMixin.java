package com.mentorhub.enrollments.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.api.model.EnrollmentOutcome;
import com.mentorhub.api.model.StudentInvitation;
import com.mentorhub.api.model.TrackEnrollment;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.jackson.JacksonMixin;

/**
 * Leaves the end date and the outcome out of the JSON of an active enrollment, and the invitation out where it does
 * not apply. Per property, not per class: the required {@code cohort} must still be sent as {@code null} for an
 * enrollment in no cohort.
 */
@JacksonMixin(TrackEnrollment.class)
abstract class TrackEnrollmentJsonMixin {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    abstract @Nullable LocalDate getEndDate();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    abstract @Nullable EnrollmentOutcome getOutcome();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    abstract @Nullable StudentInvitation getInvitation();
}
