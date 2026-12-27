package com.mentorhub.enrollments.internal.web;

import com.mentorhub.api.model.Cohort;
import com.mentorhub.api.model.CohortCandidate;
import com.mentorhub.api.model.CohortCandidatePage;
import com.mentorhub.api.model.CohortMentor;
import com.mentorhub.api.model.CohortReference;
import com.mentorhub.api.model.CorrectedEnrolledStudent;
import com.mentorhub.api.model.EnrolledStudent;
import com.mentorhub.api.model.EnrollmentCandidate;
import com.mentorhub.api.model.EnrollmentCandidatePage;
import com.mentorhub.api.model.EnrollmentContact;
import com.mentorhub.api.model.EnrollmentInvitationLink;
import com.mentorhub.api.model.EnrollmentMentor;
import com.mentorhub.api.model.EnrollmentOutcome;
import com.mentorhub.api.model.EnrollmentSort;
import com.mentorhub.api.model.EnrollmentStatus;
import com.mentorhub.api.model.HistoryActor;
import com.mentorhub.api.model.InvitationEmail;
import com.mentorhub.api.model.InvitationEmailStatus;
import com.mentorhub.api.model.InvitationLink;
import com.mentorhub.api.model.MentorAssignmentCandidate;
import com.mentorhub.api.model.MentorAssignmentCandidatePage;
import com.mentorhub.api.model.MentoredEnrollment;
import com.mentorhub.api.model.MentoredEnrollmentPage;
import com.mentorhub.api.model.MyEnrollment;
import com.mentorhub.api.model.MyEnrollmentList;
import com.mentorhub.api.model.NewStudentEnrollment;
import com.mentorhub.api.model.SortDirection;
import com.mentorhub.api.model.StudentInvitation;
import com.mentorhub.api.model.StudentInvitationStatus;
import com.mentorhub.api.model.TrackEnrollment;
import com.mentorhub.api.model.TrackEnrollmentPage;
import com.mentorhub.api.model.TrackReference;
import com.mentorhub.enrollments.internal.service.CohortCandidateItem;
import com.mentorhub.enrollments.internal.service.CohortItem;
import com.mentorhub.enrollments.internal.service.CorrectedStudentItem;
import com.mentorhub.enrollments.internal.service.MentorCandidateItem;
import com.mentorhub.enrollments.internal.service.MentoredEnrollmentItem;
import com.mentorhub.enrollments.internal.service.NamedCohort;
import com.mentorhub.enrollments.internal.service.NewStudentEnrollmentItem;
import com.mentorhub.enrollments.internal.service.OwnEnrollment;
import com.mentorhub.enrollments.internal.service.TrackEnrollmentItem;
import com.mentorhub.enrollments.internal.service.TrackEnrollmentQuery;
import com.mentorhub.shared.ResultPage;
import com.mentorhub.tracks.TrackSummary;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.Role;
import com.mentorhub.users.StudentInvitations;
import com.mentorhub.users.StudentInvitations.CorrectedLink;
import com.mentorhub.users.StudentInvitations.ReissuedLink;
import com.mentorhub.users.StudentInvitations.StudentLink;
import com.mentorhub.users.UserContact;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Maps the {@code enrollments} and cohorts service types to the generated contract types; enums map by constant name. */
final class EnrollmentsMapper {

    private EnrollmentsMapper() {}

    static TrackEnrollmentQuery trackEnrollmentQuery(
            @Nullable String q,
            @Nullable EnrollmentStatus status,
            @Nullable UUID mentor,
            @Nullable UUID cohortId,
            EnrollmentSort sort,
            SortDirection direction,
            int page,
            int size) {
        return new TrackEnrollmentQuery(
                q,
                status == null
                        ? null
                        : com.mentorhub.enrollments.internal.domain.EnrollmentStatus.valueOf(status.name()),
                mentor,
                cohortId,
                com.mentorhub.enrollments.internal.domain.EnrollmentSort.valueOf(sort.name()),
                direction == SortDirection.DESC,
                page,
                size);
    }

    static TrackEnrollmentPage trackEnrollmentPage(ResultPage<TrackEnrollmentItem> page) {
        return new TrackEnrollmentPage(
                page.items().stream().map(EnrollmentsMapper::trackEnrollment).toList(),
                page.page(),
                page.size(),
                page.totalItems());
    }

    static TrackEnrollment trackEnrollment(TrackEnrollmentItem item) {
        TrackEnrollment enrollment = new TrackEnrollment(
                item.id(),
                enrolledStudent(item.student()),
                item.startDate(),
                EnrollmentStatus.valueOf(item.status().name()),
                cohortReference(item.cohort()),
                item.mentors().stream()
                        .map(mentor -> new EnrollmentMentor(
                                mentor.user().id(),
                                mentor.user().name(),
                                mentor.user().email(),
                                mentor.user().disabled(),
                                mentor.user().roles().contains(Role.MENTOR),
                                mentor.throughCohort()))
                        .toList());
        enrollment.setEndDate(item.endDate());
        enrollment.setOutcome(outcome(item.outcome()));
        enrollment.setInvitation(studentInvitation(item.invitation()));
        return enrollment;
    }

    private static @Nullable StudentInvitation studentInvitation(StudentInvitations.@Nullable StudentInvitation item) {
        if (item == null) {
            return null;
        }
        StudentInvitation invitation = new StudentInvitation(
                StudentInvitationStatus.valueOf(item.status().name()));
        invitation.setExpiresAt(dateTime(item.expiresAt()));
        StudentInvitations.InvitationEmail email = item.lastEmail();
        if (email != null) {
            InvitationEmail lastEmail = new InvitationEmail(
                    InvitationEmailStatus.valueOf(email.status().name()),
                    email.requestedAt().atOffset(ZoneOffset.UTC),
                    new HistoryActor(email.requestedBy(), email.requestedByName()));
            lastEmail.setFinishedAt(dateTime(email.finishedAt()));
            invitation.setLastEmail(lastEmail);
        }
        return invitation;
    }

