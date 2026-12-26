package com.mentorhub.audit;

import com.mentorhub.shared.CountedItems;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes and reads the history of one subject type as typed changes, whose components are the details of the entries.
 * The subject's module creates its trail with the actions it owns, and checks the access to the subject itself
 * (decision 0005).
 *
 * @param <C> the module's type of a change
 */
public final class AuditTrail<C> {

    private static final Logger log = LoggerFactory.getLogger(AuditTrail.class);
    private static final TypeReference<Map<String, @Nullable Object>> DETAILS = new TypeReference<>() {};

    private final AuditLog auditLog;
    private final JsonMapper jsonMapper;
    private final String subjectType;
    private final Map<String, Class<? extends C>> detailsTypes;
    private final Set<String> reportedUnknownActions = ConcurrentHashMap.newKeySet();

    /** @param detailsTypes the type of the details of each action, by the action's name */
    public AuditTrail(
            AuditLog auditLog,
            JsonMapper jsonMapper,
            String subjectType,
            Map<String, Class<? extends C>> detailsTypes) {
        this.auditLog = auditLog;
        this.jsonMapper = jsonMapper;
        this.subjectType = subjectType;
        this.detailsTypes = Map.copyOf(detailsTypes);
    }

    /**
     * Records a change in the caller's transaction, as {@link AuditLog#record} does.
     *
     * @param actorUserId {@code null} for a change made by the system
     */
    public void record(@Nullable UUID actorUserId, UUID subjectId, String action, C change) {
        auditLog.record(
                new AuditEntry(actorUserId, action, subjectType, subjectId, jsonMapper.convertValue(change, DETAILS)));
    }

    /**
     * A page of the subject's entries, newest first. Entries with an unknown action (one warning per action) or with
     * details that cannot be read (a warning each) are left out of {@code items} but counted in {@code totalItems}, so
     * a page can hold fewer items than its size.
     */
    public CountedItems<RecordedChange<C>> find(UUID subjectId, int page, int size) {
        CountedItems<RecordedAuditEntry> entries = auditLog.findBySubject(subjectType, subjectId, page, size);
        List<RecordedChange<C>> items = entries.items().stream()
                .map(this::read)
                .filter(Objects::nonNull)
                .toList();
        return new CountedItems<>(items, entries.totalItems());
    }

    private @Nullable RecordedChange<C> read(RecordedAuditEntry entry) {
        Class<? extends C> detailsType = detailsTypes.get(entry.action());
        if (detailsType == null) {
            if (reportedUnknownActions.add(entry.action())) {
                log.warn("Skipping audit action '{}' unknown to this version of the application", entry.action());
            }
            return null;
        }
        try {
            C change = jsonMapper.convertValue(entry.details(), detailsType);
            return new RecordedChange<>(entry.id(), entry.occurredAt(), entry.actorUserId(), change);
        } catch (IllegalArgumentException | JacksonException exception) {
            log.warn(
                    "Skipping audit entry {}: its details do not match action {}",
                    entry.id(),
                    entry.action(),
                    exception);
            return null;
        }
    }
}
