package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.tracks.TrackSummary;
import com.mentorhub.users.UserContact;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One of the caller's own enrollments.
 *
 * @param endDate {@code null} for an active enrollment
 * @param outcome {@code null} for an active enrollment
 * @param coordinators the coordinators of the track who are active and hold the coordinator role, sorted by name
 * @param mentors the mentors of the enrollment who are active and hold the mentor role, sorted by name
 */
public record OwnEnrollment(
        UUID id,
        TrackSummary track,
        LocalDate startDate,
        EnrollmentStatus status,
        @Nullable LocalDate endDate,
        @Nullable EnrollmentOutcome outcome,
        List<UserContact> coordinators,
        List<UserContact> mentors) {

    public OwnEnrollment {
        coordinators = List.copyOf(coordinators);
        mentors = List.copyOf(mentors);
    }
}
