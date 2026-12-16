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
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Removals of the mentors of a cohort, shared by the cohorts and the enrollments. The callers hold the track's lock
 * ({@link TrackDirectory#lockForEnrollment}), which every change of the enrollments of a cohort, of its mentors and of
 * the mentors of the track takes too, so a cohort that finishes loses its mentors once, and a finished cohort never
 * gets one (COH-9.8, COH-9.9).
 */
@Component
class CohortMentorRemovals {

    private final CohortRepository cohorts;
    private final TrackEnrollmentHistory trackHistory;
    private final UserEnrollmentHistory userHistory;

    CohortMentorRemovals(
            CohortRepository cohorts, TrackEnrollmentHistory trackHistory, UserEnrollmentHistory userHistory) {
        this.cohorts = cohorts;
        this.trackHistory = trackHistory;
        this.userHistory = userHistory;
    }

    /**
     * Removes the mentors of the cohort when it has just finished, by the end, the taking out or the moving away of an
     * enrollment, each removal recorded (COH-9); a cohort that has not finished changes nothing.
     */
    void removeIfFinished(CurrentUser caller, TrackSummary track, StoredCohort cohort) {
        if (!cohorts.isFinished(cohort.id())) {
            return;
        }
        HistoryCohort named = new HistoryCohort(cohort.id(), cohort.name());
        for (UUID mentorId : cohorts.deleteMentors(cohort.id())) {
            recordRemoved(caller, track, named, mentorId);
        }
    }

    /** Records the removal of the mentor from the cohort in the track's and the mentor's history (COH-7). */
    void recordRemoved(CurrentUser caller, TrackSummary track, HistoryCohort cohort, UUID mentorId) {
        trackHistory.recordCohortMentorRemoved(caller.id(), track.id(), cohort, mentorId);
        userHistory.recordCohortMentorRemoved(
                caller.id(), mentorId, cohort, new HistoryTrack(track.id(), track.code(), track.name()));
    }
}
