package com.mentorhub.users.internal.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.users.HistoryTrack;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An audited change to a user; its components are the details of the audit entry (AUD-7).
 */
public sealed interface UserChange {

    UserAuditAction action();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Disabled(DisableReason reason, @Nullable String comment) implements UserChange {
        public Disabled {
            Objects.requireNonNull(reason, "reason");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_DISABLED;
        }
    }

    /** The reason and comment the user had been disabled with. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Enabled(DisableReason reason, @Nullable String comment) implements UserChange {
        public Enabled {
            Objects.requireNonNull(reason, "reason");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_ENABLED;
        }
    }

    /** Role names as stored; a reader keeps only the roles it knows. */
    record RolesChanged(List<String> rolesAdded, List<String> rolesRemoved) implements UserChange {
        public RolesChanged {
            rolesAdded = List.copyOf(rolesAdded);
            rolesRemoved = List.copyOf(rolesRemoved);
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_ROLES_CHANGED;
        }
    }

    record ProfileUpdated(List<FieldChange> changes) implements UserChange {
        public ProfileUpdated {
            changes = List.copyOf(changes);
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_PROFILE_UPDATED;
        }
    }

    record FieldChange(
            ProfileField field,
            @Nullable String oldValue,
            @Nullable String newValue) {
        public FieldChange {
            Objects.requireNonNull(field, "field");
        }
    }

    /** What the administrator bootstrap did. */
    record BootstrappedAdmin(boolean userCreated, boolean identityLinked, boolean enabled, boolean adminAdded)
            implements UserChange {
        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_BOOTSTRAPPED_ADMIN;
        }

