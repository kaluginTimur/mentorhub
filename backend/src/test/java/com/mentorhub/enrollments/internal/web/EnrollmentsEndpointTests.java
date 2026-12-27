package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.mentorhub.enrollments.internal.TestCohorts;
import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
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
import java.util.stream.Stream;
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
 * Enrollments through the real chain: signed tokens, the gate, permissions expanded from stored roles, the services and
 * the database. Users, tracks and (where a scenario starts from one) enrollments are set up in the database; what a
 * request changes is read back through the API.
 */
@EndpointTest
class EnrollmentsEndpointTests {

    static final URI TRACK_ARCHIVED = URI.create("urn:mentorhub:problem:track-archived");
    static final URI STUDENT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:student-not-eligible");
    static final URI STUDENT_ALREADY_ENROLLED = URI.create("urn:mentorhub:problem:student-already-enrolled");
    static final URI COHORT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:cohort-not-eligible");

    static final LocalDate START = LocalDate.of(2026, 9, 1);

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

    // The 403 of a missing permission is what the stubs answer too, so the control at the end shows that the track's
    // enrollments are readable by a caller who holds the permission.
    @Test
    @DisplayName("ENR-1.1 Reading the enrollments of a track needs ENROLLMENTS_READ")
    void readingTheEnrollmentsOfATrackNeedsEnrollmentsRead() {
        UUID mentor = person("mentor@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mentor");
        UUID student = person("student@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        users.link(student, "student");
        UUID track = tracks.active("QA", "Quality Assurance");
        enrollments.enroll(student, track, admin, START);
        String path = "/api/v1/tracks/" + track + "/enrollments";

        assertProblem(send(HttpMethod.GET, path, "", "mentor"), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        assertProblem(send(HttpMethod.GET, path, "", "student"), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        assertProblem(
                send(HttpMethod.GET, path + "?mentor=" + mentor, "", "mentor"),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        assertProblem(
                send(HttpMethod.GET, path + "?mentor=" + student, "", "student"),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);

        MvcTestResult control = send(HttpMethod.GET, path, "", "admin");
        assertThat(control).hasStatusOk();
        assertThat(control)
                .bodyJson()
                .extractingPath("$.items[*].student.id")
                .asArray()
                .containsExactly(student.toString());
    }

    // The coordinator of the first track is refused on every operation of ENROLLMENTS_MANAGE by the stubs too, so the
    // controls (the coordinator's own track tells them they may enroll, and lists its candidates) keep the test honest.
    @Test
    @DisplayName("ENR-1.2 A coordinator enrolls only on a track they coordinate")
    void aCoordinatorEnrollsOnlyOnATrackTheyCoordinate() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID first = tracks.active("QA", "Quality Assurance");
        UUID second = tracks.active("SWE", "Software Engineering");
        tracks.addCoordinator(first, coordinator);

        assertThat(send(HttpMethod.GET, "/api/v1/tracks/" + first, "", "clara"))
                .bodyJson()
                .extractingPath("$.canEnroll")
                .isEqualTo(true);
        assertThat(send(HttpMethod.GET, "/api/v1/tracks/" + first + "/enrollment-candidates", "", "clara"))
                .hasStatusOk();

        assertProblem(
                send(HttpMethod.GET, "/api/v1/tracks/" + second + "/enrollment-candidates", "", "clara"),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        assertProblem(enroll(second, student, START, "clara"), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        int usersBefore = users.count("users");
        assertProblem(
                send(
                        HttpMethod.POST,
                        "/api/v1/tracks/" + second + "/new-students",
                        "{\"firstName\": \"Nina\", \"email\": \"nina@x.test\", \"startDate\": \"2026-09-01\"}",
                        "clara"),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        assertThat(users.count("users")).isEqualTo(usersBefore);
        assertThat(users.count("invitations")).isZero();

        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + second, "", "clara");
        assertThat(view).hasStatusOk();
        assertThat(view).bodyJson().extractingPath("$.canEnroll").isEqualTo(false);
        assertNoEnrollments(second);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-1.3 A coordinator removed from a track no longer enrolls on it")
    void aCoordinatorRemovedFromATrackNoLongerEnrollsOnIt() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, coordinator);
        String candidates = "/api/v1/tracks/" + track + "/enrollment-candidates";
        assertThat(send(HttpMethod.GET, candidates, "", "clara")).hasStatusOk();
        jdbc.sql("delete from track_coordinators where track_id = :track and user_id = :user")
                .param("track", track)
                .param("user", coordinator)
                .update();

        assertProblem(send(HttpMethod.GET, candidates, "", "clara"), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        assertProblem(enroll(track, student, START, "clara"), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);

        assertNoEnrollments(track);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-1.4 An unknown track is not found")
    void anUnknownTrackIsNotFound() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        tracks.addCoordinator(tracks.active("QA", "Quality Assurance"), coordinator);
        UUID unknown = UUID.randomUUID();
        String path = "/api/v1/tracks/" + unknown;

        for (String caller : List.of("admin", "clara")) {
            assertProblem(
                    send(HttpMethod.GET, path + "/enrollments", "", caller), HttpStatus.NOT_FOUND, Problems.NOT_FOUND);
            assertProblem(
                    send(HttpMethod.GET, path + "/enrollments?mentor=" + student, "", caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
            assertProblem(
                    send(HttpMethod.GET, path + "/enrollment-candidates", "", caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
            assertProblem(enroll(unknown, student, START, caller), HttpStatus.NOT_FOUND, Problems.NOT_FOUND);
            assertProblem(
                    send(
                            HttpMethod.POST,
                            path + "/new-students",
                            "{\"firstName\": \"Nina\", \"email\": \"nina@x.test\"," + " \"startDate\": \"2026-09-01\"}",
                            caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
            assertProblem(
                    send(HttpMethod.GET, path + "/mentor-candidates", "", caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
            assertProblem(
                    send(HttpMethod.PUT, path + "/mentors/" + student, "", caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
            assertProblem(
                    send(HttpMethod.DELETE, path + "/mentors/" + student, "", caller),
                    HttpStatus.NOT_FOUND,
                    Problems.NOT_FOUND);
        }
    }

    @Test
    @DisplayName("ENR-2.1 A coordinator enrolls a student on their track")
    void aCoordinatorEnrollsAStudentOnTheirTrack() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, coordinator);

        MvcTestResult result = enroll(track, student, START, "clara");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.id").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.student.id").isEqualTo(student.toString());
        assertThat(result).bodyJson().extractingPath("$.student.name").isEqualTo("Sam Student");
        assertThat(result).bodyJson().extractingPath("$.student.email").isEqualTo("sam@x.test");
        assertThat(result).bodyJson().extractingPath("$.startDate").isEqualTo("2026-09-01");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        assertThat(list).hasStatusOk();
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(jsonString(result, "$.id"));
    }

    @Test
    @DisplayName("ENR-2.2 An invalid enrollment is rejected")
    void anInvalidEnrollmentIsRejected() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.active("QA", "Quality Assurance");
        String path = "/api/v1/tracks/" + track + "/enrollments";

        MvcTestResult withoutStudent = send(HttpMethod.POST, path, "{\"startDate\": \"2026-09-01\"}", "admin");
        MvcTestResult withoutDate = send(HttpMethod.POST, path, "{\"studentId\": \"%s\"}".formatted(student), "admin");

        assertValidationProblem(withoutStudent, "studentId");
        assertValidationProblem(withoutDate, "startDate");
        assertNoEnrollments(track);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-2.3 Only an eligible user is enrolled")
    void onlyAnEligibleUserIsEnrolled() {
        UUID graduated = person("dina@x.test", "Dina", "Disabled", UserStatus.DISABLED, Role.STUDENT);
        users.disable(graduated, "GRADUATED");
        UUID security = person("sec@x.test", "Sec", "Security", UserStatus.DISABLED);
        UUID plain = person("pat@x.test", "Pat", "Plain", UserStatus.ACTIVE);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        enrollments.end(
                enrollments.enroll(security, other, admin, START), LocalDate.of(2026, 11, 1), "GRADUATED", admin);
        enrollments.end(enrollments.enroll(mentor, other, admin, START), LocalDate.of(2026, 11, 1), "WITHDRAWN", admin);

        for (UUID user : List.of(graduated, security, plain, mentor, UUID.randomUUID())) {
            assertProblem(enroll(track, user, START, "admin"), HttpStatus.CONFLICT, STUDENT_NOT_ELIGIBLE);
        }

        assertNoEnrollments(track);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-2.4 A student with an active enrollment is not enrolled again")
    void aStudentWithAnActiveEnrollmentIsNotEnrolledAgain() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID first = tracks.active("QA", "Quality Assurance");
        UUID second = tracks.active("SWE", "Software Engineering");
        enrollments.enroll(student, first, admin, START);

        assertProblem(enroll(second, student, START, "admin"), HttpStatus.CONFLICT, STUDENT_ALREADY_ENROLLED);
        assertProblem(enroll(first, student, START, "admin"), HttpStatus.CONFLICT, STUDENT_ALREADY_ENROLLED);

        MvcTestResult onFirst = send(HttpMethod.GET, "/api/v1/tracks/" + first + "/enrollments", "", "admin");
        assertThat(onFirst).hasStatusOk();
        assertThat(onFirst)
                .bodyJson()
                .extractingPath("$.items[*].student.id")
                .asArray()
                .containsExactly(student.toString());
        assertNoEnrollments(second);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-2.5 Nobody is enrolled on an archived track")
    void nobodyIsEnrolledOnAnArchivedTrack() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.archived("QA", "Quality Assurance");

        assertProblem(
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollment-candidates", "", "admin"),
                HttpStatus.CONFLICT,
                TRACK_ARCHIVED);
        assertProblem(enroll(track, student, START, "admin"), HttpStatus.CONFLICT, TRACK_ARCHIVED);

        assertNoEnrollments(track);
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("ENR-3.1 The candidates are the eligible students not enrolled")
    void theCandidatesAreTheEligibleStudentsNotEnrolled() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        tracks.addCoordinator(track, coordinator);
        UUID enrolled = person("enrolled@x.test", "Edna", "Enrolled", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(enrolled, other, admin, START);
        UUID candidate = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID graduated = person("dina@x.test", "Dina", "Disabled", UserStatus.DISABLED, Role.STUDENT);
        users.disable(graduated, "GRADUATED");
        person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollment-candidates", "", "clara");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(candidate.toString());
        assertThat(result).bodyJson().extractingPath("$.items[0].name").isEqualTo("Sam Student");
        assertThat(result).bodyJson().extractingPath("$.items[0].disabled").isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.items[0].studentRole").isEqualTo(true);
        assertThat(result).bodyJson().extractingPath("$.items[0].email").isEqualTo("sam@x.test");
        assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
    }

    @Test
    @DisplayName("ENR-3.2 The candidates are searched by name or email")
    void theCandidatesAreSearchedByNameOrEmail() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID first = person("first@x.test", "Alice", "Smith", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = person("zorro@x.test", "Boris", "Jones", UserStatus.ACTIVE, Role.STUDENT);
        person("third@x.test", "Clara", "Nolan", UserStatus.ACTIVE, Role.STUDENT);
        String path = "/api/v1/tracks/" + track + "/enrollment-candidates?q=";

        MvcTestResult byName = send(HttpMethod.GET, path + "lice", "", "admin");
        MvcTestResult byEmail = send(HttpMethod.GET, path + "ZORRO", "", "admin");

        assertThat(byName).hasStatusOk();
        assertThat(byName).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(first.toString());
        assertThat(byEmail).hasStatusOk();
        assertThat(byEmail).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(second.toString());
    }

    @Test
    @DisplayName("ENR-4.1 A coordinator of another track sees the enrollments with the marks")
    void aCoordinatorOfAnotherTrackSeesTheEnrollmentsWithTheMarks() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), coordinator);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID active = person("alice@x.test", "Alice", "Active", UserStatus.ACTIVE, Role.STUDENT);
        UUID disabled = person("boris@x.test", "Boris", "Disabled", UserStatus.DISABLED, Role.STUDENT);
        UUID withoutRole = person("clarice@x.test", "Clarice", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        // Enrolled in reverse order, so the order of the answer is the sorting's.
        enrollments.enroll(withoutRole, track, admin, START);
        enrollments.enroll(disabled, track, admin, START);
        enrollments.enroll(active, track, admin, START);

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].student.id")
                .asArray()
                .containsExactly(active.toString(), disabled.toString(), withoutRole.toString());
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].student.disabled")
                .asArray()
                .containsExactly(false, true, false);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].student.studentRole")
                .asArray()
                .containsExactly(true, true, false);
        assertThat(result).bodyJson().extractingPath("$.items[0].student.name").isEqualTo("Alice Active");
        assertThat(result).bodyJson().extractingPath("$.items[0].student.email").isEqualTo("alice@x.test");
        assertThat(result).bodyJson().extractingPath("$.items[0].startDate").isEqualTo("2026-09-01");
        assertThat(result).bodyJson().extractingPath("$.items[0].status").isEqualTo("ACTIVE");
        assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
    }

    @Test
    @DisplayName("ENR-4.5 A student who has not signed in yet is marked")
    void aStudentWhoHasNotSignedInYetIsMarked() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), coordinator);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mia");
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID fresh = person("nina@x.test", "Nina", "Newman", UserStatus.ACTIVE, Role.STUDENT);
        UUID signedIn = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        users.link(signedIn, "sam");
        enrollments.addMentor(enrollments.enroll(fresh, track, admin, START), mentor, admin);
        enrollments.addMentor(enrollments.enroll(signedIn, track, admin, START), mentor, admin);
        String listed = "$.items[?(@.student.signedIn == false)].student.id";
        String students = "/api/v1/me/students";

        MvcTestResult onTrack = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara");
        MvcTestResult mentored = send(HttpMethod.GET, students, "", "mia");

        for (MvcTestResult result : List.of(onTrack, mentored)) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath(listed).asArray().containsExactly(fresh.toString());
        }
        users.link(fresh, "nina");
        for (MvcTestResult result : List.of(
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "clara"),
                send(HttpMethod.GET, students, "", "mia"))) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath(listed).asArray().isEmpty();
            assertThat(result).bodyJson().extractingPath("$.items.length()").isEqualTo(2);
        }
    }

    @Test
    @DisplayName("ENR-15.2 The enrollments of a track are narrowed to those of one mentor")
    void theEnrollmentsOfATrackAreNarrowedToThoseOfOneMentor() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), coordinator);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID elsewhere = tracks.active("OPS", "Operations");
        UUID first = person("mia@x.test", "Mia", "First", UserStatus.ACTIVE, Role.MENTOR);
        UUID other = person("max@x.test", "Max", "Other", UserStatus.ACTIVE, Role.MENTOR);
        UUID alice = person("alice@x.test", "Alice", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID boris = person("boris@x.test", "Boris", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID cora = person("cora@x.test", "Cora", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID dan = person("dan@x.test", "Dan", "Student", UserStatus.ACTIVE, Role.STUDENT);
        // Enrolled in reverse order, so the order of the answer is the sorting's.
        UUID forCora = enrollments.enroll(cora, track, admin, START);
        UUID forBoris = enrollments.enroll(boris, track, admin, START);
        UUID forAlice = enrollments.enroll(alice, track, admin, START);
        enrollments.addMentor(forAlice, first, admin);
        enrollments.addMentor(forBoris, first, admin);
        enrollments.addMentor(forBoris, other, admin);
        enrollments.addMentor(forCora, other, admin);
        enrollments.addMentor(enrollments.enroll(dan, elsewhere, admin, START), first, admin);

        MvcTestResult result =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + first, "", "clara");

        assertThat(result).hasStatusOk();
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[*].student.id")
                .asArray()
                .containsExactly(alice.toString(), boris.toString());
        assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[1].mentors[*].id")
                .asArray()
                .containsExactlyInAnyOrder(first.toString(), other.toString());
    }

    @Test
    @DisplayName("ENR-15.3 A user who leads no student on the track narrows the list to nothing")
    void aUserWhoLeadsNoStudentOnTheTrackNarrowsTheListToNothing() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID elsewhere = tracks.active("SWE", "Software Engineering");
        UUID idle = person("idle@x.test", "Ida", "Idle", UserStatus.ACTIVE, Role.MENTOR);
        UUID away = person("away@x.test", "Abe", "Away", UserStatus.ACTIVE, Role.MENTOR);
        UUID alice = person("alice@x.test", "Alice", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID boris = person("boris@x.test", "Boris", "Student", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(alice, track, admin, START);
        tracks.addMentor(track, idle);
        enrollments.addMentor(enrollments.enroll(boris, elsewhere, admin, START), away, admin);

        for (UUID mentor : List.of(idle, away, UUID.randomUUID())) {
            MvcTestResult result =
                    send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + mentor, "", "admin");

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.items").asArray().isEmpty();
            assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
        }
    }

    @Test
    @DisplayName("ENR-5.1 A student sees their own enrollment and the track's coordinators")
    void aStudentSeesTheirOwnEnrollmentAndTheTracksCoordinators() {
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        users.link(student, "sam");
        UUID other = person("olga@x.test", "Olga", "Other", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID elsewhere = tracks.active("SWE", "Software Engineering");
        UUID active = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        jdbc.sql("update users set phone = '+77011234567' where id = :id")
                .param("id", active)
                .update();
        UUID disabled = person("dina@x.test", "Dina", "Disabled", UserStatus.DISABLED, Role.COORDINATOR);
        UUID demoted = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        for (UUID coordinator : List.of(active, disabled, demoted)) {
            tracks.addCoordinator(track, coordinator);
        }
        enrollments.enroll(student, track, admin, START);
        enrollments.enroll(other, elsewhere, admin, START);

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/me/enrollments", "", "sam");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.items").asArray().hasSize(1);
        assertThat(result).bodyJson().extractingPath("$.items[0].track.id").isEqualTo(track.toString());
        assertThat(result).bodyJson().extractingPath("$.items[0].track.code").isEqualTo("QA");
        assertThat(result).bodyJson().extractingPath("$.items[0].track.name").isEqualTo("Quality Assurance");
        assertThat(result).bodyJson().extractingPath("$.items[0].startDate").isEqualTo("2026-09-01");
        assertThat(result).bodyJson().extractingPath("$.items[0].status").isEqualTo("ACTIVE");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.items[0].coordinators")
                .isEqualTo(
                        List.of(Map.of("name", "Clara Coordinator", "email", "clara@x.test", "phone", "+77011234567")));
    }

    @Test
    @DisplayName("ENR-5.2 A user without an enrollment gets an empty answer")
    void aUserWithoutAnEnrollmentGetsAnEmptyAnswer() {
        UUID nobody = person("nobody@x.test", "Nina", "Nobody", UserStatus.ACTIVE);
        users.link(nobody, "nobody");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(student, tracks.active("QA", "Quality Assurance"), admin, START);

        MvcTestResult result = send(HttpMethod.GET, "/api/v1/me/enrollments", "", "nobody");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.items").asArray().isEmpty();
    }

    @Test
    @DisplayName("ENR-6.1 An enrollment shows in the track's and the student's history")
    void anEnrollmentShowsInTheTracksAndTheStudentsHistory() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID student = person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, coordinator);
        assertThat(enroll(track, student, START, "clara")).hasStatus(HttpStatus.CREATED);
        assertThat(send(
                        HttpMethod.PUT,
                        "/api/v1/tracks/" + track,
                        "{\"code\": \"QE\", \"name\": \"Quality Engineering\"}",
                        "admin"))
                .hasStatusOk();

