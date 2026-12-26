package com.mentorhub.audit;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A stored entry with its details read as a change of the subject's module; {@code actorUserId} is {@code null} for a
 * change made by the system.
 */
public record RecordedChange<C>(
        UUID id, Instant occurredAt, @Nullable UUID actorUserId, C change) {}
