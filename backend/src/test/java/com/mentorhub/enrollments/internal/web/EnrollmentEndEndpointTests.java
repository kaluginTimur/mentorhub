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
 * Ending and returning an enrollment through the real chain. The center's date is fixed at {@link #TODAY}. Setup is
 * done in the database where a scenario starts from an ended enrollment; what a request changes is read back through
 * the API.
 */
@EndpointTest
class EnrollmentEndEndpointTests {

    static final URI ENROLLMENT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:enrollment-not-active");
    static final URI TRACK_ARCHIVED = URI.create("urn:mentorhub:problem:track-archived");
    static final URI STUDENT_ALREADY_ENROLLED = URI.create("urn:mentorhub:problem:student-already-enrolled");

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
    @DisplayName("ENR-16.1 A coordinator ends an enrollment on their track")
    void aCoordinatorEndsAnEnrollmentOnTheirTrack() {
        UUID clara = coordinator("clara@x.test", "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        cohorts.put(enrollment, cohort);
        enrollments.addMentor(enrollment, mentor, admin);

        MvcTestResult ended = end(enrollment, TODAY, "GRADUATED", "clara");

        assertThat(ended).hasStatusOk();
        assertThat(ended).bodyJson().extractingPath("$.id").isEqualTo(enrollment.toString());
        assertThat(ended).bodyJson().extractingPath("$.status").isEqualTo("ENDED");
        assertThat(ended).bodyJson().extractingPath("$.endDate").isEqualTo("2026-12-08");
        assertThat(ended).bodyJson().extractingPath("$.outcome").isEqualTo("GRADUATED");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list).hasStatusOk();
        assertThat(list).bodyJson().extractingPath("$.items[0].status").isEqualTo("ENDED");
        assertThat(list).bodyJson().extractingPath("$.items[0].endDate").isEqualTo("2026-12-08");
        assertThat(list).bodyJson().extractingPath("$.items[0].outcome").isEqualTo("GRADUATED");
        assertThat(list).bodyJson().extractingPath("$.items[0].cohort.id").isEqualTo(cohort.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].mentors")
                .asArray()
                .isEmpty();
        MvcTestResult history = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "clara");
        List<Map<String, Object>> trackEnded = entries(history, "TRACK_ENROLLMENT_ENDED");
        assertThat(trackEnded).hasSize(1);
        assertThat(mentorIds(trackEnded.get(0))).containsExactly(mentor.toString());
        MvcTestResult candidates =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollment-candidates", "", "clara");
        assertThat(candidates)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(student.toString());
        assertThat(enroll(track, student, "clara")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("ENR-16.2 An invalid end is rejected")
    void anInvalidEndIsRejected() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        String path = endPath(enrollment);

        MvcTestResult withoutDate = send(HttpMethod.POST, path, "{\"outcome\": \"GRADUATED\"}", "admin");
        MvcTestResult withoutOutcome = send(HttpMethod.POST, path, "{\"endDate\": \"2026-12-08\"}", "admin");
        MvcTestResult beforeStart = end(enrollment, START.minusDays(1), "GRADUATED", "admin");
        MvcTestResult afterToday = end(enrollment, TODAY.plusDays(1), "GRADUATED", "admin");

        assertValidationProblem(withoutDate, "endDate");
        assertValidationProblem(withoutOutcome, "outcome");
        assertValidationProblem(beforeStart, "endDate");
        assertValidationProblem(afterToday, "endDate");
        assertThat(statusOf(track, enrollment)).isEqualTo("ACTIVE");
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-16.3 An ended enrollment is not ended again")
    void anEndedEnrollmentIsNotEndedAgain() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID archived = tracks.active("SWE", "Software Engineering");
        UUID first = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID second = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), archived, admin, START);
        LocalDate endedOn = LocalDate.of(2026, 11, 1);
        enrollments.end(first, endedOn, "GRADUATED", admin);
        enrollments.end(second, endedOn, "GRADUATED", admin);
        jdbc.sql("update tracks set status = 'ARCHIVED' where id = :id")
                .param("id", archived)
                .update();

        MvcTestResult onActiveTrack = end(first, TODAY, "EXPELLED", "admin");
        MvcTestResult onArchivedTrack = end(second, TODAY, "EXPELLED", "admin");

        assertProblem(onActiveTrack, HttpStatus.CONFLICT, ENROLLMENT_NOT_ACTIVE);
        assertProblem(onArchivedTrack, HttpStatus.CONFLICT, TRACK_ARCHIVED);
        for (UUID[] pair : List.of(new UUID[] {track, first}, new UUID[] {archived, second})) {
            MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + pair[0] + "/enrollments", "", "admin");
            assertThat(list).bodyJson().extractingPath("$.items[0].endDate").isEqualTo("2026-11-01");
            assertThat(list).bodyJson().extractingPath("$.items[0].outcome").isEqualTo("GRADUATED");
        }
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-16.4 A coordinator ends and returns only on a track they coordinate")
    void aCoordinatorEndsAndReturnsOnlyOnATrackTheyCoordinate() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID elsewhere = coordinator("elsa@x.test", "elsa");
        tracks.addCoordinator(other, elsewhere);
        UUID removed = coordinator("rita@x.test", "rita");
        tracks.addCoordinator(track, removed);
        jdbc.sql("delete from track_coordinators where user_id = :user")
                .param("user", removed)
                .update();
        UUID active = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID ended = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        enrollments.end(ended, LocalDate.of(2026, 11, 1), "WITHDRAWN", admin);

        for (String caller : List.of("elsa", "rita")) {
            assertProblem(end(active, TODAY, "GRADUATED", caller), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
            assertProblem(giveBack(ended, caller), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        }

        assertThat(statusOf(track, active)).isEqualTo("ACTIVE");
        assertThat(statusOf(track, ended)).isEqualTo("ENDED");
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-16.6 An enrollment not started yet is ended from the current date")
    void anEnrollmentNotStartedYetIsEndedFromTheCurrentDate() {
        UUID clara = coordinator("clara@x.test", "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, TODAY.plusDays(10));

        MvcTestResult refused = end(enrollment, TODAY.minusDays(1), "WITHDRAWN", "clara");
        MvcTestResult ended = end(enrollment, TODAY, "WITHDRAWN", "clara");

        assertValidationProblem(refused, "endDate");
        assertThat(ended).hasStatusOk();
        assertThat(ended).bodyJson().extractingPath("$.status").isEqualTo("ENDED");
        assertThat(ended).bodyJson().extractingPath("$.endDate").isEqualTo("2026-12-08");
        assertThat(enroll(track, student, "clara")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("ENR-17.1 A coordinator returns an ended enrollment")
    void aCoordinatorReturnsAnEndedEnrollment() {
        UUID clara = coordinator("clara@x.test", "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID own = person("zed@x.test", "Zed", "Own", UserStatus.ACTIVE, Role.MENTOR);
        users.link(own, "zed");
        UUID viaCohort = person("cora@x.test", "Cora", "Cohort", UserStatus.ACTIVE, Role.MENTOR);
        users.link(viaCohort, "cora");
        tracks.addMentor(track, own);
        tracks.addMentor(track, viaCohort);
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, viaCohort, admin);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID other = enrollments.enroll(
                person("bo@x.test", "Bo", "Other", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, cohort);
        cohorts.put(other, cohort);
        assertThat(send(HttpMethod.PUT, "/api/v1/enrollments/" + enrollment + "/mentors/" + own, "", "admin"))
                .hasStatusOk();
        assertThat(end(enrollment, LocalDate.of(2026, 11, 1), "GRADUATED", "clara"))
                .hasStatusOk();

        MvcTestResult returned = giveBack(enrollment, "clara");

        assertThat(returned).hasStatusOk();
        assertThat(returned).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(returned).bodyJson().extractingPath("$.cohort.id").isEqualTo(cohort.toString());
        assertThat(body(returned)).doesNotContainKeys("endDate", "outcome");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '" + enrollment + "')].mentors[*].id")
                .asArray()
                .containsExactly(viaCohort.toString());
        MvcTestResult ofCohortMentor = send(HttpMethod.GET, "/api/v1/me/students", "", "cora");
        assertThat(ofCohortMentor)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .contains(enrollment.toString());
        MvcTestResult ofFormerMentor = send(HttpMethod.GET, "/api/v1/me/students", "", "zed");
        assertThat(ofFormerMentor)
                .bodyJson()
                .extractingPath("$.items")
                .asArray()
                .isEmpty();
    }

    @Test
    @DisplayName("ENR-17.2 A return is refused when the student studies elsewhere or the track is archived")
    void aReturnIsRefusedWhenTheStudentStudiesElsewhereOrTheTrackIsArchived() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID archived = tracks.active("OPS", "Operations");
        UUID busy = person("a@x.test", "Anna", "Busy", UserStatus.ACTIVE, Role.STUDENT);
        UUID first = enrollments.enroll(busy, track, admin, START);
        enrollments.end(first, LocalDate.of(2026, 10, 1), "WITHDRAWN", admin);
        enrollments.enroll(busy, other, admin, LocalDate.of(2026, 10, 2));
        UUID second = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), archived, admin, START);
        enrollments.end(second, LocalDate.of(2026, 10, 1), "GRADUATED", admin);
        jdbc.sql("update tracks set status = 'ARCHIVED' where id = :id")
                .param("id", archived)
                .update();

        MvcTestResult elsewhere = giveBack(first, "admin");
        MvcTestResult onArchivedTrack = giveBack(second, "admin");

        assertProblem(elsewhere, HttpStatus.CONFLICT, STUDENT_ALREADY_ENROLLED);
        assertProblem(onArchivedTrack, HttpStatus.CONFLICT, TRACK_ARCHIVED);
        assertThat(statusOf(track, first)).isEqualTo("ENDED");
        assertThat(statusOf(archived, second)).isEqualTo("ENDED");
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-17.3 Returning an active enrollment records nothing")
    void returningAnActiveEnrollmentRecordsNothing() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        MvcTestResult result = giveBack(enrollment, "admin");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(enrollment.toString());
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-17.7 An enrollment is returned whatever the student's status or roles")
    void anEnrollmentIsReturnedWhateverTheStudentsStatusOrRoles() {
        UUID clara = coordinator("clara@x.test", "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID student = person("d@x.test", "Dina", "Disabled", UserStatus.DISABLED);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.end(enrollment, LocalDate.of(2026, 11, 1), "EXPELLED", admin);

        MvcTestResult returned = giveBack(enrollment, "clara");

        assertThat(returned).hasStatusOk();
        assertThat(returned).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + student, "", "admin");
        assertThat(user).bodyJson().extractingPath("$.roles").asArray().containsExactly("STUDENT");
        assertThat(user).bodyJson().extractingPath("$.status").isEqualTo("DISABLED");
        assertThat(user).bodyJson().extractingPath("$.disabledReason").isEqualTo("SECURITY");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list).bodyJson().extractingPath("$.items[0].status").isEqualTo("ACTIVE");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].student.disabled")
                .isEqualTo(true);
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].student.studentRole")
                .isEqualTo(true);
    }

    @Test
    @DisplayName("ENR-6.4 Ending and returning an enrollment show in two histories")
    void endingAndReturningAnEnrollmentShowInTwoHistories() {
        UUID clara = coordinator("clara@x.test", "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID own = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID viaCohort = person("cora@x.test", "Cora", "Cohort", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, own);
        tracks.addMentor(track, viaCohort);
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, viaCohort, admin);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        UUID other = enrollments.enroll(
                person("bo@x.test", "Bo", "Other", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, cohort);
        cohorts.put(other, cohort);
        enrollments.addMentor(enrollment, own, admin);
        assertThat(end(enrollment, TODAY, "GRADUATED", "clara")).hasStatusOk();
        assertThat(giveBack(enrollment, "admin")).hasStatusOk();
        assertThat(send(
                        HttpMethod.PUT,
                        "/api/v1/tracks/" + track,
                        "{\"code\": \"QE\", \"name\": \"Quality Engineering\"}",
                        "admin"))
                .hasStatusOk();

        MvcTestResult onTrack = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "admin");
        MvcTestResult onStudent = send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");
        MvcTestResult onOwn = send(HttpMethod.GET, "/api/v1/users/" + own + "/history", "", "admin");
        MvcTestResult onViaCohort = send(HttpMethod.GET, "/api/v1/users/" + viaCohort + "/history", "", "admin");

        List<Map<String, Object>> trackEnded = entries(onTrack, "TRACK_ENROLLMENT_ENDED");
        assertThat(trackEnded).hasSize(1);
        assertThat(path(trackEnded.get(0), "actor", "id")).isEqualTo(clara.toString());
        assertThat(path(trackEnded.get(0), "user", "id")).isEqualTo(student.toString());
        assertThat(trackEnded.get(0)).containsEntry("endDate", "2026-12-08").containsEntry("outcome", "GRADUATED");
        assertThat(mentorIds(trackEnded.get(0))).containsExactlyInAnyOrder(own.toString(), viaCohort.toString());
        List<Map<String, Object>> trackReturned = entries(onTrack, "TRACK_ENROLLMENT_RETURNED");
        assertThat(trackReturned).hasSize(1);
        assertThat(path(trackReturned.get(0), "actor", "id")).isEqualTo(admin.toString());
        assertThat(path(trackReturned.get(0), "user", "id")).isEqualTo(student.toString());

        List<Map<String, Object>> userEnded = entries(onStudent, "USER_ENROLLMENT_ENDED");
        assertThat(userEnded).hasSize(1);
        assertThat(path(userEnded.get(0), "actor", "id")).isEqualTo(clara.toString());
        assertThat(userEnded.get(0)).containsEntry("endDate", "2026-12-08").containsEntry("outcome", "GRADUATED");
        assertThat(mentorIds(userEnded.get(0))).containsExactlyInAnyOrder(own.toString(), viaCohort.toString());
        assertOldTrack(userEnded.get(0), track);
        List<Map<String, Object>> userReturned = entries(onStudent, "USER_ENROLLMENT_RETURNED");
        assertThat(userReturned).hasSize(1);
        assertThat(path(userReturned.get(0), "actor", "id")).isEqualTo(admin.toString());
        assertOldTrack(userReturned.get(0), track);

        for (MvcTestResult onMentor : List.of(onOwn, onViaCohort)) {
            List<Map<String, Object>> mentorEnded = entries(onMentor, "USER_STUDENT_ENROLLMENT_ENDED");
            assertThat(mentorEnded).hasSize(1);
            Map<String, Object> entry = mentorEnded.get(0);
            assertThat(path(entry, "actor", "id")).isEqualTo(clara.toString());
            assertThat(path(entry, "user", "id")).isEqualTo(student.toString());
            assertOldTrack(entry, track);
            assertThat(path(entry, "cohort", "id")).isEqualTo(cohort.toString());
            assertThat(path(entry, "cohort", "name")).isEqualTo("Spring");
            assertThat(entry).containsEntry("endDate", "2026-12-08").containsEntry("outcome", "GRADUATED");
            assertThat(entries(onMentor, "USER_ENROLLMENT_RETURNED")).isEmpty();
            assertThat(entries(onMentor, "USER_STUDENT_REMOVED")).isEmpty();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> mentorIds(Map<String, Object> entry) {
        List<Map<String, Object>> mentors = (List<Map<String, Object>>) entry.get("mentors");
        if (mentors == null) {
            return List.of();
        }
        return mentors.stream().map(m -> (String) m.get("id")).toList();
    }

    private static void assertOldTrack(Map<String, Object> entry, UUID track) {
        assertThat(path(entry, "track", "id")).isEqualTo(track.toString());
        assertThat(path(entry, "track", "code")).isEqualTo("QA");
        assertThat(path(entry, "track", "name")).isEqualTo("Quality Assurance");
    }

    private String statusOf(UUID track, UUID enrollment) {
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(list).hasStatusOk();
        List<String> statuses = JsonPath.read(
                new String(list.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.items[?(@.id == '" + enrollment + "')].status");
        return statuses.get(0);
    }

    private static String endPath(UUID enrollment) {
        return "/api/v1/enrollments/" + enrollment + "/end";
    }

    private MvcTestResult end(UUID enrollment, LocalDate endDate, String outcome, String caller) {
        return send(
                HttpMethod.POST,
                endPath(enrollment),
                "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(endDate, outcome),
                caller);
    }

    private MvcTestResult giveBack(UUID enrollment, String caller) {
        return send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", caller);
    }

    private MvcTestResult enroll(UUID track, UUID student, String caller) {
        return send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/enrollments",
                "{\"studentId\": \"%s\", \"startDate\": \"2026-12-08\"}".formatted(student),
                caller);
    }

    private UUID coordinator(String email, String subject) {
        UUID id = person(email, "Co", "Ordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(id, subject);
        return id;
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

    private static Map<String, Object> body(MvcTestResult result) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), "$");
    }

    private static List<Map<String, Object>> entries(MvcTestResult history, String action) {
        return JsonPath.read(
                new String(history.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.items[?(@.action == '%s')]".formatted(action));
    }

    @SuppressWarnings("unchecked")
    private static Object path(Map<String, Object> entry, String object, String field) {
        Map<String, Object> inner = (Map<String, Object>) entry.get(object);
        return inner == null ? null : inner.get(field);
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
