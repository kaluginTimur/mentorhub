package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.domain.EnrollmentSort;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The request for the enrollments of a track (ENR-4); {@code null} filters do not filter, the others narrow together.
 *
 * @param text searched in the student's email, first and last name after trimming; blank means no search
 * @param mentorId the enrollments the user leads (ENR-15)
 * @param cohortId the enrollments in the cohort; a cohort of another track, or an id no cohort has, gives an empty page
 */
public record TrackEnrollmentQuery(
        @Nullable String text,
        @Nullable EnrollmentStatus status,
        @Nullable UUID mentorId,
        @Nullable UUID cohortId,
        EnrollmentSort sort,
        boolean descending,
        int page,
        int size) {}
