package com.mentorhub.enrollments.internal.web;

import com.mentorhub.api.EnrollmentsApi;
import com.mentorhub.api.model.CorrectedEnrolledStudent;
import com.mentorhub.api.model.EnrolledStudentCorrection;
import com.mentorhub.api.model.EnrollmentCandidatePage;
import com.mentorhub.api.model.EnrollmentCreate;
import com.mentorhub.api.model.EnrollmentEnd;
import com.mentorhub.api.model.EnrollmentInvitationLink;
import com.mentorhub.api.model.EnrollmentSort;
import com.mentorhub.api.model.EnrollmentStatus;
import com.mentorhub.api.model.InvitationLink;
import com.mentorhub.api.model.InvitationLinkReissue;
import com.mentorhub.api.model.MentorAssignmentCandidatePage;
import com.mentorhub.api.model.MentoredEnrollmentPage;
import com.mentorhub.api.model.MyEnrollmentList;
import com.mentorhub.api.model.NewStudentCreate;
import com.mentorhub.api.model.NewStudentEnrollment;
import com.mentorhub.api.model.SortDirection;
import com.mentorhub.api.model.TrackEnrollment;
import com.mentorhub.api.model.TrackEnrollmentPage;
import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.service.EnrollmentService;
import com.mentorhub.users.NoPermissionRequired;
import com.mentorhub.users.Permission;
import com.mentorhub.users.RequirePermission;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RestController;

/**
 * The {@code Enrollments} tag. Parameter names equal the request parameter names, because method validation reports
 * violations by Java parameter name. Enrolling and the candidates admit both permissions; the service checks the
 * relation that {@code ENROLLMENTS_MANAGE_COORDINATED} needs; so do the mentors, the end and the return of an
 * enrollment.
 */
@RestController
class EnrollmentsController implements EnrollmentsApi {

    private final EnrollmentService enrollments;
    private final HttpServletResponse response;

    EnrollmentsController(EnrollmentService enrollments, HttpServletResponse response) {
        this.enrollments = enrollments;
        this.response = response;
    }

    /** The generated methods return DTOs, so the header of a response that carries a link is set here. */
    private void noStore() {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }

    @Override
    @RequirePermission(Permission.ENROLLMENTS_READ)
    public TrackEnrollmentPage listTrackEnrollments(
            UUID id,
            @Nullable String q,
            @Nullable EnrollmentStatus status,
            @Nullable UUID mentor,
            @Nullable UUID cohortId,
            EnrollmentSort sort,
            SortDirection direction,
            Integer page,
            Integer size) {
        return EnrollmentsMapper.trackEnrollmentPage(enrollments.listOfTrack(
                id, EnrollmentsMapper.trackEnrollmentQuery(q, status, mentor, cohortId, sort, direction, page, size)));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public TrackEnrollment enrollStudent(UUID id, EnrollmentCreate enrollmentCreate) {
        return EnrollmentsMapper.trackEnrollment(enrollments.enroll(
                id, enrollmentCreate.getStudentId(), enrollmentCreate.getStartDate(), enrollmentCreate.getCohortId()));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public NewStudentEnrollment enrollNewStudent(UUID id, NewStudentCreate newStudentCreate) {
        NewStudentEnrollment created = EnrollmentsMapper.newStudentEnrollment(enrollments.enrollNew(
                id,
                newStudentCreate.getFirstName(),
                newStudentCreate.getLastName(),
                newStudentCreate.getEmail(),
                newStudentCreate.getStartDate(),
                newStudentCreate.getCohortId(),
                Boolean.TRUE.equals(newStudentCreate.getSendEmail())));
        noStore();
        return created;
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public InvitationLink getEnrollmentInvitationLink(UUID id) {
        InvitationLink link = EnrollmentsMapper.invitationLink(enrollments.invitationLink(id));
        noStore();
        return link;
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public EnrollmentInvitationLink reissueEnrollmentInvitationLink(
            UUID id, @Nullable InvitationLinkReissue invitationLinkReissue) {
        EnrollmentInvitationLink link = EnrollmentsMapper.enrollmentInvitationLink(enrollments.reissueInvitationLink(
                id, invitationLinkReissue != null && Boolean.TRUE.equals(invitationLinkReissue.getSendEmail())));
        noStore();
        return link;
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public CorrectedEnrolledStudent correctEnrollmentStudent(
            UUID id, EnrolledStudentCorrection enrolledStudentCorrection) {
        CorrectedEnrolledStudent corrected = EnrollmentsMapper.correctedEnrolledStudent(enrollments.correctStudent(
                id,
                enrolledStudentCorrection.getFirstName(),
                enrolledStudentCorrection.getLastName(),
                enrolledStudentCorrection.getEmail(),
                Boolean.TRUE.equals(enrolledStudentCorrection.getSendEmail())));
        noStore();
        return corrected;
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public EnrollmentCandidatePage listEnrollmentCandidates(UUID id, @Nullable String q, Integer page, Integer size) {
        return EnrollmentsMapper.candidatePage(enrollments.candidates(id, q, page, size));
    }

    @Override
    @NoPermissionRequired
    public MyEnrollmentList listMyEnrollments() {
        return EnrollmentsMapper.myEnrollments(enrollments.mine());
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public MentorAssignmentCandidatePage listMentorCandidates(UUID id, @Nullable String q, Integer page, Integer size) {
        return EnrollmentsMapper.mentorCandidatePage(enrollments.mentorCandidates(id, q, page, size));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public TrackEnrollment assignEnrollmentMentor(UUID id, UUID userId) {
        return EnrollmentsMapper.trackEnrollment(enrollments.assignMentor(id, userId));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public TrackEnrollment removeEnrollmentMentor(UUID id, UUID userId) {
        return EnrollmentsMapper.trackEnrollment(enrollments.removeMentor(id, userId));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public TrackEnrollment endEnrollment(UUID id, EnrollmentEnd enrollmentEnd) {
        return EnrollmentsMapper.trackEnrollment(enrollments.end(
                id,
                enrollmentEnd.getEndDate(),
                EnrollmentOutcome.valueOf(enrollmentEnd.getOutcome().name())));
    }

    @Override
    @RequirePermission({Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED})
    public TrackEnrollment returnEnrollment(UUID id) {
        return EnrollmentsMapper.trackEnrollment(enrollments.returnToActive(id));
    }

    @Override
    @RequirePermission(Permission.ENROLLMENTS_READ_MENTORED)
    public MentoredEnrollmentPage listMyStudents(Integer page, Integer size) {
        return EnrollmentsMapper.mentoredEnrollmentPage(enrollments.mentored(page, size));
    }
}
