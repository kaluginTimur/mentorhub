package com.mentorhub.users;

import com.mentorhub.shared.CountedItems;
import java.util.Collection;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A student's role and status as their study changes them (ENR-18), for the module that enrolls. The changes are made
 * in the caller's transaction, with the caller's permission for the enrollment action and without
 * {@code USERS_MANAGE} (PERM-1), and are audited as an administrator's change of the same kind would be, with the
 * caller as the actor: the change of roles first, then the disabling or enabling. Roles the running version does not
 * know count as none (decision 0004).
 *
 * <p>The changes of one student are serialized by {@link #lockStudents}, the row lock that the administrators' changes
 * of a user take too. The caller takes it after the locks of its own module and before it reads what decides the
 * change. The end of an enrollment takes {@link #lockStudentsForEnd} instead.
 */
public interface StudentAccess {

    /**
     * Locks the users' rows until the end of the transaction, in the order of their ids so that two callers locking
     * overlapping sets never deadlock. Ids no user has are skipped.
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    void lockStudents(Collection<UUID> userIds);

    /**
     * Like {@link #lockStudents}, for the end of an enrollment: first locks the open invitations for the users' emails,
     * in the order of their ids, the lock order of accepting an invitation (the invitation, then the user), so that an
     * end and an acceptance take effect one after another (INV-23).
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    void lockStudentsForEnd(Collection<UUID> userIds);

    /**
     * An enrollment of the student has ended: the open invitation for the email of a student who has no linked
     * identity is revoked, audited with the actor (INV-23). The caller holds the locks of {@link #lockStudentsForEnd}.
     *
     * @param actorUserId {@code users.id} of who ended the enrollment
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    void closeInvitation(UUID actorUserId, UUID userId);

    /**
     * The student's study has ended and they have no active enrollment left: the student role is removed, and a user
     * who is then active and holds no known role is disabled with the reason of the end. The caller holds the user's
     * lock.
     *
     * @param actorUserId {@code users.id} of who ended the enrollment
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    void closeAccess(UUID actorUserId, UUID userId, StudyEnd end);

    /**
     * The student is returned or enrolled: the student role is given to a user who lacks it, and a user disabled with
     * the reason of a study's end is enabled, the reason and comment cleared. A user disabled for another reason stays
     * disabled. The caller holds the user's lock.
     *
     * @param actorUserId {@code users.id} of who returned or enrolled the student
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    void openAccess(UUID actorUserId, UUID userId);

    /**
     * Whether the user's roles and status let them be a former student: they hold no known role other than the student
     * role, and are active or disabled with the reason of a study's end. Whether they have an ended enrollment and no
     * active one is the enrolling module's to know; {@code false} for an id no user has.
     */
    boolean qualifiesAsFormerStudent(UUID userId);

    /**
     * A page of the users who may be enrolled (ENR-3): the active users with the student role, and the users among
     * {@code formerStudentIds} who {@link #qualifiesAsFormerStudent qualify as former students}; except the excluded
     * ids. Sorted as {@link UserDirectory} says.
     *
     * @param text a trimmed, non-blank substring of the email, first or last name, matched literally and ignoring case;
     *     {@code null} for no search
     * @param formerStudentIds the users with an ended enrollment and no active one; bounded by the number of users
     * @param excludedUserIds the users with an active enrollment; bounded by the number of users
     * @param page zero-based
     */
    CountedItems<DirectoryUser> findEnrollmentCandidates(
            @Nullable String text,
            Collection<UUID> formerStudentIds,
            Collection<UUID> excludedUserIds,
            int page,
            int size);
}
