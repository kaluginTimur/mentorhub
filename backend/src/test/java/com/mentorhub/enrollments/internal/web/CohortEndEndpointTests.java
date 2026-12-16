package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.mentorhub.enrollments.internal.TestCohorts;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.support.TestClock;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import com.mentorhub.web.Problems;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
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

/** Ending a cohort through the real chain. The center's date is fixed at {@link #TODAY}. */
@EndpointTest
class CohortEndEndpointTests {

    static final URI COHORT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:cohort-not-active");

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

    TestUsers users;
    TestTracks tracks;
    TestEnrollments enrollments;
    TestCohorts cohorts;
    UUID admin;

    @BeforeEach
    void setUp() {
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        cohorts = new TestCohorts(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clock.fixDate(TODAY);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    @Test
    @DisplayName("COH-11.1 A coordinator ends a cohort and its earlier ends stay")
    void aCoordinatorEndsACohortAndItsEarlierEndsStay() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID cohortMentor = person("cora@x.test", "Cora", "Cohort", UserStatus.ACTIVE, Role.MENTOR);
        users.link(cohortMentor, "cora");
        UUID ownMentor = person("olga@x.test", "Olga", "Own", UserStatus.ACTIVE, Role.MENTOR);
        users.link(ownMentor, "olga");
        tracks.addMentor(track, cohortMentor);
        tracks.addMentor(track, ownMentor);
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, cohortMentor, admin);
        UUID earlierStudent = person("a@x.test", "Anna", "Earlier", UserStatus.ACTIVE, Role.STUDENT);
        UUID activeStudent = person("b@x.test", "Boris", "Active", UserStatus.ACTIVE, Role.STUDENT);
        UUID disabledStudent = person("c@x.test", "Cleo", "Disabled", UserStatus.DISABLED, Role.STUDENT);
        UUID earlier = enrollments.enroll(earlierStudent, track, admin, START);
        UUID active = enrollments.enroll(activeStudent, track, admin, START);
        UUID disabled = enrollments.enroll(disabledStudent, track, admin, START);
        for (UUID enrollment : List.of(earlier, active, disabled)) {
            cohorts.put(enrollment, cohort);
        }
        enrollments.addMentor(active, ownMentor, admin);
        enrollments.end(earlier, LocalDate.of(2026, 11, 1), "EXPELLED", admin);
        String base = "/api/v1/tracks/" + track;

        MvcTestResult ended = end(track, cohort, TODAY, "GRADUATED", "clara");

        assertThat(ended).hasStatusOk();
        assertThat(ended).bodyJson().extractingPath("$.id").isEqualTo(cohort.toString());
        assertThat(ended).bodyJson().extractingPath("$.enrollmentCount").isEqualTo(0);
        assertThat(ended).bodyJson().extractingPath("$.endedEnrollmentCount").isEqualTo(3);
        MvcTestResult narrowed = send(HttpMethod.GET, base + "/enrollments?cohortId=" + cohort, "", "clara");
        assertThat(narrowed).hasStatusOk();
        assertThat(read(narrowed, "$.items[*].status")).containsExactly("ENDED", "ENDED", "ENDED");
        assertThat(read(narrowed, item(earlier) + ".endDate")).containsExactly("2026-11-01");
        assertThat(read(narrowed, item(earlier) + ".outcome")).containsExactly("EXPELLED");
        for (UUID changed : List.of(active, disabled)) {
            assertThat(read(narrowed, item(changed) + ".endDate")).containsExactly("2026-12-08");
            assertThat(read(narrowed, item(changed) + ".outcome")).containsExactly("GRADUATED");
        }
        assertThat(read(narrowed, "$.items[*].mentors[*].id")).isEmpty();
        MvcTestResult list = send(HttpMethod.GET, base + "/cohorts", "", "clara");
        assertThat(readInts(list, "$.items[?(@.id == '" + cohort + "')].enrollmentCount"))
                .containsExactly(0);
        assertThat(readInts(list, "$.items[?(@.id == '" + cohort + "')].endedEnrollmentCount"))
                .containsExactly(3);
        assertThat(read(list, "$.items[?(@.id == '" + cohort + "')].mentors[*].id")).isEmpty();
        assertThat(actions(base + "/history"))
                .containsExactlyInAnyOrder(
                        "TRACK_ENROLLMENT_ENDED", "TRACK_ENROLLMENT_ENDED", "TRACK_COHORT_MENTOR_REMOVED");
        MvcTestResult trackHistory = send(HttpMethod.GET, base + "/history", "", "admin");
        assertThat(read(
                        trackHistory,
                        "$.items[?(@.action == 'TRACK_ENROLLMENT_ENDED' && @.user.id == '" + activeStudent
                                + "')].mentors[*].id"))
                .containsExactlyInAnyOrder(cohortMentor.toString(), ownMentor.toString());
        assertThat(read(
                        trackHistory,
                        "$.items[?(@.action == 'TRACK_ENROLLMENT_ENDED' && @.user.id == '" + disabledStudent
                                + "')].mentors[*].id"))
                .containsExactly(cohortMentor.toString());
        assertThat(actions("/api/v1/users/" + cohortMentor + "/history"))
                .containsExactlyInAnyOrder(
                        "USER_STUDENT_ENROLLMENT_ENDED",
                        "USER_STUDENT_ENROLLMENT_ENDED",
                        "USER_COHORT_MENTOR_REMOVED");
        assertThat(actions("/api/v1/users/" + ownMentor + "/history")).containsExactly("USER_STUDENT_ENROLLMENT_ENDED");
        assertThat(actions("/api/v1/users/" + activeStudent + "/history"))
                .containsExactlyInAnyOrder("USER_ENROLLMENT_ENDED", "USER_ROLES_CHANGED", "USER_DISABLED");
        assertThat(actions("/api/v1/users/" + disabledStudent + "/history"))
                .containsExactlyInAnyOrder("USER_ENROLLMENT_ENDED", "USER_ROLES_CHANGED");
        MvcTestResult active2 = send(HttpMethod.GET, "/api/v1/users/" + activeStudent, "", "admin");
        assertThat(active2).bodyJson().extractingPath("$.status").isEqualTo("DISABLED");
        assertThat(active2).bodyJson().extractingPath("$.disabledReason").isEqualTo("GRADUATED");
        assertThat(active2).bodyJson().extractingPath("$.roles").asArray().isEmpty();
        MvcTestResult disabled2 = send(HttpMethod.GET, "/api/v1/users/" + disabledStudent, "", "admin");
        assertThat(disabled2).bodyJson().extractingPath("$.disabledReason").isEqualTo("SECURITY");
        assertThat(disabled2).bodyJson().extractingPath("$.roles").asArray().isEmpty();
        assertThat(actions("/api/v1/users/" + earlierStudent + "/history")).isEmpty();
        assertThat(users.count("audit_log")).isEqualTo(12);
        for (String mentor : List.of("cora", "olga")) {
            MvcTestResult students = send(HttpMethod.GET, "/api/v1/me/students", "", mentor);
            assertThat(students).hasStatusOk();
            assertThat(read(students, "$.items[*].id")).isEmpty();
        }
    }