        MvcTestResult trackHistory = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "admin");
        MvcTestResult userHistory = send(HttpMethod.GET, "/api/v1/users/" + student + "/history", "", "admin");

        assertThat(trackHistory).hasStatusOk();
        List<Map<String, Object>> onTrack = entries(trackHistory, "TRACK_STUDENT_ENROLLED");
        assertThat(onTrack).hasSize(1);
        assertThat(path(onTrack.get(0), "actor", "id")).isEqualTo(coordinator.toString());
        assertThat(path(onTrack.get(0), "user", "id")).isEqualTo(student.toString());
        assertThat(onTrack.get(0)).containsEntry("startDate", "2026-09-01");
        assertThat(userHistory).hasStatusOk();
        List<Map<String, Object>> onUser = entries(userHistory, "USER_ENROLLED");
        assertThat(onUser).hasSize(1);
        assertThat(path(onUser.get(0), "actor", "id")).isEqualTo(coordinator.toString());
        assertThat(onUser.get(0)).containsEntry("startDate", "2026-09-01");
        assertThat(path(onUser.get(0), "track", "id")).isEqualTo(track.toString());
        assertThat(path(onUser.get(0), "track", "code")).isEqualTo("QA");
        assertThat(path(onUser.get(0), "track", "name")).isEqualTo("Quality Assurance");
    }

    @Test
    @DisplayName("ENR-2.7 A student is enrolled into a cohort of the track")
    void aStudentIsEnrolledIntoACohortOfTheTrack() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID foreign = cohorts.create(other, "Foreign", START);
        UUID first = person("first@x.test", "Fiona", "First", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = person("second@x.test", "Sean", "Second", UserStatus.ACTIVE, Role.STUDENT);
        String path = "/api/v1/tracks/" + track + "/enrollments";

        MvcTestResult created = send(HttpMethod.POST, path, enrollBody(first, cohort), "admin");
        MvcTestResult inForeign = send(HttpMethod.POST, path, enrollBody(second, foreign), "admin");
        MvcTestResult inUnknown = send(HttpMethod.POST, path, enrollBody(second, UUID.randomUUID()), "admin");

        assertThat(created).hasStatus(HttpStatus.CREATED);
        String id = jsonString(created, "$.id");
        MvcTestResult narrowed = send(HttpMethod.GET, path + "?cohortId=" + cohort, "", "admin");
        assertThat(narrowed).hasStatusOk();
        assertThat(narrowed)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(id);
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "admin");
        assertThat(list).bodyJson().extractingPath("$.items[0].enrollmentCount").isEqualTo(1);
        MvcTestResult trackHistory = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "admin");
        MvcTestResult userHistory = send(HttpMethod.GET, "/api/v1/users/" + first + "/history", "", "admin");
        assertThat(trackHistory)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactly("TRACK_STUDENT_ENROLLED");
        List<Map<String, Object>> onTrack = entries(trackHistory, "TRACK_STUDENT_ENROLLED");
        assertThat(path(onTrack.get(0), "cohort", "id")).isEqualTo(cohort.toString());
        assertThat(path(onTrack.get(0), "cohort", "name")).isEqualTo("Spring");
        assertThat(userHistory)
                .bodyJson()
                .extractingPath("$.items[*].action")
                .asArray()
                .containsExactly("USER_ENROLLED");
        List<Map<String, Object>> onUser = entries(userHistory, "USER_ENROLLED");
        assertThat(path(onUser.get(0), "cohort", "id")).isEqualTo(cohort.toString());
        assertThat(path(onUser.get(0), "cohort", "name")).isEqualTo("Spring");
        assertProblem(inForeign, HttpStatus.CONFLICT, COHORT_NOT_ELIGIBLE);
        assertProblem(inUnknown, HttpStatus.CONFLICT, COHORT_NOT_ELIGIBLE);
        assertThat(narrowed).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
        assertThat(send(HttpMethod.GET, path, "", "admin"))
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(1);
        MvcTestResult secondHistory = send(HttpMethod.GET, "/api/v1/users/" + second + "/history", "", "admin");
        assertThat(secondHistory).bodyJson().extractingPath("$.items").asArray().isEmpty();
    }

    @Test
    @DisplayName("ENR-4.3 The enrollments of a track are narrowed to one cohort")
    void theEnrollmentsOfATrackAreNarrowedToOneCohort() {
        UUID elsewhere = person("eva@x.test", "Eva", "Elsewhere", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(elsewhere, "eva");
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID other = tracks.active("SWE", "Software Engineering");
        tracks.addCoordinator(other, elsewhere);
        UUID firstCohort = cohorts.create(track, "First", START);
        UUID secondCohort = cohorts.create(track, "Second", START);
        UUID foreign = cohorts.create(other, "Foreign", START);
        UUID e1 = enrollments.enroll(
                person("a@x.test", "Anna", "One", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID e2 = enrollments.enroll(
                person("b@x.test", "Boris", "Two", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID e3 = enrollments.enroll(
                person("c@x.test", "Cleo", "Three", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID e4 = enrollments.enroll(
                person("d@x.test", "Dan", "Four", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(e1, firstCohort);
        cohorts.put(e2, firstCohort);
        cohorts.put(e3, secondCohort);
        enrollments.addMentor(e1, mentor, admin);
        enrollments.addMentor(e3, mentor, admin);
        String path = "/api/v1/tracks/" + track + "/enrollments";

        MvcTestResult all = send(HttpMethod.GET, path, "", "eva");
        MvcTestResult inFirst = send(HttpMethod.GET, path + "?cohortId=" + firstCohort, "", "eva");
        MvcTestResult withMentor =
                send(HttpMethod.GET, path + "?cohortId=" + firstCohort + "&mentor=" + mentor, "", "eva");
        MvcTestResult inForeign = send(HttpMethod.GET, path + "?cohortId=" + foreign, "", "eva");
        MvcTestResult inUnknown = send(HttpMethod.GET, path + "?cohortId=" + UUID.randomUUID(), "", "eva");

        assertThat(all).hasStatusOk();
        assertThat(all)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactlyInAnyOrder(e1.toString(), e2.toString(), e3.toString(), e4.toString());
        assertThat(JsonPath.<List<String>>read(
                        new String(all.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                        "$.items[?(@.id == '" + e3 + "')].cohort.name"))
                .containsExactly("Second");
        assertThat(JsonPath.<List<Object>>read(
                        new String(all.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                        "$.items[?(@.id == '" + e4 + "')].cohort"))
                .containsExactly((Object) null);
        assertThat(inFirst).hasStatusOk();
        assertThat(inFirst)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactlyInAnyOrder(e1.toString(), e2.toString());
        assertThat(withMentor).hasStatusOk();
        assertThat(withMentor)
                .bodyJson()
                .extractingPath("$.items[*].id")
                .asArray()
                .containsExactly(e1.toString());
        assertThat(inForeign).hasStatusOk();
        assertThat(inForeign).bodyJson().extractingPath("$.items").asArray().isEmpty();
        assertThat(inUnknown).hasStatusOk();
        assertThat(inUnknown).bodyJson().extractingPath("$.items").asArray().isEmpty();
    }

    @Test
    @DisplayName("ENR-4.8 The enrollments of a track are searched by name or email")
    void theEnrollmentsOfATrackAreSearchedByNameOrEmail() {
        UUID coordinator = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), coordinator);
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID first = person("first@x.test", "Alice", "Smith", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = person("zorro@x.test", "Boris", "Jones", UserStatus.ACTIVE, Role.STUDENT);
        UUID third = person("third@x.test", "Cleo", "Nolan", UserStatus.ACTIVE, Role.STUDENT);
        enrollments.enroll(first, track, admin, START);
        enrollments.end(enrollments.enroll(second, track, admin, START), LocalDate.of(2026, 11, 1), "GRADUATED", admin);
        enrollments.enroll(third, track, admin, START);

        assertThat(listedStudents(track, "q=lic", "clara")).containsExactly(first.toString());
        assertThat(listedStudents(track, "q=orro", "clara")).containsExactly(second.toString());
    }

    @Test
    @DisplayName("ENR-4.9 The status, the cohort and the search narrow the enrollments together")
    void theStatusTheCohortAndTheSearchNarrowTheEnrollmentsTogether() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID active = person("one@x.test", "Alex", "Adams", UserStatus.ACTIVE, Role.STUDENT);
        UUID ended = person("two@x.test", "Alex", "Brown", UserStatus.ACTIVE, Role.STUDENT);
        UUID otherName = person("three@x.test", "Boris", "Clark", UserStatus.ACTIVE, Role.STUDENT);
        UUID withoutCohort = person("four@x.test", "Alex", "Davis", UserStatus.ACTIVE, Role.STUDENT);
        LocalDate end = LocalDate.of(2026, 11, 1);
        cohorts.put(enrollments.enroll(active, track, admin, START), cohort);
        UUID endedEnrollment = enrollments.enroll(ended, track, admin, START);
        cohorts.put(endedEnrollment, cohort);
        enrollments.end(endedEnrollment, end, "GRADUATED", admin);
        UUID otherNameEnrollment = enrollments.enroll(otherName, track, admin, START);
        cohorts.put(otherNameEnrollment, cohort);
        enrollments.end(otherNameEnrollment, end, "GRADUATED", admin);
        enrollments.end(enrollments.enroll(withoutCohort, track, admin, START), end, "WITHDRAWN", admin);

        assertThat(listedStudents(track, "status=ACTIVE", "admin")).containsExactly(active.toString());
        assertThat(listedStudents(track, "status=ENDED", "admin"))
                .containsExactlyInAnyOrder(ended.toString(), otherName.toString(), withoutCohort.toString());
        assertThat(listedStudents(track, "status=ENDED&cohortId=" + cohort + "&q=Alex", "admin"))
                .containsExactly(ended.toString());
    }

    @Test
    @DisplayName("ENR-4.10 The active enrollments come last in the order by the end date")
    void theActiveEnrollmentsComeLastInTheOrderByTheEndDate() {
        UUID track = tracks.active("QA", "Quality Assurance");
        // The active ones are first by name, and the ended ones are in neither date order by name.
        UUID activeFirst = person("anna@x.test", "Anna", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID activeSecond = person("boris@x.test", "Boris", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID earliest = person("cleo@x.test", "Cleo", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID latestFirst = person("dina@x.test", "Dina", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID latestSecond = person("emil@x.test", "Emil", "Student", UserStatus.ACTIVE, Role.STUDENT);
        // Enrolled in reverse order, so the order of one date is the names'.
        enrollments.end(
                enrollments.enroll(latestSecond, track, admin, START), LocalDate.of(2026, 11, 1), "GRADUATED", admin);
        enrollments.end(
                enrollments.enroll(latestFirst, track, admin, START), LocalDate.of(2026, 11, 1), "GRADUATED", admin);
        enrollments.end(
                enrollments.enroll(earliest, track, admin, START), LocalDate.of(2026, 10, 1), "WITHDRAWN", admin);
        enrollments.enroll(activeSecond, track, admin, START);
        enrollments.enroll(activeFirst, track, admin, START);

        assertThat(listedStudents(track, "sort=END_DATE&direction=DESC", "admin"))
                .containsExactly(
                        latestFirst.toString(),
                        latestSecond.toString(),
                        earliest.toString(),
                        activeFirst.toString(),
                        activeSecond.toString());
        assertThat(listedStudents(track, "sort=END_DATE&direction=ASC", "admin"))
                .containsExactly(
                        earliest.toString(),
                        latestFirst.toString(),
                        latestSecond.toString(),
                        activeFirst.toString(),
                        activeSecond.toString());
    }

    @Test
    @DisplayName("ENR-4.11 The order applies to the whole list, in either direction")
    void theOrderAppliesToTheWholeListInEitherDirection() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID anna = person("anna@x.test", "Anna", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID boris = person("boris@x.test", "Boris", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID cleo = person("cleo@x.test", "Cleo", "Student", UserStatus.ACTIVE, Role.STUDENT);
        UUID dan = person("dan@x.test", "Dan", "Student", UserStatus.ACTIVE, Role.STUDENT);
        // Anna and Boris started on one day, between Dan and Cleo.
        enrollments.enroll(boris, track, admin, START);
        enrollments.enroll(anna, track, admin, START);
        enrollments.enroll(cleo, track, admin, START.plusDays(7));
        enrollments.enroll(dan, track, admin, START.minusDays(7));

        assertThat(listedOnTwoPages(track, "sort=START_DATE&direction=DESC"))
                .containsExactly(cleo.toString(), anna.toString(), boris.toString(), dan.toString());
        assertThat(listedOnTwoPages(track, "sort=START_DATE&direction=ASC"))
                .containsExactly(dan.toString(), anna.toString(), boris.toString(), cleo.toString());
        assertThat(listedOnTwoPages(track, "sort=STUDENT&direction=DESC"))
                .containsExactly(dan.toString(), cleo.toString(), boris.toString(), anna.toString());
    }

    private List<String> listedStudents(UUID track, String query, String caller) {
        MvcTestResult result = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?" + query, "", caller);
        assertThat(result).hasStatusOk();
        return JsonPath.read(
                new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.items[*].student.id");
    }

    private List<String> listedOnTwoPages(UUID track, String order) {
        return Stream.of(0, 1)
                .flatMap(page -> listedStudents(track, order + "&size=2&page=" + page, "admin").stream())
                .toList();
    }

    private static String enrollBody(UUID student, UUID cohort) {
        return "{\"studentId\": \"%s\", \"startDate\": \"2026-09-01\", \"cohortId\": \"%s\"}"
                .formatted(student, cohort);
    }

    private UUID person(String email, String firstName, String lastName, UserStatus status, Role... roles) {
        UUID id = users.create(email, status, roles);
        users.rename(id, firstName, lastName);
        return id;
    }

    private MvcTestResult enroll(UUID track, UUID student, LocalDate startDate, String caller) {
        return send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/enrollments",
                "{\"studentId\": \"%s\", \"startDate\": \"%s\"}".formatted(student, startDate),
                caller);
    }

    private void assertNoEnrollments(UUID track) {
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "admin");
        assertThat(list).hasStatusOk();
        assertThat(list).bodyJson().extractingPath("$.items").asArray().isEmpty();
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

    private static String jsonString(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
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
