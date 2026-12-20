package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.StudentInvitations.StudentInvitation;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An enrollment as the enrollments of its track show it, with the student, the cohort and the mentors as they are now.
 *
 * @param endDate {@code null} for an active enrollment
 * @param outcome {@code null} for an active enrollment
 * @param cohort {@code null} for none
 * @param mentors every mentor who leads it, of the enrollment or of its cohort, each once, in any status and with any
 *     roles, sorted by name, then email, then id
 * @param invitation the invitation of the student of an active enrollment who has not signed in, for a caller who may
 *     enroll on the track (ENR-4); {@code null} otherwise
 */
public record TrackEnrollmentItem(
        UUID id,
        DirectoryUser student,
        LocalDate startDate,
        EnrollmentStatus status,
        @Nullable LocalDate endDate,
        @Nullable EnrollmentOutcome outcome,
        @Nullable NamedCohort cohort,
        List<LeadingMentor> mentors,
        @Nullable StudentInvitation invitation) {

    public TrackEnrollmentItem {
        mentors = List.copyOf(mentors);
    }

    /** Without an invitation. */
    public TrackEnrollmentItem(
            UUID id,
            DirectoryUser student,
            LocalDate startDate,
            EnrollmentStatus status,
            @Nullable LocalDate endDate,
            @Nullable EnrollmentOutcome outcome,
            @Nullable NamedCohort cohort,
            List<LeadingMentor> mentors) {
        this(id, student, startDate, status, endDate, outcome, cohort, mentors, null);
    }
}
