package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.enrollments.internal.persistence.EnrollmentRepository;
import com.mentorhub.tracks.TrackEnrollmentHistory;
import com.mentorhub.users.FirstSignIns;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a student's first sign-in in the history of the track of their active enrollment, if they have one (ENR-6),
 * in the acceptance's transaction. Takes no lock of its own: the acceptance holds the student's row lock, which
 * enrolling, ending and returning take too before they change the student's enrollments (ENR-18.5), so the active
 * enrollment read here stays so until the commit.
 */
@Service
class FirstSignInRecorder implements FirstSignIns {

    private final EnrollmentRepository enrollments;
    private final TrackEnrollmentHistory trackHistory;

    FirstSignInRecorder(EnrollmentRepository enrollments, TrackEnrollmentHistory trackHistory) {
        this.enrollments = enrollments;
        this.trackHistory = trackHistory;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void signedInFirst(UUID userId) {
        enrollments.findByStudent(userId).stream()
                .filter(enrollment -> enrollment.status() == EnrollmentStatus.ACTIVE)
                .findFirst()
                .ifPresent(enrollment -> trackHistory.recordStudentSignedIn(enrollment.trackId(), userId));
    }
}
