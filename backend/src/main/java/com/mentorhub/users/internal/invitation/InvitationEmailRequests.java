package com.mentorhub.users.internal.invitation;

import com.mentorhub.mail.MailDelivery;
import com.mentorhub.users.internal.domain.InvitationEmailReason;
import com.mentorhub.users.internal.persistence.InvitationAuditTrail;
import com.mentorhub.users.internal.persistence.InvitationEmailRepository;
import com.mentorhub.web.ConflictException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * Email requests of invitations: stored, audited and published as {@link InvitationEmailRequested} in the caller's
 * transaction; {@link InvitationEmailSender} sends them after the commit. The caller holds the invitation's row lock,
 * so no other request can queue an email for it in between.
 *
 * <p>Every request first checks that email is enabled. Callers request only after the invitation's own refusals
 * (IEM-5), and a refusal here rolls back the caller's whole change with its transaction.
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

    /**
     * Requests an email for an invitation that has no queued request.
     *
     * @throws ConflictException {@link InvitationProblems#EMAIL_UNAVAILABLE} without a mail server
     */
    void request(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        requireEnabled();
        store(invitationId, reason, callerId);
    }

    /**
     * Requests an email unless one is still queued; that one builds its link when it is sent, so it carries the
     * current link.
     *
     * @throws ConflictException {@link InvitationProblems#EMAIL_UNAVAILABLE} without a mail server, also when one is
     *     queued
     */
    void requestUnlessQueued(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        requireEnabled();
        // Checking first keeps the unique index on queued requests from aborting the transaction.
        if (!isQueued(invitationId)) {
            store(invitationId, reason, callerId);
        }
    }

    /**
     * Requests an email again (IEM-4), refused while one is still queued.
     *
     * @throws ConflictException {@link InvitationProblems#EMAIL_UNAVAILABLE} or {@link InvitationProblems#EMAIL_QUEUED},
     *     in this order (IEM-5)
     */
    void requestAgain(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        requireEnabled();
        if (isQueued(invitationId)) {
            throw emailQueued();
        }
        try {
            store(invitationId, reason, callerId);
        } catch (DuplicateKeyException e) {
            // Not expected while the invitation row is locked; the aborted transaction can only roll back.
            throw emailQueued();
        }
    }

    /** @throws ConflictException {@link InvitationProblems#EMAIL_UNAVAILABLE} without a mail server */
    void requireEnabled() {
        if (!mail.isEnabled()) {
            throw new ConflictException(InvitationProblems.EMAIL_UNAVAILABLE, "Sending email is not available.");
        }
    }

    private boolean isQueued(UUID invitationId) {
        return emails.findQueued(invitationId).isPresent();
    }

    private void store(UUID invitationId, InvitationEmailReason reason, UUID callerId) {
        UUID requestId = emails.insertQueued(invitationId, reason, callerId);
        auditTrail.emailRequested(callerId, invitationId, reason);
        events.publishEvent(new InvitationEmailRequested(requestId));
    }

    private static ConflictException emailQueued() {
        return new ConflictException(
                InvitationProblems.EMAIL_QUEUED, "An email for this invitation is already queued.");
    }
}
