package com.mentorhub.enrollments.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestInvitations;
import com.mentorhub.users.internal.security.TestInvitations.Invitation;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The invitation of a student who has not signed in, in the enrollments of a track (ENR-4), through the real chain.
 * The students, their invitations and emails are set up in the database, as the enrollment of a new student leaves
 * them.
 */
@EndpointTest
class EnrollmentInvitationEndpointTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    StudentInvitationApi api;
    TestUsers users;
    TestTracks tracks;
    TestEnrollments enrollments;
    TestInvitations invitations;
    UUID admin;
    UUID clara;
    UUID track;

    @BeforeEach
    void setUp() {
        api = new StudentInvitationApi(mvc, issuer);
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        invitations = new TestInvitations(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clara = coordinator("clara@x.test", "clara");
        track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
    }

    @Test
    @DisplayName("ENR-4.6 Whoever may enroll on the track sees the invitation of a student who has not signed in")
    void whoeverMayEnrollOnTheTrackSeesTheInvitationOfAStudentWhoHasNotSignedIn() {
        UUID first = student("first@x.test");
        UUID second = student("second@x.test");
        UUID third = student("third@x.test");
        UUID signedIn = student("in@x.test");
        users.link(signedIn, "in");
        UUID ended = student("ended@x.test");
        UUID forFirst = enrollments.enroll(first, track, admin, START);
        UUID forSecond = enrollments.enroll(second, track, admin, START);
        UUID forThird = enrollments.enroll(third, track, admin, START);
        UUID forSignedIn = enrollments.enroll(signedIn, track, admin, START);
        UUID forEnded = enrollments.enroll(ended, track, admin, START);
        enrollments.end(forEnded, LocalDate.of(2026, 9, 20), "WITHDRAWN", admin);
        Invitation pending = invitations.create("first@x.test", admin, Role.STUDENT);
        email(pending, clara, "FAILED");
        invitations.expire(
                invitations.create("second@x.test", admin, Role.STUDENT).id());
        invitations.revoke(
                invitations.create("third@x.test", admin, Role.STUDENT).id(), admin);
        invitations.create("ended@x.test", admin, Role.STUDENT);

        MvcTestResult list = list("clara");

        assertThat(list).hasStatusOk();
        is(list, item(forFirst) + ".student.signedIn", false);
        String invitation = item(forFirst) + ".invitation";
        is(list, invitation + ".status", "PENDING");
        present(list, invitation + ".expiresAt");
        is(list, invitation + ".lastEmail.status", "FAILED");
        is(list, invitation + ".lastEmail.requestedBy.id", clara.toString());
        is(list, invitation + ".lastEmail.requestedBy.name", "Clara Coordinator");
        present(list, invitation + ".lastEmail.requestedAt");
        present(list, invitation + ".lastEmail.finishedAt");
        is(list, item(forSecond) + ".invitation.status", "EXPIRED");
        present(list, item(forSecond) + ".invitation.expiresAt");
        absent(list, item(forSecond) + ".invitation.lastEmail");
        is(list, item(forThird) + ".invitation.status", "NONE");
        absent(list, item(forThird) + ".invitation.expiresAt");
        absent(list, item(forThird) + ".invitation.lastEmail");
        absent(list, item(forSignedIn) + ".invitation");
        is(list, item(forEnded) + ".status", "ENDED");
        absent(list, item(forEnded) + ".invitation");

        users.link(first, "first");
        MvcTestResult after = list("clara");

        assertThat(after).hasStatusOk();
        is(after, item(forFirst) + ".student.signedIn", true);
        absent(after, item(forFirst) + ".invitation");
    }

    @Test
    @DisplayName("ENR-4.7 Callers who may not enroll on the track see no invitation")
    void callersWhoMayNotEnrollOnTheTrackSeeNoInvitation() {
        UUID elsewhere = coordinator("cora@x.test", "cora");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), elsewhere);
        // Keeps the coordinator role, but has been removed from the track.
        UUID rita = coordinator("rita@x.test", "rita");
        tracks.addCoordinator(track, rita);
        jdbc.sql("delete from track_coordinators where track_id = :track and user_id = :user")
                .param("track", track)
                .param("user", rita)
                .update();
        UUID mentor = users.create("mia@x.test", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mia");
        UUID student = student("nina@x.test");
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.addMentor(enrollment, mentor, admin);
        invitations.create("nina@x.test", admin, Role.STUDENT);
        String marked = "$.items[?(@.student.signedIn == false)].student.id";

        MvcTestResult byAdmin = list("admin");
        MvcTestResult byClara = list("clara");

        for (String caller : List.of("cora", "rita")) {
            MvcTestResult result = list(caller);
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath(marked).asArray().containsExactly(student.toString());
            absent(result, item(enrollment) + ".invitation");
        }
        MvcTestResult mentored = api.send(HttpMethod.GET, "/api/v1/me/students", "", "mia");
        assertThat(mentored).hasStatusOk();
        assertThat(mentored).bodyJson().extractingPath(marked).asArray().containsExactly(student.toString());
        assertThat(mentored).bodyText().doesNotContain("invitation");
        assertThat(byAdmin).hasStatusOk();
        assertThat(byAdmin).bodyJson().extractingPath(marked).asArray().containsExactly(student.toString());
        is(byAdmin, item(enrollment) + ".invitation.status", "PENDING");
        // The control that the coordinator of the track is told too, so the answers above are not a missing feature.
        is(byClara, item(enrollment) + ".invitation.status", "PENDING");
    }

    private static void is(MvcTestResult result, String path, Object expected) {
        assertThat(result).bodyJson().extractingPath(path).asArray().containsExactly(expected);
    }

    private static void present(MvcTestResult result, String path) {
        assertThat(result).bodyJson().extractingPath(path).asArray().hasSize(1);
    }

    private static void absent(MvcTestResult result, String path) {
        assertThat(result).bodyJson().extractingPath(path).asArray().isEmpty();
    }

    private static String item(UUID enrollment) {
        return "$.items[?(@.id == '%s')]".formatted(enrollment);
    }

    private MvcTestResult list(String caller) {
        return api.send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", caller);
    }

    private void email(Invitation invitation, UUID requestedBy, String status) {
        jdbc.sql("insert into invitation_emails (invitation_id, reason, requested_by, status, finished_at, failure)"
                        + " values (:invitation, 'CREATED', :by, :status, now(), :failure)")
                .param("invitation", invitation.id())
                .param("by", requestedBy)
                .param("status", status)
                .param("failure", "FAILED".equals(status) ? "mail server refused" : null)
                .update();
    }

    private UUID student(String email) {
        return users.create(email, UserStatus.ACTIVE, Role.STUDENT);
    }

    private UUID coordinator(String email, String subject) {
        UUID id = users.create(email, UserStatus.ACTIVE, Role.COORDINATOR);
        users.rename(id, "Clara", "Coordinator");
        users.link(id, subject);
        return id;
    }
}
