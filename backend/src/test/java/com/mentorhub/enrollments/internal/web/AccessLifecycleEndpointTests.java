package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.support.TestClock;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import com.mentorhub.web.Problems;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Access follows the study (ENR-18) through the real chain. The caller of each change is a coordinator without
 * {@code USERS_MANAGE}, or an administrator where the scenario says so. A student's status and roles are read through
 * the API.
 */
@EndpointTest
class AccessLifecycleEndpointTests {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final LocalDate ENDED_ON = LocalDate.of(2026, 11, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    TestUsers users;
    TestTracks tracks;
    TestEnrollments enrollments;
    UUID admin;
    UUID clara;
    UUID track;

    @BeforeEach
    void setUp() {
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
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
    @DisplayName("ENR-18.1 An end disables a student left without roles, with the reason of the outcome")
    void anEndDisablesAStudentLeftWithoutRolesWithTheReasonOfTheOutcome() {
        String[] outcomes = {"GRADUATED", "EXPELLED", "WITHDRAWN"};
        String[] reasons = {"GRADUATED", "EXPELLED", "LEFT_PROGRAM"};
        for (int i = 0; i < outcomes.length; i++) {
            UUID student = person("s" + i + "@x.test", "Sam", "Student" + i, UserStatus.ACTIVE, Role.STUDENT);
            users.link(student, "student" + i);
            UUID enrollment = enrollments.enroll(student, track, admin, START);

            assertThat(end(enrollment, outcomes[i], "clara")).hasStatusOk();

            MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
            assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("DISABLED");
            assertThat(user).bodyJson().extractingPath("$.disabledReason").isEqualTo(reasons[i]);
            assertThat(user).bodyJson().extractingPath("$.roles").asArray().isEmpty();
            assertProblem(
                    send(HttpMethod.GET, "/api/v1/me/enrollments", "", "student" + i),
                    HttpStatus.FORBIDDEN,
                    Problems.ACCESS_ENDED);
            List<Map<String, Object>> removed = entries(student, "USER_ROLES_CHANGED");
            assertThat(removed).hasSize(1);
            assertThat(removed.get(0)).containsEntry("rolesRemoved", List.of("STUDENT"));
            assertThat(actorId(removed.get(0))).isEqualTo(clara.toString());
            List<Map<String, Object>> disabled = entries(student, "USER_DISABLED");
            assertThat(disabled).hasSize(1);
            assertThat(disabled.get(0)).containsEntry("reason", reasons[i]);
            assertThat(actorId(disabled.get(0))).isEqualTo(clara.toString());
        }
    }

    @Test
    @DisplayName("ENR-18.2 A student who holds another role keeps access")
    void aStudentWhoHoldsAnotherRoleKeepsAccess() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT, Role.MENTOR);
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        assertThat(end(enrollment, "GRADUATED", "admin")).hasStatusOk();

        MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("MENTOR");
        List<Map<String, Object>> removed = entries(student, "USER_ROLES_CHANGED");
        assertThat(removed).hasSize(1);
        assertThat(removed.get(0)).containsEntry("rolesRemoved", List.of("STUDENT"));
        assertThat(entries(student, "USER_DISABLED")).isEmpty();
    }

    @Test
    @DisplayName("ENR-18.3 A return gives access back to a former student")
    void aReturnGivesAccessBackToAFormerStudent() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.DISABLED);
        users.disable(student, "EXPELLED");
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.end(enrollment, ENDED_ON, "EXPELLED", admin);

        MvcTestResult returned = send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", "clara");

        assertThat(returned).hasStatusOk();
        MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("STUDENT");
        assertThat(user).bodyJson().doesNotHavePath("$.disabledReason");
        assertThat(user).bodyJson().doesNotHavePath("$.disabledComment");
        assertAccessEntries(student, "STUDENT");
    }

    @Test
    @DisplayName("ENR-18.4 A former student is a candidate, and enrolling gives access back")
    void aFormerStudentIsACandidateAndEnrollingGivesAccessBack() {
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID former = person("fay@x.test", "Fay", "Former", UserStatus.DISABLED);
        users.disable(former, "GRADUATED");
        enrollments.end(enrollments.enroll(former, other, admin, START), ENDED_ON, "GRADUATED", admin);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        enrollments.end(enrollments.enroll(mentor, other, admin, START), ENDED_ON, "WITHDRAWN", admin);
        UUID security = person("sec@x.test", "Sec", "Security", UserStatus.DISABLED);
        enrollments.end(enrollments.enroll(security, other, admin, START), ENDED_ON, "GRADUATED", admin);

        MvcTestResult candidates =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollment-candidates", "", "clara");

        assertThat(candidates).hasStatusOk();
        assertThat(candidates)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(former.toString());
        assertThat(candidates).bodyJson().extractingPath("$.items[0].disabled").isEqualTo(true);
        assertThat(candidates)
                .bodyJson()
                .extractingPath("$.items[0].studentRole")
                .isEqualTo(false);

        MvcTestResult enrolled = send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/enrollments",
                "{\"studentId\": \"%s\", \"startDate\": \"2026-12-08\"}".formatted(former),
                "clara");

        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + former, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("STUDENT");
        List<Map<String, Object>> enrolledEntries = entries(former, "USER_ENROLLED");
        assertThat(enrolledEntries).hasSize(1);
        assertThat(actorId(enrolledEntries.get(0))).isEqualTo(clara.toString());
        assertAccessEntries(former, "STUDENT");
    }

    private void assertAccessEntries(UUID user, String addedRole) {
        List<Map<String, Object>> added = entries(user, "USER_ROLES_CHANGED");
        assertThat(added).hasSize(1);
        assertThat(added.get(0)).containsEntry("rolesAdded", List.of(addedRole));
        assertThat(actorId(added.get(0))).isEqualTo(clara.toString());
        List<Map<String, Object>> enabled = entries(user, "USER_ENABLED");
        assertThat(enabled).hasSize(1);
        assertThat(actorId(enabled.get(0))).isEqualTo(clara.toString());
    }

    private List<Map<String, Object>> entries(UUID user, String action) {
        MvcTestResult history = send(HttpMethod.GET, "/api/v1/users/" + user + "/history", "", "admin");
        assertThat(history).hasStatusOk();
        return JsonPath.read(
                new String(history.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.items[?(@.action == '%s')]".formatted(action));
    }

    @SuppressWarnings("unchecked")
    private static Object actorId(Map<String, Object> entry) {
        Map<String, Object> actor = (Map<String, Object>) entry.get("actor");
        return actor == null ? null : actor.get("id");
    }

    private MvcTestResult end(UUID enrollment, String outcome, String caller) {
        return send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + enrollment + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(TODAY, outcome),
                caller);
    }

    private UUID person(String email, String firstName, String lastName, UserStatus status, Role... roles) {
        UUID id = users.create(email, status, roles);
        users.rename(id, firstName, lastName);
        return id;
    }

    private MvcTestResult send(HttpMethod method, String uri, String body, String subject) {
        MockMvcRequestBuilder request = mvc.method(method)
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, issuer.token(subject).bearer());
        if (!body.isEmpty()) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }
}
