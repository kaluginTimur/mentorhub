package com.mentorhub.users.internal.persistence;

import com.mentorhub.audit.AuditLog;
import com.mentorhub.audit.AuditTrail;
import com.mentorhub.audit.RecordedChange;
import com.mentorhub.shared.CountedItems;
import com.mentorhub.users.internal.domain.UserAuditAction;
import com.mentorhub.users.internal.domain.UserChange;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The audit entries about users (subject type {@link UserAuditAction#SUBJECT_TYPE}). */
@Component
public class UserAuditTrail {

    private final AuditTrail<UserChange> trail;

    UserAuditTrail(AuditLog auditLog, JsonMapper jsonMapper) {
        this.trail = new AuditTrail<>(
                auditLog,
                jsonMapper,
                UserAuditAction.SUBJECT_TYPE,
                Arrays.stream(UserAuditAction.values())
                        .collect(Collectors.toUnmodifiableMap(UserAuditAction::name, UserAuditAction::detailsType)));
    }

    /**
     * Records a change of a user, in the caller's transaction.
     *
     * @param actorUserId {@code null} for a change made by the system
     */
    public void record(@Nullable UUID actorUserId, UUID userId, UserChange change) {
        trail.record(actorUserId, userId, change.action().name(), change);
    }

    /** A page of the user's entries, as {@link AuditTrail#find} reads them. */
    public CountedItems<RecordedChange<UserChange>> find(UUID userId, int page, int size) {
        return trail.find(userId, page, size);
    }
}
