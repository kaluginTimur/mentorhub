package com.mentorhub.tracks.internal.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An audited change to a track; its components are the details of the audit entry (AUD-7). */
public sealed interface TrackChange {

    TrackAuditAction action();

    record Created(String code, String name) implements TrackChange {
        public Created {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(name, "name");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_CREATED;
        }
    }

    /** One entry per changed field. */
    record Updated(List<FieldChange> changes) implements TrackChange {
        public Updated {
            changes = List.copyOf(changes);
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_UPDATED;
        }
    }

    record FieldChange(TrackField field, String oldValue, String newValue) {
        public FieldChange {
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(oldValue, "oldValue");
            Objects.requireNonNull(newValue, "newValue");
        }
    }

    /** No details. */
    record Archived() implements TrackChange {
        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ARCHIVED;
        }
    }

    /** No details. */
    record Restored() implements TrackChange {
        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_RESTORED;
        }
    }

    /** @param userId {@code users.id} of the named user */
    record CoordinatorAdded(UUID userId) implements TrackChange {
        public CoordinatorAdded {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COORDINATOR_ADDED;
        }
    }

    /** @param userId {@code users.id} of the removed user */
    record CoordinatorRemoved(UUID userId) implements TrackChange {
        public CoordinatorRemoved {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COORDINATOR_REMOVED;
        }
    }

    /** @param userId {@code users.id} of the named mentor */
    record MentorAdded(UUID userId) implements TrackChange {
        public MentorAdded {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_MENTOR_ADDED;
        }
    }

    /** @param userId {@code users.id} of the removed mentor */
    record MentorRemoved(UUID userId) implements TrackChange {
        public MentorRemoved {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_MENTOR_REMOVED;
        }
    }

    /**
     * @param userId {@code users.id} of the enrolled student
     * @param cohort the cohort the student was enrolled into; {@code null} for none, and in entries written before
     *     cohorts
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record StudentEnrolled(
            UUID userId, LocalDate startDate, @Nullable CohortRef cohort) implements TrackChange {
        public StudentEnrolled {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(startDate, "startDate");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_STUDENT_ENROLLED;
        }
    }

    /**
     * @param userId {@code users.id} of the student of the enrollment
     * @param outcome the name of the contract's {@code EnrollmentOutcome}
     * @param mentorIds {@code users.id} of the mentors of the enrollment and of its cohort at the end; empty in entries
     *     written before the end named them
     */
    record EnrollmentEnded(UUID userId, LocalDate endDate, String outcome, List<UUID> mentorIds)
            implements TrackChange {
        public EnrollmentEnded {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(endDate, "endDate");
            Objects.requireNonNull(outcome, "outcome");
            // Read from details written before the end named its mentors, the list is missing.
            mentorIds = mentorIds == null ? List.of() : List.copyOf(mentorIds);
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ENROLLMENT_ENDED;
        }
    }

    /** @param userId {@code users.id} of the student of the enrollment */
    record EnrollmentReturned(UUID userId) implements TrackChange {
        public EnrollmentReturned {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ENROLLMENT_RETURNED;
        }
    }

    /**
     * @param userId {@code users.id} of the student of the enrollment
     * @param mentorId {@code users.id} of the mentor
     */
    record EnrollmentMentorAssigned(UUID userId, UUID mentorId) implements TrackChange {
        public EnrollmentMentorAssigned {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(mentorId, "mentorId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ENROLLMENT_MENTOR_ASSIGNED;
        }
    }

    /**
     * @param userId {@code users.id} of the student of the enrollment
     * @param mentorId {@code users.id} of the mentor
     */
    record EnrollmentMentorRemoved(UUID userId, UUID mentorId) implements TrackChange {
        public EnrollmentMentorRemoved {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(mentorId, "mentorId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ENROLLMENT_MENTOR_REMOVED;
        }
    }

    /** A cohort of the track as an entry names it: its id, and its name at the moment of the change. */
    record CohortRef(UUID id, String name) {
        public CohortRef {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
        }
    }

    record CohortCreated(CohortRef cohort, LocalDate startDate) implements TrackChange {
        public CohortCreated {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(startDate, "startDate");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COHORT_CREATED;
        }
    }

    record CohortDeleted(CohortRef cohort, LocalDate startDate) implements TrackChange {
        public CohortDeleted {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(startDate, "startDate");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COHORT_DELETED;
        }
    }

    /**
     * @param userId {@code users.id} of the student of the enrollment
     * @param from the cohort the enrollment left; {@code null} for none
     * @param to the cohort the enrollment joined; {@code null} for none
     */
    record EnrollmentCohortChanged(
            UUID userId, @Nullable CohortRef from, @Nullable CohortRef to) implements TrackChange {
        public EnrollmentCohortChanged {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_ENROLLMENT_COHORT_CHANGED;
        }
    }

    /** @param mentorId {@code users.id} of the mentor assigned to the cohort */
    record CohortMentorAssigned(CohortRef cohort, UUID mentorId) implements TrackChange {
        public CohortMentorAssigned {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(mentorId, "mentorId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COHORT_MENTOR_ASSIGNED;
        }
    }

    /** @param mentorId {@code users.id} of the mentor removed from the cohort, or removed with its deletion */
    record CohortMentorRemoved(CohortRef cohort, UUID mentorId) implements TrackChange {
        public CohortMentorRemoved {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(mentorId, "mentorId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_COHORT_MENTOR_REMOVED;
        }
    }

    /** @param userId {@code users.id} of the student whose first sign-in identity was linked */
    record StudentSignedIn(UUID userId) implements TrackChange {
        public StudentSignedIn {
            Objects.requireNonNull(userId, "userId");
        }

        @Override
        public TrackAuditAction action() {
            return TrackAuditAction.TRACK_STUDENT_SIGNED_IN;
        }
    }
}