    private static @Nullable OffsetDateTime dateTime(@Nullable Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    static NewStudentEnrollment newStudentEnrollment(NewStudentEnrollmentItem item) {
        return new NewStudentEnrollment(
                trackEnrollment(item.enrollment()),
                item.link(),
                item.expiresAt().atOffset(ZoneOffset.UTC),
                item.invitationReused());
    }

    static InvitationLink invitationLink(StudentLink link) {
        return new InvitationLink(link.link(), link.email(), link.expiresAt().atOffset(ZoneOffset.UTC));
    }

    static EnrollmentInvitationLink enrollmentInvitationLink(ReissuedLink link) {
        return new EnrollmentInvitationLink(
                link.link(), link.email(), link.expiresAt().atOffset(ZoneOffset.UTC), link.invitationCreated());
    }

    static MentorAssignmentCandidatePage mentorCandidatePage(ResultPage<MentorCandidateItem> page) {
        return new MentorAssignmentCandidatePage(
                page.items().stream()
                        .map(item -> new MentorAssignmentCandidate(
                                item.user().id(),
                                item.user().name(),
                                item.user().email(),
                                item.students(),
                                item.cohorts()))
                        .toList(),
                page.page(),
                page.size(),
                page.totalItems());
    }

    static EnrollmentCandidatePage candidatePage(ResultPage<DirectoryUser> page) {
        return new EnrollmentCandidatePage(
                page.items().stream()
                        .map(user -> new EnrollmentCandidate(
                                user.id(),
                                user.name(),
                                user.email(),
                                user.disabled(),
                                user.roles().contains(Role.STUDENT)))
                        .toList(),
                page.page(),
                page.size(),
                page.totalItems());
    }

    static MyEnrollmentList myEnrollments(List<OwnEnrollment> enrollments) {
        return new MyEnrollmentList(enrollments.stream()
                .map(enrollment -> {
                    MyEnrollment mine = new MyEnrollment(
                            enrollment.id(),
                            trackReference(enrollment.track()),
                            enrollment.startDate(),
                            EnrollmentStatus.valueOf(enrollment.status().name()),
                            contacts(enrollment.coordinators()),
                            contacts(enrollment.mentors()));
                    mine.setEndDate(enrollment.endDate());
                    mine.setOutcome(outcome(enrollment.outcome()));
                    return mine;
                })
                .toList());
    }

    static MentoredEnrollmentPage mentoredEnrollmentPage(ResultPage<MentoredEnrollmentItem> page) {
        return new MentoredEnrollmentPage(
                page.items().stream()
                        .map(item -> new MentoredEnrollment(
                                item.id(),
                                enrolledStudent(item.student()),
                                trackReference(item.track()),
                                item.startDate(),
                                EnrollmentStatus.valueOf(item.status().name()),
                                cohortReference(item.cohort()),
                                item.throughCohort()))
                        .toList(),
                page.page(),
                page.size(),
                page.totalItems());
    }

    static Cohort cohort(CohortItem item) {
        return new Cohort(
                item.id(),
                item.name(),
                item.startDate(),
                item.enrollmentCount(),
                item.endedEnrollmentCount(),
                item.mentors().stream()
                        .map(mentor -> new CohortMentor(
                                mentor.id(),
                                mentor.name(),
                                mentor.email(),
                                mentor.disabled(),
                                mentor.roles().contains(Role.MENTOR)))
                        .toList());
    }

    static CohortCandidatePage cohortCandidatePage(ResultPage<CohortCandidateItem> page) {
        return new CohortCandidatePage(
                page.items().stream()
                        .map(item -> new CohortCandidate(
                                item.enrollmentId(), enrolledStudent(item.student()), cohortReference(item.cohort())))
                        .toList(),
                page.page(),
                page.size(),
                page.totalItems());
    }

    private static @Nullable EnrollmentOutcome outcome(
            com.mentorhub.enrollments.internal.domain.@Nullable EnrollmentOutcome outcome) {
        return outcome == null ? null : EnrollmentOutcome.valueOf(outcome.name());
    }

    private static @Nullable CohortReference cohortReference(@Nullable NamedCohort cohort) {
        return cohort == null ? null : new CohortReference(cohort.id(), cohort.name());
    }

    private static EnrolledStudent enrolledStudent(DirectoryUser student) {
        EnrolledStudent dto = new EnrolledStudent(
                student.id(),
                student.name(),
                student.firstName(),
                student.email(),
                student.disabled(),
                student.roles().contains(Role.STUDENT),
                student.signedIn());
        dto.setLastName(student.lastName());
        return dto;
    }

    static CorrectedEnrolledStudent correctedEnrolledStudent(CorrectedStudentItem item) {
        CorrectedEnrolledStudent dto = new CorrectedEnrolledStudent(trackEnrollment(item.enrollment()));
        CorrectedLink link = item.link();
        if (link != null) {
            dto.setLink(link.link());
            dto.setExpiresAt(link.expiresAt().atOffset(ZoneOffset.UTC));
            dto.setInvitationReused(link.invitationReused());
        }
        return dto;
    }

    private static TrackReference trackReference(TrackSummary track) {
        return new TrackReference(track.id(), track.code(), track.name());
    }

    private static List<EnrollmentContact> contacts(List<UserContact> contacts) {
        return contacts.stream()
                .map(contact -> new EnrollmentContact(contact.name(), contact.email(), contact.phone()))
                .toList();
    }
}
