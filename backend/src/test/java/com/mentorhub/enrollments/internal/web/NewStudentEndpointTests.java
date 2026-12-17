package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.COHORT_NOT_ELIGIBLE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.EMAIL_UNAVAILABLE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.LINK_PATTERN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.TRACK_ARCHIVED;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.USER_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.invitationAudit;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.newStudentBody;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.read;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.tokenOf;
import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.mentorhub.enrollments.internal.TestCohorts;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestInvitations;
import com.mentorhub.users.internal.security.TestInvitations.Invitation;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import com.mentorhub.web.Problems;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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

/**
 * Enrolling a new student through the real chain: signed tokens, the gate, the permissions expanded from stored roles,
 * the services and the database. What a request creates is read back through the API.
 */
@EndpointTest
class NewStudentEndpointTests {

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
    TestCohorts cohorts;
    TestInvitations invitations;
    UUID admin;
    UUID coordinator;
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
        coordinator = users.create("clara@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.rename(coordinator, "Clara", "Coordinator");
        users.link(coordinator, "clara");
        track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, coordinator);
    }

    @Test
    @DisplayName("ENR-19.1 A coordinator enrolls a new student")
    void aCoordinatorEnrollsANewStudent() {
        UUID cohort = cohorts.create(track, "Autumn", START);

        MvcTestResult result =
                api.enrollNew(track, newStudentBody("nina@x.test", "2026-09-01", cohort, false), "clara");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.enrollment.status").isEqualTo("ACTIVE");
        assertThat(result).bodyJson().extractingPath("$.enrollment.startDate").isEqualTo("2026-09-01");
        assertThat(result).bodyJson().extractingPath("$.enrollment.cohort.id").isEqualTo(cohort.toString());
        assertThat(result)
                .bodyJson()
                .extractingPath("$.enrollment.student.signedIn")
                .isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.link").asString().matches(LINK_PATTERN);
        assertThat(result).bodyJson().extractingPath("$.invitationReused").isEqualTo(false);
        String student = json(result, "$.enrollment.student.id");

        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).hasStatusOk();
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(user).bodyJson().extractingPath("$.email").isEqualTo("nina@x.test");
        assertThat(user).bodyJson().extractingPath("$.firstName").isEqualTo("Nina");
        assertThat(user).bodyJson().extractingPath("$.lastName").isEqualTo("Newman");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("STUDENT");
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[*].student.id")
                .asArray()
                .containsExactly(student);
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].student.signedIn")
                .isEqualTo(false);

        MvcTestResult invitation = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(invitation)
                .bodyJson()
                .extractingPath("$.items[*].email")
                .asArray()
                .containsExactly("nina@x.test");
        assertThat(invitation).bodyJson().extractingPath("$.items[0].status").isEqualTo("PENDING");
        assertThat(invitation)
                .bodyJson()
                .extractingPath("$.items[0].roles")
                .asArray()
                .containsExactly("STUDENT");
        assertThat(invitation)
                .bodyJson()
                .extractingPath("$.items[0].createdBy.id")
                .isEqualTo(coordinator.toString());

        MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
        assertThat(history).hasStatusOk();
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactlyInAnyOrder("USER_CREATED", "USER_ENROLLED");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].actor.id")
                .asArray()
                .containsOnly(coordinator.toString());
        // AUD-7: the invitation of the new student is created by the coordinator.
        assertThat(invitationAudit(jdbc, "nina@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"), e -> e.get("email"), e -> e.get("roles"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        "INVITATION_CREATED", coordinator, "nina@x.test", "[\"STUDENT\"]"));
    }

    @Test
    @DisplayName("ENR-19.2 The new student signs in to the same record")
    void theNewStudentSignsInToTheSameRecord() {
        MvcTestResult enrolled = api.enrollNew(track, "nina@x.test", "2026-09-01", "clara");
        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        String student = json(enrolled, "$.enrollment.student.id");
        String enrollment = json(enrolled, "$.enrollment.id");

        MvcTestResult accepted = api.accept(tokenOf(json(enrolled, "$.link")), "newbie", "nina@x.test");

        assertThat(accepted).hasStatusOk();
        assertThat(accepted).bodyJson().extractingPath("$.user.id").isEqualTo(student);
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.firstName").isEqualTo("Nina");
        assertThat(user).bodyJson().extractingPath("$.lastName").isEqualTo("Newman");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("STUDENT");
        MvcTestResult own = api.send(HttpMethod.GET, "/api/v1/me/enrollments", "", "newbie");
        assertThat(own).hasStatusOk();
        assertThat(own).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(enrollment);
        assertThat(users.count("users")).isEqualTo(3);
    }

    @Test
    @DisplayName("ENR-19.3 A taken email creates nothing")
    void aTakenEmailCreatesNothing() {
        UUID active = users.create("ann@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(active, "ann");
        UUID graduated = users.create("dina@x.test", UserStatus.DISABLED, Role.STUDENT);
        users.disable(graduated, "GRADUATED");
        invitations.create("open@x.test", admin, Role.MENTOR, Role.STUDENT);
        int usersBefore = users.count("users");

        assertProblem(api.enrollNew(track, "ANN@X.TEST", "2026-09-01", "clara"), HttpStatus.CONFLICT, USER_EXISTS);
        assertProblem(api.enrollNew(track, "Dina@X.test", "2026-09-01", "clara"), HttpStatus.CONFLICT, USER_EXISTS);
        assertProblem(
                api.enrollNew(track, "OPEN@x.test", "2026-09-01", "clara"), HttpStatus.CONFLICT, INVITATION_EXISTS);

        assertThat(users.count("users")).isEqualTo(usersBefore);
        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(users.count("enrollments")).isZero();
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-19.4 An invalid or refused new student creates nothing")
    void anInvalidOrRefusedNewStudentCreatesNothing() {
        UUID archived = tracks.archived("OLD", "Old Track");
        UUID otherTrack = tracks.active("SWE", "Software Engineering");
        UUID foreignCohort = cohorts.create(otherTrack, "Elsewhere", START);
        int usersBefore = users.count("users");

        assertValidation(
                api.enrollNew(
                        track,
                        "{\"firstName\": \" \", \"email\": \"a@x.test\", \"startDate\": \"2026-09-01\"}",
                        "admin"),
                "firstName");
        assertValidation(
                api.enrollNew(
                        track, "{\"firstName\": \"Nina\", \"email\": \" \", \"startDate\": \"2026-09-01\"}", "admin"),
                "email");
        assertValidation(
                api.enrollNew(
                        track,
                        "{\"firstName\": \"Nina\", \"email\": \"nope\", \"startDate\": \"2026-09-01\"}",
                        "admin"),
                "email");
        assertValidation(
                api.enrollNew(track, "{\"firstName\": \"Nina\", \"email\": \"a@x.test\"}", "admin"), "startDate");
        assertProblem(
                api.enrollNew(track, newStudentBody("a@x.test", "2026-09-01", foreignCohort, false), "admin"),
                HttpStatus.CONFLICT,
                COHORT_NOT_ELIGIBLE);
        assertProblem(api.enrollNew(archived, "a@x.test", "2026-09-01", "admin"), HttpStatus.CONFLICT, TRACK_ARCHIVED);

        assertThat(users.count("users")).isEqualTo(usersBefore);
        assertThat(users.count("invitations")).isZero();
        assertThat(users.count("enrollments")).isZero();
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-19.6 An open invitation of an administrator is used and extended")
    void anOpenInvitationOfAnAdministratorIsUsedAndExtended() {
        Invitation existing = invitations.create("nina@x.test", admin, Role.STUDENT);
        invitations.expire(existing.id());

        MvcTestResult result = api.enrollNew(track, "NINA@x.test", "2026-09-01", "clara");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.invitationReused").isEqualTo(true);
        assertThat(result).bodyJson().extractingPath("$.link").isEqualTo(existing.link());
        Instant expiresAt = Instant.parse(json(result, "$.expiresAt"));
        assertThat(expiresAt)
                .isCloseTo(
                        Instant.now().plus(7, ChronoUnit.DAYS),
                        org.assertj.core.api.Assertions.within(2, ChronoUnit.MINUTES));
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list).bodyJson().extractingPath("$.items").asArray().hasSize(1);
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].id")
                .isEqualTo(existing.id().toString());
        assertThat(list).bodyJson().extractingPath("$.items[0].status").isEqualTo("PENDING");
        assertThat(list).bodyJson().extractingPath("$.items[0].createdBy.id").isEqualTo(admin.toString());
        assertThat(api.preview(existing.token())).hasStatusOk();
        // AUD-7: the open invitation is extended by the person who enrolled; no invitation is created.
        assertThat(invitationAudit(jdbc, "nina@x.test")).hasSize(1).first().satisfies(entry -> {
            assertThat(entry).containsEntry("action", "INVITATION_EXTENDED").containsEntry("actor", coordinator);
            assertThat(Instant.parse((String) entry.get("expires_at")))
                    .isCloseTo(expiresAt, within(1, ChronoUnit.SECONDS));
        });
    }

    @Test
    @DisplayName("USR-10.1 An acceptance entry names the person who invited")
    void anAcceptanceEntryNamesTheCoordinatorWhoEnrolledTheStudent() {
        MvcTestResult enrolled = api.enrollNew(track, "nina@x.test", "2026-09-01", "clara");
        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        String student = json(enrolled, "$.enrollment.student.id");
        assertThat(api.accept(tokenOf(json(enrolled, "$.link")), "newbie", "nina@x.test"))
                .hasStatusOk();

        MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");

        assertThat(history).hasStatusOk();
        List<Map<String, Object>> accepted = read(history, "$.items[?(@.action == 'USER_INVITATION_ACCEPTED')]");
        assertThat(accepted).hasSize(1);
        assertThat(history).bodyJson().extractingPath("$.items[0].action").isEqualTo("USER_INVITATION_ACCEPTED");
        assertThat(history).bodyJson().extractingPath("$.items[0].actor.id").isEqualTo(student);
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[0].invitation.userCreated")
                .isEqualTo(false);
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[0].invitation.invitedBy.id")
                .isEqualTo(coordinator.toString());
    }

    @Test
    @DisplayName("IEM-1.1 Without a mail server emails are refused")
    void aCoordinatorsEmailRequestsAreRefusedWithoutAMailServer() {
        UUID student = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        invitations.create("sam@x.test", coordinator, Role.STUDENT);
        int usersBefore = users.count("users");
        int audit = users.count("audit_log");

        assertProblem(
                api.enrollNew(track, newStudentBody("nina@x.test", "2026-09-01", null, true), "clara"),
                HttpStatus.CONFLICT,
                EMAIL_UNAVAILABLE);
        assertProblem(
                api.newLink(enrollment, "{\"sendEmail\": true}", "clara"), HttpStatus.CONFLICT, EMAIL_UNAVAILABLE);

        assertThat(users.count("users")).isEqualTo(usersBefore);
        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(users.count("enrollments")).isEqualTo(1);
        assertThat(users.count("audit_log")).isEqualTo(audit);
        assertThat(users.count("invitation_emails")).isZero();
    }

    private static void assertValidation(MvcTestResult result, String field) {
        assertProblem(result, HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .contains(field);
    }
}
