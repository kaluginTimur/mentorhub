package com.mentorhub.enrollments.internal.web;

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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Parallel ends and returns through the real chain: never a server error, never an inconsistent state. */
@EndpointTest
class EnrollmentEndConcurrencyTests {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final String NOT_ACTIVE = "urn:mentorhub:problem:enrollment-not-active";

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
    UUID student;
    UUID track;

    @BeforeEach
    void setUp() {
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        admin = users.create("anna@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "anna");
        users.link(users.create("boris@x.test", UserStatus.ACTIVE, Role.ADMIN), "boris");
        student = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        track = tracks.active("QA", "Quality Assurance");
        clock.fixDate(TODAY);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    @RepeatedTest(5)
    @DisplayName("ENR-16.5 Parallel ends of one enrollment end it once")
    void parallelEndsOfOneEnrollmentEndItOnce() throws Exception {
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        List<MvcTestResult> results =
                inParallel(() -> end(enrollment, "GRADUATED", "anna"), () -> end(enrollment, "EXPELLED", "boris"));

        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).sorted().toList();
        assertThat(statuses).containsExactly(200, 409);
        MvcTestResult succeeded = results.get(0).getResponse().getStatus() == 200 ? results.get(0) : results.get(1);
        MvcTestResult refused = results.get(0) == succeeded ? results.get(1) : results.get(0);
        assertThat(refused).bodyJson().extractingPath("$.type").isEqualTo(NOT_ACTIVE);
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "anna");
        assertThat(list).bodyJson().extractingPath("$.items[0].outcome").isEqualTo(read(succeeded, "$.outcome"));
        assertThat(actions("/api/v1/tracks/" + track + "/history")).containsExactly("TRACK_ENROLLMENT_ENDED");
        assertThat(actions("/api/v1/users/" + student + "/history"))
                .containsExactlyInAnyOrder("USER_ENROLLMENT_ENDED", "USER_ROLES_CHANGED", "USER_DISABLED");
    }

    @RepeatedTest(10)
    @DisplayName("ENR-16.7 An end at the moment of an assignment never leaves an ended enrollment with a new mentor")
    void anEndAtTheMomentOfAnAssignmentNeverLeavesAnEndedEnrollmentWithANewMentor() throws Exception {
        UUID mentor = users.create("mia@x.test", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        List<MvcTestResult> results = inParallel(
                () -> end(enrollment, "GRADUATED", "anna"),
                () -> send(HttpMethod.PUT, "/api/v1/enrollments/" + enrollment + "/mentors/" + mentor, "", "boris"));

        MvcTestResult ending = results.get(0);
        MvcTestResult assignment = results.get(1);
        assertThat(ending.getResponse().getStatus()).isEqualTo(200);
        int assigned = assignment.getResponse().getStatus();
        assertThat(assigned).isIn(200, 409);
        if (assigned == 409) {
            assertThat(assignment).bodyJson().extractingPath("$.type").isEqualTo(NOT_ACTIVE);
        }
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "anna");
        List<String> mentors = read(list, "$.items[0].mentors[*].id");
        List<String> onTrack = actions("/api/v1/tracks/" + track + "/history");
        List<String> onStudent = actions("/api/v1/users/" + student + "/history");
        if (assigned == 200) {
            assertThat(mentors).containsExactly(mentor.toString());
            assertThat(onTrack).containsOnlyOnce("TRACK_ENROLLMENT_MENTOR_ASSIGNED");
            assertThat(onStudent).containsOnlyOnce("USER_MENTOR_ASSIGNED");
        } else {
            assertThat(mentors).isEmpty();
            assertThat(onTrack).doesNotContain("TRACK_ENROLLMENT_MENTOR_ASSIGNED");
            assertThat(onStudent).doesNotContain("USER_MENTOR_ASSIGNED");
        }
    }

