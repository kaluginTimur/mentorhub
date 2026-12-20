package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_CLOSED;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.LINK_PATTERN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.inParallel;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.invitationAudit;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.tokenOf;
import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.enrollments.internal.TestCohorts;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.support.TestClock;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestInvitations;
import com.mentorhub.users.internal.security.TestInvitations.Invitation;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import com.mentorhub.web.Problems;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The invitation of a student who has not signed in closes when their enrollment ends or an administrator disables
 * them (INV-23), through the real chain. Students and invitations are set up in the database, as the enrollment of a
 * new student leaves them.
 */
@EndpointTest
class InvitationClosesOnEndTests {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    static final LocalDate START = LocalDate.of(2026, 9, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    StudentInvitationApi api;
    TestUsers users;
    TestTracks tracks;
    TestEnrollments enrollments;
    TestCohorts cohorts;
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
        cohorts = new TestCohorts(jdbc);
        invitations = new TestInvitations(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clara = users.create("clara@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        clock.fixDate(TODAY);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    @Test
    @DisplayName("INV-23.1 Ending an enrollment, and a cohort, revokes the student's invitation")
    void endingAnEnrollmentAndACohortRevokesTheStudentsInvitation() {
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID first = users.create("first@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = users.create("second@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID forFirst = enrollments.enroll(first, track, admin, START);
        UUID forSecond = enrollments.enroll(second, track, admin, START);
        cohorts.put(forFirst, cohort);
        cohorts.put(forSecond, cohort);
        Invitation pending = invitations.create("first@x.test", admin, Role.STUDENT);
        Invitation expired = invitations.create("second@x.test", admin, Role.STUDENT);
        invitations.expire(expired.id());

        MvcTestResult refused = api.send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + forFirst + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"WITHDRAWN\"}".formatted(TODAY.plusDays(1)),
                "clara");
        assertProblem(refused, HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED);
        assertThat(api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin"))
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(pending.id()))
                .asArray()
                .containsExactly("PENDING");
        assertThat(users.count("audit_log")).isZero();

        MvcTestResult endedEnrollment = api.send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + forFirst + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"WITHDRAWN\"}".formatted(TODAY),
                "clara");
        MvcTestResult endedCohort = api.send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/cohorts/" + cohort + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"GRADUATED\"}".formatted(TODAY),
                "clara");

        assertThat(endedEnrollment).hasStatusOk();
        assertThat(endedCohort).hasStatusOk();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        for (Invitation invitation : List.of(pending, expired)) {
            String item = "$.items[?(@.id == '%s')]".formatted(invitation.id());
            assertThat(list)
                    .bodyJson()
                    .extractingPath(item + ".status")
                    .asArray()
                    .containsExactly("REVOKED");
            assertThat(list)
                    .bodyJson()
                    .extractingPath(item + ".revokedBy.id")
                    .asArray()
                    .containsExactly(clara.toString());
            assertThat(this.<List<String>>read(list, item + ".revokedAt")).hasSize(1);
        }
        assertThat(api.preview(pending.token())).hasStatus(HttpStatus.NOT_FOUND);
        for (String email : List.of("first@x.test", "second@x.test")) {
            assertThat(invitationAudit(jdbc, email))
                    .extracting(e -> e.get("action"), e -> e.get("actor"))
                    .contains(org.assertj.core.groups.Tuple.tuple("INVITATION_REVOKED", clara));
        }
    }

    @Test
    @DisplayName("INV-23.2 An administrator disabling a student who has not signed in revokes their invitation")
    void anAdministratorDisablingAStudentWhoHasNotSignedInRevokesTheirInvitation() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);

        MvcTestResult disabled = api.send(
                HttpMethod.POST,
                "/api/v1/users/" + student + "/disable",
                "{\"reason\": \"OTHER\", \"comment\": \"Asked to be removed\"}",
                "admin");

        assertThat(disabled).hasStatusOk();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        String item = "$.items[?(@.id == '%s')]".formatted(invitation.id());
        assertThat(list).bodyJson().extractingPath(item + ".status").asArray().containsExactly("REVOKED");
        assertThat(list)
                .bodyJson()
                .extractingPath(item + ".revokedBy.id")
                .asArray()
                .containsExactly(admin.toString());
        assertThat(api.preview(invitation.token())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(enrollmentStatus(enrollment)).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("INV-23.3 A return reopens no invitation")
    void aReturnReopensNoInvitation() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);
        assertThat(api.send(
                        HttpMethod.POST,
                        "/api/v1/enrollments/" + enrollment + "/end",
                        "{\"endDate\": \"%s\", \"outcome\": \"WITHDRAWN\"}".formatted(TODAY),
                        "clara"))
                .hasStatusOk();

        MvcTestResult returned =
                api.send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", "clara");
        MvcTestResult read = api.readLink(enrollment, "clara");
        MvcTestResult reissued = api.newLink(enrollment, "", "clara");

