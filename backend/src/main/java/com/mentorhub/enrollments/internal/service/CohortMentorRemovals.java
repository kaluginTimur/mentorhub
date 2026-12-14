package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.persistence.CohortRepository;
import com.mentorhub.enrollments.internal.persistence.StoredCohort;
import com.mentorhub.tracks.TrackDirectory;
import com.mentorhub.tracks.TrackEnrollmentHistory;
import com.mentorhub.tracks.TrackSummary;
import com.mentorhub.users.CurrentUser;
import com.mentorhub.users.HistoryCohort;
import com.mentorhub.users.HistoryTrack;
import com.mentorhub.users.UserEnrollmentHistory;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Removals of the mentors of a cohort, shared by the cohorts and the enrollments. The callers hold the track's lock
 * ({@link TrackDirectory#lockForEnrollment}), which the removal of a mentor from the track takes too, so a cohort with an
 * active enrollment never keeps a mentor from outside its track (COH-9.7).
 */
@Component
class CohortMentorRemovals {

    private final CohortRepository cohorts;
    private final TrackDirectory tracks;
    private final TrackEnrollmentHistory trackHistory;
    private final UserEnrollmentHistory userHistory;

    CohortMentorRemovals(
            CohortRepository cohorts,
            TrackDirectory tracks,
            TrackEnrollmentHistory trackHistory,
            UserEnrollmentHistory userHistory) {
        this.cohorts = cohorts;
        this.tracks = tracks;
        this.trackHistory = trackHistory;
        this.userHistory = userHistory;
    }

    /**
     * Removes from the cohort, which has just got an active enrollment, its mentors who are no longer mentors of the
     * track, each removal recorded (COH-9). Only a finished cohort can have such mentors (ENR-13.11), so for any other
     * this changes nothing.
     */
    void removeFromOutsideTrack(CurrentUser caller, TrackSummary track, StoredCohort cohort) {
        Set<UUID> current = cohorts.mentorIds(List.of(cohort.id())).getOrDefault(cohort.id(), Set.of());
        if (current.isEmpty()) {
            return;
        }
        Set<UUID> ofTrack = tracks.mentorIds(track.id());
        HistoryCohort named = new HistoryCohort(cohort.id(), cohort.name());
        for (UUID mentorId : current) {
            if (!ofTrack.contains(mentorId) && cohorts.deleteMentor(cohort.id(), mentorId)) {
                recordRemoved(caller, track, named, mentorId);
            }
        }
    }

    /** Records the removal of the mentor from the cohort in the track's and the mentor's history (COH-7). */
    void recordRemoved(CurrentUser caller, TrackSummary track, HistoryCohort cohort, UUID mentorId) {
        trackHistory.recordCohortMentorRemoved(caller.id(), track.id(), cohort, mentorId);
        userHistory.recordCohortMentorRemoved(
                caller.id(), mentorId, cohort, new HistoryTrack(track.id(), track.code(), track.name()));
    }
}
