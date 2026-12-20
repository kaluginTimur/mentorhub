package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.ENROLLMENT_NOT_ACTIVE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.LINK_PATTERN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.STUDENT_NOT_ELIGIBLE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.STUDENT_SIGNED_IN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.USER_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.correctionBody;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.invitationAudit;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.tokenOf;
import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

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
 * The correction of the name and the email of a student who has not signed in (ENR-20), through the real chain. The
 * students and their invitations are set up in the database, as the enrollment of a new student leaves them: the
 * stored names are Anna Petrova.
 */
@EndpointTest
class StudentCorrectionEndpointTests {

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
        clara = users.create("clara@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
    }

    @Test
    @DisplayName("ENR-20.1 A coordinator corrects the name and the email")
    void aCoordinatorCorrectsTheNameAndTheEmail() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation old = invitations.create("nina@x.test", admin, Role.STUDENT);

        MvcTestResult result =
                api.correct(enrollment, correctionBody("Nina", "Newman", "nina.new@x.test", null), "clara");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.enrollment.id").isEqualTo(enrollment.toString());
        assertThat(result)
                .bodyJson()
                .extractingPath("$.enrollment.student.email")
                .isEqualTo("nina.new@x.test");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.enrollment.student.name")
                .isEqualTo("Nina Newman");
        assertThat(result).bodyJson().extractingPath("$.link").asString().matches(LINK_PATTERN);
        assertThat(result).bodyJson().extractingPath("$.invitationReused").isEqualTo(false);
        assertThat(result).bodyJson().hasPath("$.expiresAt");
        String link = json(result, "$.link");
        assertThat(link).isNotEqualTo(old.link());
        assertThat(api.preview(old.token())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(api.preview(tokenOf(link))).hasStatusOk();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(old.id()))
                .asArray()
                .containsExactly("REVOKED");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].revokedBy.id".formatted(old.id()))
                .asArray()
                .containsExactly(clara.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'nina.new@x.test' && @.status == 'PENDING')].createdBy.id")
                .asArray()
                .containsExactly(clara.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'nina.new@x.test' && @.status == 'PENDING')].roles[*]")
                .asArray()
                .containsExactly("STUDENT");
        MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactlyInAnyOrder("USER_PROFILE_UPDATED", "USER_EMAIL_CHANGED");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].actor.id")
                .asArray()
                .containsOnly(clara.toString());
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[?(@.action == 'USER_PROFILE_UPDATED')].changes[?(@.field == 'firstName')]"
                        + ".oldValue")
                .asArray()
                .containsExactly("Anna");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[?(@.action == 'USER_PROFILE_UPDATED')].changes[?(@.field == 'lastName')]"
                        + ".newValue")
                .asArray()
                .containsExactly("Newman");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[?(@.action == 'USER_EMAIL_CHANGED')].emailChange.from")
                .asArray()
                .containsExactly("nina@x.test");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[?(@.action == 'USER_EMAIL_CHANGED')].emailChange.to")
                .asArray()
                .containsExactly("nina.new@x.test");
        // AUD-7: the revocation and the creation are audited with the coordinator as the actor.
        assertThat(invitationAudit(jdbc, "nina@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("INVITATION_REVOKED", clara));
        assertThat(invitationAudit(jdbc, "nina.new@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"), e -> e.get("roles"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("INVITATION_CREATED", clara, "[\"STUDENT\"]"));
    }

    @Test
    @DisplayName("ENR-20.2 A name alone leaves the invitation as it is")
    void aNameAloneLeavesTheInvitationAsItIs() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);
        String body = correctionBody("Anna", "Sidorova", "nina@x.test", null);

        MvcTestResult first = api.correct(enrollment, body, "clara");
        int audit = users.count("audit_log");
        MvcTestResult second = api.correct(enrollment, body, "clara");

        assertThat(first).hasStatusOk();
        assertThat(first).bodyJson().extractingPath("$.enrollment.student.name").isEqualTo("Anna Sidorova");
        assertThat(first).bodyJson().doesNotHavePath("$.link");
        assertThat(second).hasStatusOk();
        assertThat(second).bodyJson().doesNotHavePath("$.link");
        assertThat(api.readLink(enrollment, "clara")).hasStatusOk();
        assertThat(api.readLink(enrollment, "clara"))
                .bodyJson()
                .extractingPath("$.link")
                .isEqualTo(invitation.link());
        assertThat(api.preview(invitation.token())).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(audit).isEqualTo(1);
        assertThat(users.count("audit_log")).isEqualTo(1);
        MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactly("USER_PROFILE_UPDATED");
    }

    @Test
    @DisplayName("ENR-20.3 Without an open invitation only the email changes, and capital letters keep the invitation")
    void withoutAnOpenInvitationOnlyTheEmailChangesAndCapitalLettersKeepTheInvitation() {
        UUID first = users.create("first@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = users.create("second@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID forFirst = enrollments.enroll(first, track, admin, START);
        UUID forSecond = enrollments.enroll(second, track, admin, START);
        invitations.revoke(
                invitations.create("first@x.test", admin, Role.STUDENT).id(), admin);
        Invitation pending = invitations.create("second@x.test", admin, Role.STUDENT);

        MvcTestResult changed =
                api.correct(forFirst, correctionBody("Anna", "Petrova", "first.new@x.test", null), "clara");
        MvcTestResult capitals =
                api.correct(forSecond, correctionBody("Anna", "Petrova", "Second@X.test", null), "clara");

        assertThat(changed).hasStatusOk();
        assertThat(changed)
                .bodyJson()
                .extractingPath("$.enrollment.student.email")
                .isEqualTo("first.new@x.test");
        assertThat(changed).bodyJson().doesNotHavePath("$.link");
        assertThat(users.count("invitations")).isEqualTo(2);
        assertThat(capitals).hasStatusOk();
        assertThat(capitals)
                .bodyJson()
                .extractingPath("$.enrollment.student.email")
                .isEqualTo("Second@X.test");
        assertThat(capitals).bodyJson().doesNotHavePath("$.link");
        assertThat(api.readLink(forSecond, "clara"))
                .bodyJson()
                .extractingPath("$.link")
                .isEqualTo(pending.link());
        assertThat(api.preview(pending.token())).hasStatusOk();
        for (UUID student : List.of(first, second)) {
            MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
            assertThat(history)
                    .bodyJson()
                    .extractingPath("$.items[*].action")
                    .asArray()
                    .containsExactly("USER_EMAIL_CHANGED");
        }
    }

    @Test
    @DisplayName("ENR-20.4 An open invitation for the new email is used")
    void anOpenInvitationForTheNewEmailIsUsed() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation old = invitations.create("nina@x.test", admin, Role.STUDENT);
        invitations.expire(old.id());
        Invitation existing = invitations.create("nina.new@x.test", admin, Role.STUDENT);
        invitations.expire(existing.id());

        MvcTestResult result =
                api.correct(enrollment, correctionBody("Anna", "Petrova", "nina.new@x.test", null), "clara");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.link").isEqualTo(existing.link());
        assertThat(result).bodyJson().extractingPath("$.invitationReused").isEqualTo(true);
        assertThat(Instant.parse(json(result, "$.expiresAt")))
                .isCloseTo(Instant.now().plus(7, ChronoUnit.DAYS), within(2, ChronoUnit.MINUTES));
        assertThat(api.preview(existing.token())).hasStatusOk();
        assertThat(api.preview(old.token())).hasStatus(HttpStatus.NOT_FOUND);
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(existing.id()))
                .asArray()
                .containsExactly("PENDING");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].createdBy.id".formatted(existing.id()))
                .asArray()
                .containsExactly(admin.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(old.id()))
                .asArray()
                .containsExactly("REVOKED");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].revokedBy.id".formatted(old.id()))
                .asArray()
                .containsExactly(clara.toString());
        assertThat(users.count("invitations")).isEqualTo(2);
        MvcTestResult history = api.send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[?(@.action == 'USER_EMAIL_CHANGED')].actor.id")
                .asArray()
                .containsExactly(clara.toString());
    }

    @Test
    @DisplayName("ENR-20.5 A taken email changes nothing")
    void aTakenEmailChangesNothing() {
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);
        UUID other = users.create("ann@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(other, "ann");
        Invitation open = invitations.create("open@x.test", admin, Role.MENTOR, Role.STUDENT);

        MvcTestResult userTaken =
                api.correct(enrollment, correctionBody("Nina", "Newman", "ANN@X.test", null), "clara");
        MvcTestResult invitationTaken =
                api.correct(enrollment, correctionBody("Nina", "Newman", "open@x.test", null), "clara");

        assertProblem(userTaken, HttpStatus.CONFLICT, USER_EXISTS);
        assertProblem(invitationTaken, HttpStatus.CONFLICT, INVITATION_EXISTS);
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.email").isEqualTo("nina@x.test");
        assertThat(user).bodyJson().extractingPath("$.firstName").isEqualTo("Anna");
        assertThat(user).bodyJson().extractingPath("$.lastName").isEqualTo("Petrova");
        assertThat(api.preview(invitation.token())).hasStatusOk();
        assertThat(api.preview(open.token())).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(2);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-20.6 A coordinator of another track is refused")
    void aCoordinatorOfAnotherTrackIsRefused() {
        UUID elsewhere = users.create("cora@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(elsewhere, "cora");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), elsewhere);
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);

        MvcTestResult result =
                api.correct(enrollment, correctionBody("Nina", "Newman", "nina.new@x.test", null), "cora");

        assertProblem(result, HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.email").isEqualTo("nina@x.test");
        assertThat(user).bodyJson().extractingPath("$.firstName").isEqualTo("Anna");
        assertThat(api.preview(invitation.token())).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-20.7 Students and requests outside the rule are refused")
    void studentsAndRequestsOutsideTheRuleAreRefused() {
        UUID signedIn = users.create("in@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(signedIn, "in");
        UUID ended = users.create("ended@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID disabled = users.create("off@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.disable(disabled, "OTHER", "Left for personal reasons");
        UUID demoted = users.create("demoted@x.test", UserStatus.ACTIVE);
        UUID extra = users.create("extra@x.test", UserStatus.ACTIVE, Role.STUDENT, Role.COORDINATOR);
        UUID mixed = users.create("mixed@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID pending = users.create("pending@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID forSignedIn = enrollments.enroll(signedIn, track, admin, START);
        UUID forEnded = enrollments.enroll(ended, track, admin, START);
        enrollments.end(forEnded, LocalDate.of(2026, 10, 1), "WITHDRAWN", admin);
        UUID forDisabled = enrollments.enroll(disabled, track, admin, START);
        UUID forDemoted = enrollments.enroll(demoted, track, admin, START);
        UUID forExtra = enrollments.enroll(extra, track, admin, START);
        UUID forMixed = enrollments.enroll(mixed, track, admin, START);
        UUID forPending = enrollments.enroll(pending, track, admin, START);
        Invitation open = invitations.create("mixed@x.test", admin, Role.MENTOR, Role.STUDENT);
        Invitation mine = invitations.create("pending@x.test", admin, Role.STUDENT);
        String body = correctionBody("Nina", "Newman", "nina.new@x.test", null);

        assertProblem(api.correct(forSignedIn, body, "clara"), HttpStatus.CONFLICT, STUDENT_SIGNED_IN);
        assertProblem(api.correct(forEnded, body, "clara"), HttpStatus.CONFLICT, ENROLLMENT_NOT_ACTIVE);
        assertProblem(api.correct(forDisabled, body, "clara"), HttpStatus.CONFLICT, STUDENT_NOT_ELIGIBLE);
        assertProblem(api.correct(forDemoted, body, "clara"), HttpStatus.CONFLICT, STUDENT_NOT_ELIGIBLE);
        assertProblem(api.correct(forExtra, body, "clara"), HttpStatus.CONFLICT, STUDENT_NOT_ELIGIBLE);
        assertProblem(
                api.correct(forMixed, correctionBody("Nina", "Newman", "mixed@x.test", null), "clara"),
                HttpStatus.CONFLICT,
                INVITATION_EXISTS);
        assertValidation(
                api.correct(forPending, correctionBody(" ", "Newman", "nina.new@x.test", null), "clara"), "firstName");
        assertValidation(api.correct(forPending, correctionBody("Nina", "Newman", "nope", null), "clara"), "email");
        assertProblem(api.correct(UUID.randomUUID(), body, "clara"), HttpStatus.NOT_FOUND, Problems.NOT_FOUND);

        assertThat(api.preview(open.token())).hasStatusOk();
        assertThat(api.preview(mine.token())).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(2);
        assertThat(users.count("audit_log")).isZero();
        assertThat(api.send(HttpMethod.GET, "/api/v1/users/" + pending, "", "admin"))
                .bodyJson()
                .extractingPath("$.email")
                .isEqualTo("pending@x.test");
        assertThat(api.send(HttpMethod.GET, "/api/v1/users/" + mixed, "", "admin"))
                .bodyJson()
                .extractingPath("$.firstName")
                .isEqualTo("Anna");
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
