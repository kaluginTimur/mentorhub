package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.tokenOf;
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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The first sign-in of a student in the history of their track (ENR-6), through the real chain. */
@EndpointTest
class StudentSignedInHistoryEndpointTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final String SIGNED_IN = "TRACK_STUDENT_SIGNED_IN";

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
    @DisplayName("ENR-6.5 The first sign-in of a student shows in the track's history")
    void theFirstSignInOfAStudentShowsInTheTracksHistory() {
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID cora = coordinator("cora@x.test", "cora");
        tracks.addCoordinator(other, cora);
        MvcTestResult enrolled = api.enrollNew(track, "nina@x.test", "2026-09-01", "clara");
        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        UUID nina = UUID.fromString(json(enrolled, "$.enrollment.student.id"));
        UUID former = users.create("fay@x.test", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.end(enrollments.enroll(former, other, admin, START), LocalDate.of(2026, 9, 20), "WITHDRAWN", admin);
        Invitation invitation = invitations.create("fay@x.test", admin, Role.STUDENT);

        assertThat(api.accept(tokenOf(json(enrolled, "$.link")), "nina-subject", "nina@x.test"))
                .hasStatusOk();
        assertThat(api.accept(invitation.token(), "fay-subject", "fay@x.test")).hasStatusOk();

        MvcTestResult first = api.send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "clara");
        MvcTestResult second = api.send(HttpMethod.GET, "/api/v1/tracks/" + other + "/history", "", "cora");
        assertThat(first).hasStatusOk();
        assertThat(first)
                .bodyJson()
                .extractingPath(entries(SIGNED_IN) + ".actor.id")
                .asArray()
                .containsExactly(nina.toString());
        assertThat(first)
                .bodyJson()
                .extractingPath(entries(SIGNED_IN) + ".user.id")
                .asArray()
                .containsExactly(nina.toString());
        assertThat(second).hasStatusOk();
        assertThat(second)
                .bodyJson()
                .extractingPath(entries(SIGNED_IN))
                .asArray()
                .isEmpty();
    }

    @Test
    @DisplayName("ENR-6.6 A sign-in of a student who had signed in before records nothing in the track's history")
    void aSignInOfAStudentWhoHadSignedInBeforeRecordsNothingInTheTracksHistory() {
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID third = tracks.active("OPS", "Operations");
        UUID sam = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(sam, "sam");
        enrollments.enroll(sam, track, admin, START);
        UUID dora = users.create("dora@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(dora, "dora");
        enrollments.enroll(dora, other, admin, START);
        users.disable(dora, "SECURITY");
        // The control that the acceptance of a student who has not signed in is recorded: the third track's entry.
        UUID nina = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(nina, third, admin, START);
        Invitation forSam = invitations.create("sam@x.test", admin, Role.STUDENT);
        Invitation forDora = invitations.create("dora@x.test", admin, Role.STUDENT);
        Invitation forNina = invitations.create("nina@x.test", admin, Role.STUDENT);

        assertThat(api.accept(forSam.token(), "sam-second", "sam@x.test")).hasStatusOk();
        assertThat(api.accept(forSam.token(), "sam-second", "sam@x.test")).hasStatusOk();
        assertThat(api.accept(forDora.token(), "dora", "dora@x.test")).hasStatusOk();
        assertThat(api.accept(forNina.token(), "nina-subject", "nina@x.test")).hasStatusOk();

        MvcTestResult onThird = api.send(HttpMethod.GET, "/api/v1/tracks/" + third + "/history", "", "admin");
        assertThat(onThird)
                .bodyJson()
                .extractingPath(entries(SIGNED_IN) + ".user.id")
                .asArray()
                .containsExactly(nina.toString());
        for (UUID trackOfStudent : new UUID[] {track, other}) {
            MvcTestResult history =
                    api.send(HttpMethod.GET, "/api/v1/tracks/" + trackOfStudent + "/history", "", "admin");
            assertThat(history).hasStatusOk();
            assertThat(history)
                    .bodyJson()
                    .extractingPath(entries(SIGNED_IN))
                    .asArray()
                    .isEmpty();
        }
    }

    private static String entries(String action) {
        return "$.items[?(@.action == '%s')]".formatted(action);
    }

    private UUID coordinator(String email, String subject) {
        UUID id = users.create(email, UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(id, subject);
        return id;
    }
}
