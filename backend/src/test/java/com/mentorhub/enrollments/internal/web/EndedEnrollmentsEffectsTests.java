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
import java.util.List;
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
    @DisplayName("ENR-5.5 A student sees their ended enrollments with their mentors")
    void aStudentSeesTheirEndedEnrollmentsWithTheirMentors() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        users.link(student, "sam");
        UUID qa = tracks.active("QA", "Quality Assurance");
        UUID swe = tracks.active("SWE", "Software Engineering");
        UUID ops = tracks.active("OPS", "Operations");
        UUID viaCohort = person("cora@x.test", "Cora", "Cohort", UserStatus.ACTIVE, Role.MENTOR);
        UUID own = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID cohort = cohorts.create(qa, "Spring", START);
        cohorts.addMentor(cohort, viaCohort, admin);
        UUID first = enrollments.enroll(student, qa, admin, START);
        cohorts.put(first, cohort);
        enrollments.addMentor(first, own, admin);
        enrollments.end(first, LocalDate.of(2026, 10, 1), "GRADUATED", admin);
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
                .extractingPath("$.items[2].mentors[*].email")
                .asArray()
                .containsExactlyInAnyOrder("cora@x.test", "mia@x.test");
    }

    @Test
    @DisplayName("ENR-9.6 The mentors of an ended enrollment are not changed")
    void theMentorsOfAnEndedEnrollmentAreNotChanged() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID own = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID candidate = person("cand@x.test", "Cand", "Idate", UserStatus.ACTIVE, Role.MENTOR);
        UUID stranger = person("eve@x.test", "Eve", "Stranger", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, own);
        tracks.addMentor(track, candidate);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.addMentor(enrollment, own, admin);
        enrollments.end(enrollment, ENDED_ON, "GRADUATED", admin);
        String base = "/api/v1/enrollments/" + enrollment;

        assertRefused(base, candidate, own, stranger, ENROLLMENT_NOT_ACTIVE);
        jdbc.sql("update tracks set status = 'ARCHIVED' where id = :id")
                .param("id", track)
                .update();
        assertRefused(base, candidate, own, stranger, TRACK_ARCHIVED);

        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[0].mentors[*].id")
                .asArray()
                .containsExactly(own.toString());
        assertThat(users.count("audit_log")).isZero();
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
    @DisplayName(
            "ENR-13.10 A mentor whose students have all finished leaves the track and stays recorded as their mentor")
    void aMentorWhoseStudentsHaveAllFinishedLeavesTheTrackAndStaysRecordedAsTheirMentor() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        enrollments.addMentor(enrollment, mentor, admin);
        enrollments.end(enrollment, ENDED_ON, "GRADUATED", admin);

        MvcTestResult removed = send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + mentor, "", "admin");

        assertThat(removed).hasStatusOk();
        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "admin");
        assertThat(view).bodyJson().extractingPath("$.mentors").asArray().isEmpty();
        MvcTestResult history = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "admin");
        assertThat(history)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactly("TRACK_MENTOR_REMOVED");
        String path = "/api/v1/tracks/" + track + "/enrollments";
        for (String uri : List.of(path, path + "?mentor=" + mentor)) {
            MvcTestResult list = send(HttpMethod.GET, uri, "", "admin");
            assertThat(list).hasStatusOk();
            assertThat(list)
                    .bodyJson()
                    .extractingPath("$.items[*].id")
                    .asArray()
                    .containsExactly(enrollment.toString());
            assertThat(list)
                    .bodyJson()
                    .extractingPath("$.items[0].mentors[*].id")
                    .asArray()
                    .containsExactly(mentor.toString());
        }
    }

    @Test
    @DisplayName("ENR-15.5 The ended enrollments of a mentor are listed but not counted")
    void theEndedEnrollmentsOfAMentorAreListedButNotCounted() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID cohort = cohorts.create(track, "Spring", START);
        cohorts.addMentor(cohort, mentor, admin);
        UUID endedDirect = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID active = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID endedInCohort = enrollments.enroll(
                person("c@x.test", "Cleo", "Three", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        enrollments.addMentor(endedDirect, mentor, admin);
        enrollments.addMentor(active, mentor, admin);
        cohorts.put(endedInCohort, cohort);
        enrollments.end(endedDirect, ENDED_ON, "GRADUATED", admin);
        enrollments.end(endedInCohort, ENDED_ON, "EXPELLED", admin);

        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "clara");
        MvcTestResult list =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + mentor, "", "clara");

        assertThat(view).hasStatusOk();
        assertThat(view).bodyJson().extractingPath("$.mentors[0].students").isEqualTo(1);
        assertThat(list).hasStatusOk();
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(endedDirect.toString(), active.toString(), endedInCohort.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[*].status")
                .asArray()
                .containsExactly("ENDED", "ACTIVE", "ENDED");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[*].outcome")
                .asArray()
                .contains("GRADUATED", "EXPELLED");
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
