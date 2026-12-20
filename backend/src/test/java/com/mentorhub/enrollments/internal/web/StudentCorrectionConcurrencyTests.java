package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.USER_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.correctionBody;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.inParallel;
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
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Parallel corrections of a student who has not signed in (ENR-20), through the real chain. */
@EndpointTest
class StudentCorrectionConcurrencyTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    StudentInvitationApi api;
    TestUsers users;
    TestInvitations invitations;
    TestEnrollments enrollments;
    UUID admin;
    UUID first;
    UUID second;
    UUID firstStudent;
    UUID secondStudent;
    UUID forFirst;
    UUID forSecond;

    @BeforeEach
    void setUp() {
        api = new StudentInvitationApi(mvc, issuer);
        users = new TestUsers(jdbc);
        users.deleteAll();
        invitations = new TestInvitations(jdbc);
        enrollments = new TestEnrollments(jdbc);
        TestTracks tracks = new TestTracks(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        first = tracks.active("QA", "Quality Assurance");
        second = tracks.active("SWE", "Software Engineering");
        for (String name : List.of("anna", "boris")) {
            UUID coordinator = users.create(name + "@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
            users.link(coordinator, name);
            tracks.addCoordinator(name.equals("anna") ? first : second, coordinator);
        }
        firstStudent = users.create("one@x.test", UserStatus.ACTIVE, Role.STUDENT);
        secondStudent = users.create("two@x.test", UserStatus.ACTIVE, Role.STUDENT);
        forFirst = enrollments.enroll(firstStudent, first, admin, START);
        forSecond = enrollments.enroll(secondStudent, second, admin, START);
        invitations.create("one@x.test", admin, Role.STUDENT);
        invitations.create("two@x.test", admin, Role.STUDENT);
    }

    @RepeatedTest(5)
    @DisplayName(
            "ENR-20.8 A correction at the moment of an acceptance never leaves a signed-in student with another email")
    void aCorrectionAtTheMomentOfAnAcceptanceNeverLeavesASignedInStudentWithAnotherEmail() throws Exception {
        Invitation invitation = invitations.create("three@x.test", admin, Role.STUDENT);
        UUID student = users.create("three@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, first, admin, START);

        List<MvcTestResult> results = inParallel(
                () -> api.correct(enrollment, correctionBody("Anna", "Petrova", "three.new@x.test", null), "anna"),
                () -> api.accept(invitation.token(), "three-subject", "three@x.test"));

        int corrected = results.get(0).getResponse().getStatus();
        int accepted = results.get(1).getResponse().getStatus();
        assertThat(corrected).isIn(200, 409);
        assertThat(accepted).isIn(200, 404);
        if (corrected == 409) {
            assertThat(results.get(0))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:student-signed-in");
        }
        if (accepted == 404) {
            assertThat(results.get(1))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:invitation-invalid");
        }
        MvcTestResult user = api.send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        int identities = jdbc.sql("select count(*) from user_identities where user_id = :id")
                .param("id", student)
                .query(Integer.class)
                .single();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        String item = "$.items[?(@.id == '%s')].status".formatted(invitation.id());
        if (accepted == 200) {
            assertThat(corrected).isEqualTo(409);
            assertThat(identities).isEqualTo(1);
            assertThat(user).bodyJson().extractingPath("$.email").isEqualTo("three@x.test");
            assertThat(list).bodyJson().extractingPath(item).asArray().containsExactly("ACCEPTED");
        } else {
            assertThat(corrected).isEqualTo(200);
            assertThat(identities).isZero();
            assertThat(user).bodyJson().extractingPath("$.email").isEqualTo("three.new@x.test");
            assertThat(list).bodyJson().extractingPath(item).asArray().containsExactly("REVOKED");
        }
    }

    @RepeatedTest(5)
    @DisplayName("ENR-20.9 Parallel corrections with one email give it to one user")
    void parallelCorrectionsWithOneEmailGiveItToOneUser() throws Exception {
        List<MvcTestResult> results = inParallel(
                () -> api.correct(forFirst, correctionBody("Anna", "Petrova", "shared@x.test", null), "anna"),
                () -> api.correct(forSecond, correctionBody("Anna", "Petrova", "SHARED@x.test", null), "boris"));

        assertOneWins(results);
    }

    @RepeatedTest(5)
    @DisplayName("ENR-20.9 A correction and a new student with one email give it to one user")
    void aCorrectionAndANewStudentWithOneEmailGiveItToOneUser() throws Exception {
        List<MvcTestResult> results = inParallel(
                () -> api.correct(forFirst, correctionBody("Anna", "Petrova", "shared@x.test", null), "anna"),
                () -> api.enrollNew(second, "SHARED@x.test", "2026-09-01", "boris"));

        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).sorted().toList();
        assertThat(statuses).hasSize(2);
        assertThat(statuses.get(1)).isEqualTo(409);
        assertThat(statuses.get(0)).isIn(200, 201);
        MvcTestResult refused = results.stream()
                .filter(r -> r.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(refused).bodyJson().extractingPath("$.type").isEqualTo(USER_EXISTS.toString());
        assertThat(sharedUsers()).isEqualTo(1);
        assertThat(sharedInvitations()).isEqualTo(1);
    }

    private void assertOneWins(List<MvcTestResult> results) {
        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).sorted().toList();
        assertThat(statuses).containsExactly(200, 409);
        MvcTestResult refused = results.stream()
                .filter(r -> r.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(refused).hasStatus(HttpStatus.CONFLICT);
        assertThat(refused).bodyJson().extractingPath("$.type").isEqualTo(USER_EXISTS.toString());
        assertThat(sharedUsers()).isEqualTo(1);
        assertThat(sharedInvitations()).isEqualTo(1);
    }

    private int sharedUsers() {
        return jdbc.sql("select count(*) from users where lower(email) = 'shared@x.test'")
                .query(Integer.class)
                .single();
    }

    private int sharedInvitations() {
        return jdbc.sql("select count(*) from invitations where lower(email) = 'shared@x.test'"
                        + " and revoked_at is null and accepted_at is null")
                .query(Integer.class)
                .single();
    }
}