    @Test
    @DisplayName("COH-11.2 An end that does not suit every active enrollment ends none")
    void anEndThatDoesNotSuitEveryActiveEnrollmentEndsNone() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID first = cohorts.create(track, "First", START);
        UUID second = cohorts.create(track, "Second", START);
        UUID tenDays = enrollments.enroll(
                person("a@x.test", "Anna", "Ten", UserStatus.ACTIVE, Role.STUDENT), track, admin, TODAY.minusDays(10));
        UUID fiveDays = enrollments.enroll(
                person("b@x.test", "Boris", "Five", UserStatus.ACTIVE, Role.STUDENT), track, admin, TODAY.minusDays(5));
        UUID ahead = enrollments.enroll(
                person("c@x.test", "Cleo", "Ahead", UserStatus.ACTIVE, Role.STUDENT), track, admin, TODAY.plusDays(10));
        cohorts.put(tenDays, first);
        cohorts.put(fiveDays, first);
        cohorts.put(ahead, second);
        String firstPath = endPath(track, first);

        MvcTestResult withoutDate = send(HttpMethod.POST, firstPath, "{\"outcome\": \"GRADUATED\"}", "admin");
        MvcTestResult withoutOutcome =
                send(HttpMethod.POST, firstPath, "{\"endDate\": \"%s\"}".formatted(TODAY), "admin");
        MvcTestResult afterToday = end(track, first, TODAY.plusDays(1), "GRADUATED", "admin");
        MvcTestResult beforeOneStart = end(track, first, TODAY.minusDays(7), "GRADUATED", "admin");
        MvcTestResult beforeToday = end(track, second, TODAY.minusDays(1), "GRADUATED", "admin");

        assertValidationProblem(withoutDate, "endDate");
        assertValidationProblem(withoutOutcome, "outcome");
        assertValidationProblem(afterToday, "endDate");
        assertValidationProblem(beforeOneStart, "endDate");
        assertValidationProblem(beforeToday, "endDate");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(read(list, "$.items[*].status")).containsOnly("ACTIVE").hasSize(3);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("COH-11.3 A cohort with no active enrollment is not ended")
    void aCohortWithNoActiveEnrollmentIsNotEnded() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID empty = cohorts.create(track, "Empty", START);
        UUID finished = cohorts.create(track, "Finished", START);
        UUID enrollment = enrollments.enroll(
                person("a@x.test", "Anna", "Ended", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, finished);
        enrollments.end(enrollment, LocalDate.of(2026, 11, 1), "WITHDRAWN", admin);

        MvcTestResult onEmpty = end(track, empty, TODAY, "GRADUATED", "clara");
        MvcTestResult onFinished = end(track, finished, TODAY, "GRADUATED", "clara");

        assertProblem(onEmpty, HttpStatus.CONFLICT, COHORT_NOT_ACTIVE);
        assertProblem(onFinished, HttpStatus.CONFLICT, COHORT_NOT_ACTIVE);
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(read(list, "$.items[*].endDate")).containsExactly("2026-11-01");
        assertThat(read(list, "$.items[*].outcome")).containsExactly("WITHDRAWN");
        assertThat(users.count("audit_log")).isZero();
    }

    private static String item(UUID enrollment) {
        return "$.items[?(@.id == '" + enrollment + "')]";
    }

    private static String endPath(UUID track, UUID cohort) {
        return "/api/v1/tracks/" + track + "/cohorts/" + cohort + "/end";
    }

    private MvcTestResult end(UUID track, UUID cohort, LocalDate endDate, String outcome, String caller) {
        return send(
                HttpMethod.POST,
                endPath(track, cohort),
                "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(endDate, outcome),
                caller);
    }

    private List<String> actions(String path) {
        MvcTestResult history = send(HttpMethod.GET, path, "", "admin");
        assertThat(history).hasStatusOk();
        return read(history, "$.items[*].action");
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

    private static List<String> read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    private static List<Integer> readInts(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    private static void assertValidationProblem(MvcTestResult result, String field) {
        assertProblem(result, HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .contains(field);
    }
}
