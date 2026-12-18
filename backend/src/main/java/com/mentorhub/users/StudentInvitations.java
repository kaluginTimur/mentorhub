package com.mentorhub.users;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * New students and their invitations, for the module that enrolls (ENR-19, INV-22): the caller has checked who may enroll on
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

    /** The link of a pending invitation, with the email it is for. */
    record StudentLink(URI link, String email, Instant expiresAt) {}

    /**
     * A student's new link.
     *
     * @param invitationCreated whether no invitation was open, so a new one was created
     */
    record ReissuedLink(URI link, String email, Instant expiresAt, boolean invitationCreated) {}
}