        assertThat(returned).hasStatusOk();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(invitation.id()))
                .asArray()
                .containsExactly("REVOKED");
        assertProblem(read, HttpStatus.CONFLICT, INVITATION_CLOSED);
        assertThat(reissued).hasStatusOk();
        assertThat(reissued).bodyJson().extractingPath("$.invitationCreated").isEqualTo(true);
        assertThat(json(reissued, "$.link")).matches(LINK_PATTERN);
        assertThat(api.preview(invitation.token())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(api.preview(tokenOf(json(reissued, "$.link")))).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(2);
    }

    @RepeatedTest(10)
    @DisplayName("INV-23.4 An end at the moment of an acceptance never leaves an ended student with access")
    void anEndAtTheMomentOfAnAcceptanceNeverLeavesAnEndedStudentWithAccess() throws Exception {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);

        List<MvcTestResult> results = inParallel(
                () -> api.send(
                        HttpMethod.POST,
                        "/api/v1/enrollments/" + enrollment + "/end",
                        "{\"endDate\": \"%s\", \"outcome\": \"GRADUATED\"}".formatted(TODAY),
                        "clara"),
                () -> api.accept(invitation.token(), "nina-subject", "nina@x.test"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        int accepted = results.get(1).getResponse().getStatus();
        assertThat(accepted).isIn(200, 404);
        if (accepted == 404) {
            assertThat(results.get(1))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:invitation-invalid");
        }
        assertThat(enrollmentStatus(enrollment)).isEqualTo("ENDED");
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("DISABLED");
        assertThat(user).bodyJson().extractingPath("$.disabledReason").isEqualTo("GRADUATED");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().isEmpty();
        int identities = jdbc.sql("select count(*) from user_identities where user_id = :id")
                .param("id", student)
                .query(Integer.class)
                .single();
        if (accepted == 200) {
            assertThat(identities).isEqualTo(1);
        } else {
            MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
            assertThat(list)
                    .bodyJson()
                    .extractingPath("$.items[?(@.id == '%s')].status".formatted(invitation.id()))
                    .asArray()
                    .containsExactly("REVOKED");
            assertThat(identities).isZero();
        }
    }

    @RepeatedTest(10)
    @DisplayName("INV-23.5 A disabling at the moment of an acceptance never leaves a disabled user with access")
    void aDisablingAtTheMomentOfAnAcceptanceNeverLeavesADisabledUserWithAccess() throws Exception {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);

        List<MvcTestResult> results = inParallel(
                () -> api.send(
                        HttpMethod.POST,
                        "/api/v1/users/" + student + "/disable",
                        "{\"reason\": \"OTHER\", \"comment\": \"Asked to be removed\"}",
                        "admin"),
                () -> api.accept(invitation.token(), "nina-subject", "nina@x.test"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        int accepted = results.get(1).getResponse().getStatus();
        assertThat(accepted).isIn(200, 404);
        if (accepted == 404) {
            assertThat(results.get(1))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:invitation-invalid");
        }
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("DISABLED");
        assertThat(user).bodyJson().extractingPath("$.disabledReason").isEqualTo("OTHER");
        assertThat(user).bodyJson().extractingPath("$.disabledComment").isEqualTo("Asked to be removed");
        int identities = jdbc.sql("select count(*) from user_identities where user_id = :id")
                .param("id", student)
                .query(Integer.class)
                .single();
        if (accepted == 200) {
            assertThat(identities).isEqualTo(1);
        } else {
            assertThat(api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin"))
                    .bodyJson()
                    .extractingPath("$.items[?(@.id == '%s')].status".formatted(invitation.id()))
                    .asArray()
                    .containsExactly("REVOKED");
            assertThat(identities).isZero();
        }
    }

    @RepeatedTest(10)
    @DisplayName("INV-23.6 A new link at the moment of an end never leaves an open invitation")
    void aNewLinkAtTheMomentOfAnEndNeverLeavesAnOpenInvitation() throws Exception {
        UUID carl = users.create("carl@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(carl, "carl");
        tracks.addCoordinator(track, carl);
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        List<MvcTestResult> results = inParallel(
                () -> api.send(
                        HttpMethod.POST,
                        "/api/v1/enrollments/" + enrollment + "/end",
                        "{\"endDate\": \"%s\", \"outcome\": \"WITHDRAWN\"}".formatted(TODAY),
                        "clara"),
                () -> api.newLink(enrollment, "", "carl"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        int linked = results.get(1).getResponse().getStatus();
        assertThat(linked).isIn(200, 409);
        if (linked == 409) {
            assertThat(results.get(1))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:enrollment-not-active");
        }
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'nina@x.test' && @.status != 'REVOKED')]")
                .asArray()
                .isEmpty();
    }

    private String enrollmentStatus(UUID enrollment) {
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list).hasStatusOk();
        return this.<List<String>>read(list, "$.items[?(@.id == '%s')].status".formatted(enrollment))
                .get(0);
    }

    private <T> T read(MvcTestResult result, String path) {
        return StudentInvitationApi.read(result, path);
    }
}
