package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.persistence.EnrollmentRepository;
import com.mentorhub.shared.CountedItems;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.StudentAccess;
import com.mentorhub.users.StudyEnd;
import java.util.Collection;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * The one place that applies ENR-18 for the end of an enrollment, the end of a cohort, a return and an enrollment: the
 * student's access follows their study.
 *
 * <p>Lock order, the same on every path so that none deadlocks: the track's lock first, then the students' rows
 * ({@link #lock}, in the order of their ids); an end locks the open invitations for the students' emails before their
 * rows ({@link #lockForEnd}), as accepting an invitation does (INV-23). The students' locks order the ends, returns
 * and enrollments of one student on different tracks (ENR-18.5): whether a student has an active enrollment left is
 * read only under them.
 */
@Component
class StudyAccess {

    private final StudentAccess students;
    private final EnrollmentRepository enrollments;

    StudyAccess(StudentAccess students, EnrollmentRepository enrollments) {
        this.students = students;
        this.enrollments = enrollments;
    }

    /** Locks the students until the end of the transaction. The caller holds the track's lock. */
    void lock(Collection<UUID> studentIds) {
        students.lockStudents(studentIds);
    }

    /**
     * Locks the open invitations for the students' emails, then the students, until the end of the transaction, for
     * an end ({@link #ended}). The caller holds the track's lock.
     */
    void lockForEnd(Collection<UUID> studentIds) {
        students.lockStudentsForEnd(studentIds);
    }

    /**
     * Whether the user is a former student, who may be enrolled again: an ended enrollment and no active one, and the
     * roles and status {@link StudentAccess#qualifiesAsFormerStudent} asks for. The caller holds the user's lock.
     */
    boolean isFormerStudent(UUID userId) {
        return enrollments.isFormerStudent(userId) && students.qualifiesAsFormerStudent(userId);
    }

    /**
     * A page of the users who may be enrolled (ENR-3): the active users with the student role and no active enrollment,
     * and the former students.
     */
    CountedItems<DirectoryUser> candidates(@Nullable String text, int page, int size) {
        return students.findEnrollmentCandidates(
                text, enrollments.findFormerStudentIds(), enrollments.findActiveStudentIds(), page, size);
    }

    /**
     * After the end of the student's enrollment, closes their access when they have no active enrollment left, and
     * revokes the invitation of a student who has not signed in (INV-23). The caller holds the locks of
     * {@link #lockForEnd}.
     */
    void ended(UUID actorUserId, UUID studentId, EnrollmentOutcome outcome) {
        students.closeInvitation(actorUserId, studentId);
        if (!enrollments.existActiveOfStudent(studentId)) {
            students.closeAccess(actorUserId, studentId, studyEnd(outcome));
        }
    }

    /** After the student was returned or enrolled, gives their access back. The caller holds the student's lock. */
    void started(UUID actorUserId, UUID studentId) {
        students.openAccess(actorUserId, studentId);
    }

    private static StudyEnd studyEnd(EnrollmentOutcome outcome) {
        return switch (outcome) {
            case GRADUATED -> StudyEnd.GRADUATED;
            case EXPELLED -> StudyEnd.EXPELLED;
            case WITHDRAWN -> StudyEnd.LEFT_PROGRAM;
        };
    }
}
