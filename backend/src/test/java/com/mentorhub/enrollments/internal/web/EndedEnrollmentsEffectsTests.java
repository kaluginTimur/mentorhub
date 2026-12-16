package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.enrollments.internal.TestCohorts;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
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
 * What an ended enrollment does and does not grant, through the real chain. Enrollments are ended in the database, so
 * these tests do not depend on the end operation; what they read goes through the API.
 */
@EndpointTest
class EndedEnrollmentsEffectsTests {

    static final URI ENROLLMENT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:enrollment-not-active");
    static final URI TRACK_ARCHIVED = URI.create("urn:mentorhub:problem:track-archived");
    static final URI ENROLLMENT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:enrollment-not-eligible");
    static final URI COHORT_NOT_EMPTY = URI.create("urn:mentorhub:problem:cohort-not-empty");

    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final LocalDate ENDED_ON = LocalDate.of(2026, 10, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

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
    }

    @Test
    @DisplayName("ENR-5.5 A student sees their ended enrollments without mentors")
    void aStudentSeesTheirEndedEnrollmentsWithoutMentors() {
        // A second role keeps the student's access when the end closes the study (ENR-18.2).
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT, Role.MENTOR);
        users.link(student, "sam");
        UUID qa = tracks.active("QA", "Quality Assurance");
        UUID swe = tracks.active("SWE", "Software Engineering");
        UUID ops = tracks.active("OPS", "Operations");
        UUID viaCohort = person("cora@x.test", "Cora", "Cohort", UserStatus.ACTIVE, Role.MENTOR);
        UUID own = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(qa, own);
        UUID cohort = cohorts.create(qa, "Spring", START);
        cohorts.addMentor(cohort, viaCohort, admin);
        UUID first = enrollments.enroll(student, qa, admin, START);
        UUID stays = enrollments.enroll(
                person("bo@x.test", "Bo", "Stays", UserStatus.ACTIVE, Role.STUDENT), qa, admin, START);
        cohorts.put(first, cohort);
        cohorts.put(stays, cohort);
        assertThat(send(HttpMethod.PUT, "/api/v1/enrollments/" + first + "/mentors/" + own, "", "admin"))
                .hasStatusOk();
        assertThat(endAsAdmin(first, "2026-10-01", "GRADUATED")).hasStatusOk();
        UUID second = enrollments.enroll(student, swe, admin, START);
        enrollments.end(second, LocalDate.of(2026, 11, 1), "WITHDRAWN", admin);
        UUID active = enrollments.enroll(student, ops, admin, LocalDate.of(2026, 11, 2));

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/me/enrollments", "", "sam");

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(active.toString(), second.toString(), first.toString());
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].status")
                .asArray()
                .containsExactly("ACTIVE", "ENDED", "ENDED");
        assertThat(result).bodyJson().extractingPath("$.items[1].endDate").isEqualTo("2026-11-01");
        assertThat(result).bodyJson().extractingPath("$.items[1].outcome").isEqualTo("WITHDRAWN");
        assertThat(result).bodyJson().extractingPath("$.items[2].endDate").isEqualTo("2026-10-01");
        assertThat(result).bodyJson().extractingPath("$.items[2].outcome").isEqualTo("GRADUATED");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[1].mentors")
                .asArray()
                .isEmpty();
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[2].mentors")
                .asArray()
                .isEmpty();
    }

    @Test
    @DisplayName("ENR-9.6 An ended enrollment gets no mentor")
    void anEndedEnrollmentGetsNoMentor() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID own = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID candidate = person("cand@x.test", "Cand", "Idate", UserStatus.ACTIVE, Role.MENTOR);
        UUID stranger = person("eve@x.test", "Eve", "Stranger", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, own);
        tracks.addMentor(track, candidate);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        assertThat(send(HttpMethod.PUT, "/api/v1/enrollments/" + enrollment + "/mentors/" + own, "", "admin"))
                .hasStatusOk();
        assertThat(endAsAdmin(enrollment, "2026-10-01", "GRADUATED")).hasStatusOk();
        int recorded = users.count("audit_log");
        String base = "/api/v1/enrollments/" + enrollment;

        assertRefused(base, candidate, own, stranger, ENROLLMENT_NOT_ACTIVE);
        jdbc.sql("update tracks set status = 'ARCHIVED' where id = :id")
                .param("id", track)
                .update();
        assertRefused(base, candidate, own, stranger, TRACK_ARCHIVED);

        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].mentors")
                .asArray()
                .isEmpty();
        assertThat(users.count("audit_log")).isEqualTo(recorded);
    }

    @Test
    @DisplayName("ENR-11.4 A mentor no longer sees the students whose enrollment ended")
    void aMentorNoLongerSeesTheStudentsWhoseEnrollmentEnded() {
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mia");
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, mentor, admin);
        UUID direct = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        enrollments.addMentor(direct, mentor, admin);
        UUID firstInCohort = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID secondInCohort = enrollments.enroll(
                person("c@x.test", "Cleo", "Three", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(firstInCohort, cohort);
        cohorts.put(secondInCohort, cohort);
        enrollments.end(direct, ENDED_ON, "GRADUATED", admin);
        enrollments.end(firstInCohort, ENDED_ON, "EXPELLED", admin);

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/me/students", "", "mia");

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(secondInCohort.toString());
        assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
    }

    @Test
    @DisplayName("ENR-13.10 A mentor whose students have all finished leaves the track")
    void aMentorWhoseStudentsHaveAllFinishedLeavesTheTrack() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, mentor, admin);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, cohort);
        enrollments.addMentor(enrollment, mentor, admin);
        assertThat(endAsAdmin(enrollment, "2026-10-01", "GRADUATED")).hasStatusOk();
        int recorded = users.count("audit_log");

        MvcTestResult removed = send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + mentor, "", "admin");

        assertThat(removed).hasStatusOk();
        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "admin");
        assertThat(view).bodyJson().extractingPath("$.mentors").asArray().isEmpty();
        assertThat(users.count("audit_log")).isEqualTo(recorded + 2);
        assertThat(jdbc.sql("select count(*) from audit_log where action in"
                                + " ('TRACK_MENTOR_REMOVED', 'USER_TRACK_MENTOR_REMOVED')")
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
        MvcTestResult cohortList = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "admin");
        assertThat(cohortList)
                .bodyJson()
                .extractingPath("$.items[0].mentors")
                .asArray()
                .isEmpty();
        MvcTestResult led =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + mentor, "", "admin");
        assertThat(led).hasStatusOk();
        assertThat(led).bodyJson().extractingPath("$.items").asArray().isEmpty();
    }

    @Test
    @DisplayName("ENR-15.5 The ended enrollments of a mentor are neither listed nor counted")
    void theEndedEnrollmentsOfAMentorAreNeitherListedNorCounted() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID first = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID second = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        enrollments.addMentor(first, mentor, admin);
        enrollments.addMentor(second, mentor, admin);
        assertThat(endAsAdmin(first, "2026-10-01", "GRADUATED")).hasStatusOk();

        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "clara");
        MvcTestResult list =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + mentor, "", "clara");

        assertThat(view).hasStatusOk();
        assertThat(view).bodyJson().extractingPath("$.mentors[0].students").isEqualTo(1);
        assertThat(list).hasStatusOk();
        assertThat(list).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(second.toString());
    }

    @Test
    @DisplayName("COH-3.4 An ended enrollment stays in its cohort")
    void anEndedEnrollmentStaysInItsCohort() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID first = cohorts.create(track, "First", START);
        UUID second = cohorts.create(track, "Second", START);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, first);
        enrollments.end(enrollment, ENDED_ON, "GRADUATED", admin);
        String base = "/api/v1/tracks/" + track + "/cohorts/";

        MvcTestResult added = send(
                HttpMethod.POST,
                base + second + "/enrollments",
                "{\"enrollmentIds\": [\"%s\"]}".formatted(enrollment),
                "admin");
        MvcTestResult takenOut = send(HttpMethod.DELETE, base + first + "/enrollments/" + enrollment, "", "admin");
        MvcTestResult deleted = send(HttpMethod.DELETE, base + first, "", "admin");

        assertProblem(added, HttpStatus.CONFLICT, ENROLLMENT_NOT_ELIGIBLE);
        assertProblem(takenOut, HttpStatus.CONFLICT, ENROLLMENT_NOT_ELIGIBLE);
        assertProblem(deleted, HttpStatus.CONFLICT, COHORT_NOT_EMPTY);
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(list).bodyJson().extractingPath("$.items[0].cohort.id").isEqualTo(first.toString());
        assertThat(users.count("audit_log")).isZero();
    }

    private void assertRefused(String base, UUID candidate, UUID own, UUID stranger, URI type) {
        assertProblem(send(HttpMethod.GET, base + "/mentor-candidates", "", "admin"), HttpStatus.CONFLICT, type);
        assertProblem(send(HttpMethod.PUT, base + "/mentors/" + candidate, "", "admin"), HttpStatus.CONFLICT, type);
        assertProblem(send(HttpMethod.PUT, base + "/mentors/" + own, "", "admin"), HttpStatus.CONFLICT, type);
        assertProblem(send(HttpMethod.DELETE, base + "/mentors/" + own, "", "admin"), HttpStatus.CONFLICT, type);
        assertProblem(send(HttpMethod.DELETE, base + "/mentors/" + stranger, "", "admin"), HttpStatus.CONFLICT, type);
    }

    private MvcTestResult endAsAdmin(UUID enrollment, String endDate, String outcome) {
        return send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + enrollment + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(endDate, outcome),
                "admin");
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
