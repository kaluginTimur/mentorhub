package com.mentorhub.users.internal.invitation;

import com.mentorhub.mail.MailDelivery;
import com.mentorhub.users.internal.domain.InvitationEmailReason;
import com.mentorhub.users.internal.persistence.InvitationAuditTrail;
import com.mentorhub.users.internal.persistence.InvitationEmailRepository;
import com.mentorhub.web.ConflictException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Email requests of invitations: stored, audited and published as {@link InvitationEmailRequested} in the caller's
 * transaction; {@link InvitationEmailSender} sends them after the commit. The caller holds the invitation's row lock,
 * so no other request can queue an email for it in between.
 */
@Component
class InvitationEmailRequests {

    private final InvitationEmailRepository emails;
    private final InvitationAuditTrail auditTrail;
    private final MailDelivery mail;
    private final ApplicationEventPublisher events;

    InvitationEmailRequests(
            InvitationEmailRepository emails,
            InvitationAuditTrail auditTrail,
            MailDelivery mail,
            ApplicationEventPublisher events) {
        this.emails = emails;
        this.auditTrail = auditTrail;
        this.mail = mail;
        this.events = events;
    }

    /** @throws ConflictException {@link InvitationProblems#EMAIL_UNAVAILABLE} without a mail server */
    void requireEnabled() {
        if (!mail.isEnabled()) {
            throw new ConflictException(InvitationProblems.EMAIL_UNAVAILABLE, "Sending email is not available.");
        }
    }

    boolean isQueued(UUID invitationId) {
        return emails.findQueued(invitationId).isPresent();
    }

    /** Stores, audits and publishes a request; the invitation has no queued request. */
    void request(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        UUID requestId = emails.insertQueued(invitationId, reason, callerId);
        auditTrail.emailRequested(callerId, invitationId, reason);
        events.publishEvent(new InvitationEmailRequested(requestId));
    }

    /**
     * Requests an email unless one is still queued; that one builds its link when it is sent, so it carries the
     * current link.
     */
    void requestUnlessQueued(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        // Checking first keeps the unique index on queued requests from aborting the transaction.
        if (!isQueued(invitationId)) {
            request(invitationId, reason, callerId);
        }
    }
}
