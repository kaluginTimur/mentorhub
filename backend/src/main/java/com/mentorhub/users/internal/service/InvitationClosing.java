package com.mentorhub.users.internal.service;

import com.mentorhub.users.internal.persistence.InvitationAuditTrail;
import com.mentorhub.users.internal.persistence.InvitationRepository;
import com.mentorhub.users.internal.persistence.UserRepository;
import java.util.Collection;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Revokes the open invitation of a user who has not signed in when an enrollment of theirs ends or they are disabled
 * (INV-23), as an administrator's revocation is stored and audited (INV-6).
 *
 * <p>Lock order, the one acceptance takes (the invitation row, then the user row): {@link #lockOpen} before the users'
 * rows, {@link #close} under them. An invitation committed between the two, by an administrator (INV-2) or, for a
 * disabling, by a new link for the student (INV-22), is locked only in {@link #close}, after the user's row. Accepting
 * that new invitation in the same instant, holding its row and waiting for the user's, would deadlock; left unhandled
 * as practically unreachable, since its link exists only once the response that created it is out.
 */
@Component
class InvitationClosing {

    private final UserRepository users;
    private final InvitationRepository invitations;
    private final InvitationAuditTrail auditTrail;

    InvitationClosing(UserRepository users, InvitationRepository invitations, InvitationAuditTrail auditTrail) {
        this.users = users;
        this.invitations = invitations;
        this.auditTrail = auditTrail;
    }

    /** Locks the open invitations for the users' emails. Called before the users' rows are locked. */
    void lockOpen(Collection<UUID> userIds) {
        invitations.lockOpenOfUsers(userIds);
    }

    /**
     * Revokes the open invitation for the user's email, unless the user has a linked identity. The caller holds the
     * user's row lock, taken after {@link #lockOpen}.
     *
     * @param actorUserId {@code users.id} of who ended the enrollment or disabled the user
     */
    void close(UUID actorUserId, UUID userId) {
        if (users.hasIdentity(userId)) {
            return;
        }
        users.findUser(userId)
                .flatMap(user -> invitations.lockOpenByEmail(user.email()))
                .ifPresent(open -> {
                    invitations.markRevoked(open.id(), actorUserId);
                    auditTrail.revoked(actorUserId, open.id());
                });
    }
}
