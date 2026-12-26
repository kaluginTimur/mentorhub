package com.mentorhub.tracks.internal.persistence;

import com.mentorhub.audit.AuditLog;
import com.mentorhub.audit.AuditTrail;
import com.mentorhub.audit.RecordedChange;
import com.mentorhub.shared.CountedItems;
import com.mentorhub.tracks.internal.domain.TrackAuditAction;
import com.mentorhub.tracks.internal.domain.TrackChange;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The audit entries about tracks (subject type {@link TrackAuditAction#SUBJECT_TYPE}). */
@Component
public class TrackAuditTrail {

    private final AuditTrail<TrackChange> trail;

    TrackAuditTrail(AuditLog auditLog, JsonMapper jsonMapper) {
        this.trail = new AuditTrail<>(
                auditLog,
                jsonMapper,
                TrackAuditAction.SUBJECT_TYPE,
                Arrays.stream(TrackAuditAction.values())
                        .collect(Collectors.toUnmodifiableMap(TrackAuditAction::name, TrackAuditAction::detailsType)));
    }

    /** Records a change of a track, in the caller's transaction. */
    public void record(UUID actorUserId, UUID trackId, TrackChange change) {
        trail.record(actorUserId, trackId, change.action().name(), change);
    }

    /** A page of the track's entries, as {@link AuditTrail#find} reads them. */
    public CountedItems<RecordedChange<TrackChange>> find(UUID trackId, int page, int size) {
        return trail.find(trackId, page, size);
    }
}