        public boolean changedAnything() {
            return userCreated || identityLinked || enabled || adminAdded;
        }
    }

    /**
     * What accepting an invitation did. Role names as stored; a reader keeps only the roles
     * it knows.
     *
     * @param invitedBy {@code users.id} of the administrator who created the invitation
     * @param enabled the user was disabled and has been enabled
     */
    record InvitationAccepted(
            UUID invitationId,
            UUID invitedBy,
            boolean userCreated,
            boolean identityLinked,
            boolean enabled,
            List<String> rolesAdded,
            List<String> rolesRemoved)
            implements UserChange {
        public InvitationAccepted {
            Objects.requireNonNull(invitationId, "invitationId");
            Objects.requireNonNull(invitedBy, "invitedBy");
            rolesAdded = List.copyOf(rolesAdded);
            rolesRemoved = List.copyOf(rolesRemoved);
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_INVITATION_ACCEPTED;
        }
    }

    /**
     * The user was created as a new student (ENR-19), with the profile and the roles they were created with. Role names
     * as stored; a reader keeps only the roles it knows.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Created(String email, String firstName, @Nullable String lastName, List<String> roles)
            implements UserChange {
        public Created {
            Objects.requireNonNull(email, "email");
            Objects.requireNonNull(firstName, "firstName");
            roles = List.copyOf(roles);
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_CREATED;
        }
    }

    /** The user was named a coordinator of the track, given with its code and name at that moment. */
    record TrackCoordinatorAdded(HistoryTrack track) implements UserChange {
        public TrackCoordinatorAdded {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_TRACK_COORDINATOR_ADDED;
        }
    }

    /** The user was removed as a coordinator of the track, given with its code and name at that moment. */
    record TrackCoordinatorRemoved(HistoryTrack track) implements UserChange {
        public TrackCoordinatorRemoved {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_TRACK_COORDINATOR_REMOVED;
        }
    }

    /** The user was named a mentor of the track, given with its code and name at that moment. */
    record TrackMentorAdded(HistoryTrack track) implements UserChange {
        public TrackMentorAdded {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_TRACK_MENTOR_ADDED;
        }
    }

    /** The user was removed as a mentor of the track, given with its code and name at that moment. */
    record TrackMentorRemoved(HistoryTrack track) implements UserChange {
        public TrackMentorRemoved {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_TRACK_MENTOR_REMOVED;
        }
    }

    /**
     * The user was enrolled on the track, given with its code and name at that moment.
     *
     * @param cohort the cohort the user was enrolled into; {@code null} for none, and in entries written before cohorts
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Enrolled(
            HistoryTrack track,
            LocalDate startDate,
            @Nullable CohortRef cohort) implements UserChange {
        public Enrolled {
            Objects.requireNonNull(track, "track");
            Objects.requireNonNull(startDate, "startDate");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_ENROLLED;
        }
    }

    /**
     * The user's enrollment on the track, given with its code and name at that moment, was ended.
     *
     * @param outcome the name of the contract's {@code EnrollmentOutcome}
     * @param mentorIds {@code users.id} of the mentors of the enrollment and of its cohort at the end; empty in entries
     *     written before the end named them
     */
    record EnrollmentEnded(HistoryTrack track, LocalDate endDate, String outcome, List<UUID> mentorIds)
            implements UserChange {
        public EnrollmentEnded {
            Objects.requireNonNull(track, "track");
            Objects.requireNonNull(endDate, "endDate");
            Objects.requireNonNull(outcome, "outcome");
            // Read from details written before the end named its mentors, the list is missing.
            mentorIds = mentorIds == null ? List.of() : List.copyOf(mentorIds);
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_ENROLLMENT_ENDED;
        }
    }

    /** The user's ended enrollment on the track, given with its code and name at that moment, was returned. */
    record EnrollmentReturned(HistoryTrack track) implements UserChange {
        public EnrollmentReturned {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_ENROLLMENT_RETURNED;
        }
    }

    /**
     * A mentor was assigned to the user's enrollment on the track, given with its code and name at that moment.
     *
     * @param mentorId {@code users.id} of the mentor
     */
    record MentorAssigned(UUID mentorId, HistoryTrack track) implements UserChange {
        public MentorAssigned {
            Objects.requireNonNull(mentorId, "mentorId");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_MENTOR_ASSIGNED;
        }
    }

    /**
     * A mentor was removed from the user's enrollment on the track, given with its code and name at that moment.
     *
     * @param mentorId {@code users.id} of the mentor
     */
    record MentorRemoved(UUID mentorId, HistoryTrack track) implements UserChange {
        public MentorRemoved {
            Objects.requireNonNull(mentorId, "mentorId");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_MENTOR_REMOVED;
        }
    }

    /**
     * The user was assigned as a mentor of the student's enrollment on the track, given with its code and name at that
     * moment.
     *
     * @param studentId {@code users.id} of the student
     */
    record StudentAssigned(UUID studentId, HistoryTrack track) implements UserChange {
        public StudentAssigned {
            Objects.requireNonNull(studentId, "studentId");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_STUDENT_ASSIGNED;
        }
    }

    /**
     * The student's enrollment on the track, which the user led as a mentor of it or of its cohort, was ended; the
     * track and the cohort are given with their names at that moment.
     *
     * @param studentId {@code users.id} of the student
     * @param cohort the enrollment's cohort; {@code null} for none
     * @param outcome the name of the contract's {@code EnrollmentOutcome}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record StudentEnrollmentEnded(
            UUID studentId, HistoryTrack track, @Nullable CohortRef cohort, LocalDate endDate, String outcome)
            implements UserChange {
        public StudentEnrollmentEnded {
            Objects.requireNonNull(studentId, "studentId");
            Objects.requireNonNull(track, "track");
            Objects.requireNonNull(endDate, "endDate");
            Objects.requireNonNull(outcome, "outcome");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_STUDENT_ENROLLMENT_ENDED;
        }
    }

    /**
     * The user was removed as a mentor of the student's enrollment on the track, given with its code and name at that
     * moment.
     *
     * @param studentId {@code users.id} of the student
     */
    record StudentRemoved(UUID studentId, HistoryTrack track) implements UserChange {
        public StudentRemoved {
            Objects.requireNonNull(studentId, "studentId");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_STUDENT_REMOVED;
        }
    }

    /** A cohort as a user's history names it: its id, and its name at the moment of the change. */
    record CohortRef(UUID id, String name) {
        public CohortRef {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
        }
    }

    /**
     * The user's enrollment on the track, given with its code and name at that moment, was put into a cohort, moved
     * to another or taken out.
     *
     * @param from the cohort the enrollment left; {@code null} for none
     * @param to the cohort the enrollment joined; {@code null} for none
     */
    record CohortChanged(
            HistoryTrack track,
            @Nullable CohortRef from,
            @Nullable CohortRef to) implements UserChange {
        public CohortChanged {
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_COHORT_CHANGED;
        }
    }

    /** The user was assigned as a mentor of the cohort of the track, both given with their names at that moment. */
    record CohortMentorAssigned(CohortRef cohort, HistoryTrack track) implements UserChange {
        public CohortMentorAssigned {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_COHORT_MENTOR_ASSIGNED;
        }
    }

    /**
     * The user was removed as a mentor of the cohort of the track, or the cohort was deleted, both given with their
     * names at that moment.
     */
    record CohortMentorRemoved(CohortRef cohort, HistoryTrack track) implements UserChange {
        public CohortMentorRemoved {
            Objects.requireNonNull(cohort, "cohort");
            Objects.requireNonNull(track, "track");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_COHORT_MENTOR_REMOVED;
        }
    }

    /** The email of a student who had not signed in was corrected (ENR-20); both as stored. */
    record EmailChanged(String oldEmail, String newEmail) implements UserChange {
        public EmailChanged {
            Objects.requireNonNull(oldEmail, "oldEmail");
            Objects.requireNonNull(newEmail, "newEmail");
        }

        @Override
        public UserAuditAction action() {
            return UserAuditAction.USER_EMAIL_CHANGED;
        }
    }
}
