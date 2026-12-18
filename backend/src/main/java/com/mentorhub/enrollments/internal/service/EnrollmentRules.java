package com.mentorhub.enrollments.internal.service;

import com.mentorhub.tracks.TrackDirectory;
import com.mentorhub.users.CurrentUser;
import com.mentorhub.users.Permission;
import com.mentorhub.web.ConflictException;
import com.mentorhub.web.Problems;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;

/** The checks the enrollments and the cohorts of a track share. */
final class EnrollmentRules {

    static final int MAX_QUERY_LENGTH = 100;

    private EnrollmentRules() {}

    /** The controller admits only callers with one of the two permissions (ENR-1). */
    static void checkRelation(TrackDirectory tracks, CurrentUser caller, UUID trackId) {
        if (!caller.has(Permission.ENROLLMENTS_MANAGE) && !tracks.isCoordinator(trackId, caller.id())) {
            throw new AccessDeniedException("Not a coordinator of the track");
        }
    }

    /** Whether the caller may enroll on the track (ENR-1), by the permission and the relation alone. */
    static boolean mayEnroll(TrackDirectory tracks, CurrentUser caller, UUID trackId) {
        return caller.has(Permission.ENROLLMENTS_MANAGE)
                || (caller.has(Permission.ENROLLMENTS_MANAGE_COORDINATED)
                        && tracks.isCoordinator(trackId, caller.id()));
    }

    static ConflictException trackArchived(String detail) {
        return new ConflictException(Problems.TRACK_ARCHIVED, detail);
    }
}
