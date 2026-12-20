package com.mentorhub.users;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * New students and their invitations, for the module that enrolls (ENR-19, ENR-20, INV-22): the caller has checked who may enroll on
 * the track, so neither {@code USERS_INVITE} nor {@code USERS_MANAGE} is needed (PERM-1). Changes are made in the
 * caller's transaction and audited with the caller as the actor; an email is sent after the commit.
 *
 * <p>Lock order, after the caller's own locks: the open invitation for the email, then the user's row, the order that
 * accepting an invitation takes too.
 */
public interface StudentInvitations {

    /**
     * Checks a new student's profile and email by the rules of a profile (USR-8) and of an invitation's email (INV-2),
     * the first name required; every violation is reported at once.
     *
     * @throws com.mentorhub.web.ValidationException for {@code firstName}, {@code lastName} and {@code email}
     */
    NewStudent validate(@Nullable String firstName, @Nullable String lastName, @Nullable String email);

    /**
     * Creates an active user with the student's profile, the student role and no linked identity, audited as
     * {@code USER_CREATED}, and gives them an invitation with the student role: an open invitation for the email that
     * grants no other role is used and its expiry restarted, its link unchanged; otherwise a new one is created by the
     * actor. With {@code sendEmail} an email with the link is requested, unless that invitation's latest email is still
     * queued.
     *
     * @param actorUserId {@code users.id} of who enrolls the student
     * @throws com.mentorhub.web.ConflictException {@code user-exists} when a user in any status has the email,
     *     {@code invitation-exists} when an open invitation for it grants another role, {@code email-unavailable} with
     *     {@code sendEmail} and no mail server, in this order; none has extension members
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    InvitedStudent create(UUID actorUserId, NewStudent student, boolean sendEmail);

    /**
     * The current link of the pending invitation for the email of a student who has not signed in (INV-22), whoever
     * created it. Reads only, takes no lock and is not audited.
     *
     * @param studentId {@code users.id} of the student of an active enrollment
     * @throws com.mentorhub.web.ConflictException {@code student-signed-in}, {@code student-not-eligible},
     *     {@code invitation-exists} when the open invitation grants another role, then {@code invitation-expired} or
     *     {@code invitation-closed} when none is open, in this order; none has extension members
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    StudentLink link(UUID studentId);

    /**
     * Gives a student who has not signed in a new link (INV-22): the open invitation for their email gets a new token
     * and its expiry restarts, audited as {@code INVITATION_LINK_REISSUED}; when none is open, a new one with the
     * student role is created by the actor. With {@code sendEmail} an email with the link is requested, unless that
     * invitation's latest email is still queued.
     *
     * @param studentId {@code users.id} of the student of an active enrollment, whose track the caller has locked
     * @throws com.mentorhub.web.ConflictException {@code student-signed-in}, {@code student-not-eligible},
     *     {@code invitation-exists} when the open invitation grants another role, {@code email-unavailable} with
     *     {@code sendEmail} and no mail server, in this order; none has extension members
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    ReissuedLink reissue(UUID actorUserId, UUID studentId, boolean sendEmail);

    /**
     * Corrects the names and the email of a student who has not signed in (ENR-20), all or nothing. Changed names are
     * audited as {@code USER_PROFILE_UPDATED}, a changed email, capital letters included, as
     * {@code USER_EMAIL_CHANGED}; nothing is written when nothing changes. When the email changes other than in
     * capital letters and an invitation for the old email is open, it is revoked by the actor and an invitation for the
     * new email takes its place: an open one that grants no other role is used and its expiry restarted, its link
     * unchanged; otherwise a new one is created by the actor. With {@code sendEmail} an email with its link is then
     * requested, unless that invitation's latest email is still queued.
     *
     * <p>Locks the open invitations for the old and the new email, in the order of their lower-case emails, then the
     * student's row. The caller holds the lock that serializes the changes of the student's active enrollment, so the
     * email read before these locks is the one locked by.
     *
     * @param studentId {@code users.id} of the student of an active enrollment
     * @param corrected as {@link #validate} returns it
     * @return the invitation that took the place of the old one; empty when none did
     * @throws com.mentorhub.web.ConflictException {@code student-signed-in}, {@code student-not-eligible} when the
     *     student is disabled, lacks the student role or holds another known role, {@code invitation-exists} when the
     *     open invitation for the student's email grants another role, {@code user-exists} when another user has the
     *     new email, {@code invitation-exists} when an open invitation for it grants another role,
     *     {@code email-unavailable} with {@code sendEmail} and no mail server, in this order; none has extension
     *     members
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    Optional<CorrectedLink> correct(UUID actorUserId, UUID studentId, NewStudent corrected, boolean sendEmail);

    /**
     * The invitation of each of the students who have no linked identity (ENR-4): the open invitation for their email,
     * whoever created it and whatever roles it grants, with its latest email, or that none is open. Students with a
     * linked identity, and ids no user has, are left out. Read for all of them at once; reads only and takes no lock.
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException without an active transaction
     */
    Map<UUID, StudentInvitation> invitationsOf(Collection<UUID> studentIds);

    /**
     * A new student's profile and email, as {@link #validate} returns them.
     *
     * @param email trimmed, compared ignoring case
     */
    record NewStudent(String firstName, @Nullable String lastName, String email) {

        public NewStudent {
            Objects.requireNonNull(firstName, "firstName");
            Objects.requireNonNull(email, "email");
        }
    }

    /**
     * The new student and the link of their invitation.
     *
     * @param invitationReused whether an open invitation for the email was used instead of a new one
     */
    record InvitedStudent(UUID userId, URI link, Instant expiresAt, boolean invitationReused) {}

    /**
     * The invitation of a student who has not signed in.
     *
     * @param expiresAt {@code null} when none is open
     * @param lastEmail the latest email requested for the open invitation; {@code null} when none is open or no email
     *     was requested
     */
    record StudentInvitation(
            StudentInvitationStatus status,
            @Nullable Instant expiresAt,
            @Nullable InvitationEmail lastEmail) {}

    enum StudentInvitationStatus {
        PENDING,
        EXPIRED,
        /** No invitation for the student's email is open. */
        NONE
    }

    /**
     * The latest email of an invitation (IEM-9); never the failure reason.
     *
     * @param requestedBy {@code users.id} of who requested it
     * @param requestedByName their name as it is now: first and last name joined by a space, or the email when both
     *     are missing
     * @param finishedAt {@code null} while {@link InvitationEmailStatus#QUEUED}
     */
    record InvitationEmail(
            InvitationEmailStatus status,
            Instant requestedAt,
            UUID requestedBy,
            String requestedByName,
            @Nullable Instant finishedAt) {}

    enum InvitationEmailStatus {
        QUEUED,
        SENT,
        FAILED,
        SKIPPED
    }

    /**
     * The link of the invitation that took the place of a corrected student's old one.
     *
     * @param invitationReused whether an open invitation for the new email was used instead of a new one
     */
    record CorrectedLink(URI link, Instant expiresAt, boolean invitationReused) {}

    /** The link of a pending invitation, with the email it is for. */
    record StudentLink(URI link, String email, Instant expiresAt) {}

    /**
     * A student's new link.
     *
     * @param invitationCreated whether no invitation was open, so a new one was created
     */
    record ReissuedLink(URI link, String email, Instant expiresAt, boolean invitationCreated) {}
}