    @RepeatedTest(10)
    @DisplayName("ENR-17.4 A return at the moment of an enrollment never leaves two active enrollments")
    void aReturnAtTheMomentOfAnEnrollmentNeverLeavesTwoActiveEnrollments() throws Exception {
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.end(enrollment, LocalDate.of(2026, 11, 1), "WITHDRAWN", admin);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", "anna"),
                () -> send(
                        HttpMethod.POST,
                        "/api/v1/tracks/" + other + "/enrollments",
                        "{\"studentId\": \"%s\", \"startDate\": \"2026-12-08\"}".formatted(student),
                        "boris"));

        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).sorted().toList();
        assertThat(statuses).hasSize(2);
        assertThat(statuses.get(0)).isIn(200, 201);
        assertThat(statuses.get(1)).isEqualTo(409);
        MvcTestResult refused = results.stream()
                .filter(r -> r.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(refused)
                .bodyJson()
                .extractingPath("$.type")
                .isEqualTo("urn:mentorhub:problem:student-already-enrolled");
        int active = 0;
        for (UUID t : List.of(track, other)) {
            MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + t + "/enrollments", "", "anna");
            active += this.<List<String>>read(list, "$.items[?(@.status == 'ACTIVE')].id")
                    .size();
        }
        assertThat(active).isEqualTo(1);
    }

    @RepeatedTest(10)
    @DisplayName("ENR-17.5 A return at the moment of a removal from the track never leaves an active enrollment with a"
            + " mentor from outside the track")
    void aReturnAtTheMomentOfARemovalNeverLeavesAMentorFromOutsideTheTrack() throws Exception {
        UUID mentor = users.create("mia@x.test", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.addMentor(enrollment, mentor, admin);
        enrollments.end(enrollment, LocalDate.of(2026, 11, 1), "GRADUATED", admin);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", "anna"),
                () -> send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + mentor, "", "boris"));

        for (MvcTestResult result : results) {
            assertThat(result.getResponse().getStatus()).isLessThan(500);
        }
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "anna");
        assertThat(list).bodyJson().extractingPath("$.items[0].status").isEqualTo("ACTIVE");
        List<String> onEnrollment = read(list, "$.items[0].mentors[*].id");
        List<String> onTrack = read(send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "anna"), "$.mentors[*].id");
        assertThat(onTrack).isEqualTo(onEnrollment);
    }

    @RepeatedTest(10)
    @DisplayName("ENR-17.6 A return at the moment of archiving never leaves an active enrollment on an archived track")
    void aReturnAtTheMomentOfArchivingNeverLeavesAnActiveEnrollmentOnAnArchivedTrack() throws Exception {
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.end(enrollment, LocalDate.of(2026, 11, 1), "GRADUATED", admin);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/return", "", "anna"),
                () -> send(HttpMethod.POST, "/api/v1/tracks/" + track + "/archive", "", "boris"));

        MvcTestResult returned = results.get(0);
        MvcTestResult archived = results.get(1);
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "anna");
        String status = read(list, "$.items[0].status");
        String trackStatus = read(send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "anna"), "$.status");
        if (returned.getResponse().getStatus() == 200) {
            assertThat(archived.getResponse().getStatus()).isEqualTo(409);
            assertThat(archived)
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:track-has-active-enrollments");
            assertThat(trackStatus).isEqualTo("ACTIVE");
            assertThat(status).isEqualTo("ACTIVE");
        } else {
            assertThat(returned.getResponse().getStatus()).isEqualTo(409);
            assertThat(returned).bodyJson().extractingPath("$.type").isEqualTo("urn:mentorhub:problem:track-archived");
            assertThat(archived.getResponse().getStatus()).isEqualTo(200);
            assertThat(trackStatus).isEqualTo("ARCHIVED");
            assertThat(status).isEqualTo("ENDED");
        }
    }

    @RepeatedTest(10)
    @DisplayName("ENR-18.5 An end and a return of one student at the same moment never leave them locked out")
    void anEndAndAReturnOfOneStudentAtTheSameMomentNeverLeaveThemLockedOut() throws Exception {
        UUID other = tracks.active("SWE", "Software Engineering");
        UUID ended = enrollments.enroll(student, other, admin, LocalDate.of(2026, 1, 1));
        enrollments.end(ended, LocalDate.of(2026, 6, 1), "GRADUATED", admin);
        UUID active = enrollments.enroll(student, track, admin, START);

        List<MvcTestResult> results = inParallel(
                () -> end(active, "GRADUATED", "anna"),
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + ended + "/return", "", "boris"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        int returned = results.get(1).getResponse().getStatus();
        assertThat(returned).isIn(200, 409);
        if (returned == 409) {
            assertThat(results.get(1))
                    .bodyJson()
                    .extractingPath("$.type")
                    .isEqualTo("urn:mentorhub:problem:student-already-enrolled");
        }
        MvcTestResult user = send(HttpMethod.GET, "/api/v1/users/" + student, "", "anna");
        if (returned == 200) {
            assertThat(this.<String>read(user, "$.status")).isEqualTo("ACTIVE");
            assertThat(this.<List<String>>read(user, "$.roles")).containsExactly("STUDENT");
        } else {
            assertThat(this.<String>read(user, "$.status")).isEqualTo("DISABLED");
            assertThat(this.<String>read(user, "$.disabledReason")).isEqualTo("GRADUATED");
            assertThat(this.<List<String>>read(user, "$.roles")).isEmpty();
        }
    }

    private List<String> actions(String path) {
        MvcTestResult history = send(HttpMethod.GET, path, "", "anna");
        assertThat(history).hasStatusOk();
        return read(history, "$.items[*].action");
    }

    private MvcTestResult end(UUID enrollment, String outcome, String caller) {
        return send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + enrollment + "/end",
                "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(TODAY, outcome),
                caller);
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

    private <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    @SafeVarargs
    private static List<MvcTestResult> inParallel(Callable<MvcTestResult>... requests) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcTestResult>> futures = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.length)) {
            for (Callable<MvcTestResult> request : requests) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            List<MvcTestResult> results = new ArrayList<>();
            for (Future<MvcTestResult> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
