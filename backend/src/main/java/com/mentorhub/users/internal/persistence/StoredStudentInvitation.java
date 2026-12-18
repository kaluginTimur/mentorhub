package com.mentorhub.users.internal.persistence;

import com.mentorhub.users.internal.domain.InvitationEmailStatus;
import com.mentorhub.users.internal.domain.InvitationStatus;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The open invitation for the email of a user without a linked identity, with its latest email.
 *
 * @param status {@link InvitationStatus#PENDING} or {@link InvitationStatus#EXPIRED}; {@code null} when none is open
 * @param expiresAt {@code null} when none is open
 * @param lastEmail {@code null} when none is open or no email was requested for it
 */
public record StoredStudentInvitation(
        UUID userId,
        @Nullable InvitationStatus status,
        @Nullable Instant expiresAt,
        @Nullable LatestEmail lastEmail) {

    /** @param finishedAt {@code null} while {@link InvitationEmailStatus#QUEUED} */
    public record LatestEmail(
            InvitationEmailStatus status,
            Instant requestedAt,
            UserName requestedBy,
            @Nullable Instant finishedAt) {}
}
