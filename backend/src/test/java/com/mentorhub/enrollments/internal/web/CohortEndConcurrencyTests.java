package com.mentorhub.enrollments.internal.web;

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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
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

/** Parallel ends of a cohort through the real chain: never a server error, never an enrollment left behind. */
@EndpointTest
class CohortEndConcurrencyTests {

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
    TestCohorts cohorts;
    UUID admin;
    UUID track;
    UUID cohort;

    @BeforeEach
    void setUp() {
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        cohorts = new TestCohorts(jdbc);
        admin = users.create("anna@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "anna");
        users.link(users.create("boris@x.test", UserStatus.ACTIVE, Role.ADMIN), "boris");
        track = tracks.active("QA", "Quality Assurance");
        cohort = cohorts.create(track, "Spring", START);
        clock.fixDate(TODAY);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    private UUID student(String email) {
        return users.create(email, UserStatus.ACTIVE, Role.STUDENT);
    }

    @RepeatedTest(10)
    @DisplayName("COH-11.4 An end of a cohort at the moment of an end of one of its enrollments ends it once")
    void anEndOfACohortAtTheMomentOfAnEndOfOneOfItsEnrollmentsEndsItOnce() throws Exception {
        UUID firstStudent = student("a@x.test");
        UUID secondStudent = student("b@x.test");
        UUID first = enrollments.enroll(firstStudent, track, admin, START);
        UUID second = enrollments.enroll(secondStudent, track, admin, START);
        cohorts.put(first, cohort);
        cohorts.put(second, cohort);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, endCohortPath(), end("GRADUATED"), "anna"),
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + first + "/end", end("WITHDRAWN"), "boris"));

        MvcTestResult cohortEnd = results.get(0);
        MvcTestResult enrollmentEnd = results.get(1);
        assertThat(cohortEnd.getResponse().getStatus()).isEqualTo(200);
        int status = enrollmentEnd.getResponse().getStatus();
        assertThat(status).isIn(200, 409);
        if (status == 409) {
            assertThat(enrollmentEnd).bodyJson().extractingPath("$.type").isEqualTo(NOT_ACTIVE);
        }
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments", "", "anna");
        assertThat(this.<List<String>>read(list, "$.items[*].status")).containsExactly("ENDED", "ENDED");
        assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + first + "')].outcome"))
                .containsExactly(status == 200 ? "WITHDRAWN" : "GRADUATED");
        assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + second + "')].outcome"))
                .containsExactly("GRADUATED");
        assertThat(actions("/api/v1/tracks/" + track + "/history"))
                .containsExactly("TRACK_ENROLLMENT_ENDED", "TRACK_ENROLLMENT_ENDED");
        assertThat(actions("/api/v1/users/" + firstStudent + "/history"))
                .containsExactlyInAnyOrder("USER_ENROLLMENT_ENDED", "USER_ROLES_CHANGED", "USER_DISABLED");
        assertThat(actions("/api/v1/users/" + secondStudent + "/history"))
                .containsExactlyInAnyOrder("USER_ENROLLMENT_ENDED", "USER_ROLES_CHANGED", "USER_DISABLED");
    }

    @RepeatedTest(10)
    @DisplayName("COH-11.5 An end of a cohort at the moment of an addition leaves no enrollment behind")
    void anEndOfACohortAtTheMomentOfAnAdditionLeavesNoEnrollmentBehind() throws Exception {
        UUID first = enrollments.enroll(student("a@x.test"), track, admin, START);
        UUID second = enrollments.enroll(student("b@x.test"), track, admin, START);
        cohorts.put(first, cohort);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, endCohortPath(), end("GRADUATED"), "anna"),
                () -> send(
                        HttpMethod.POST,
                        "/api/v1/tracks/" + track + "/cohorts/" + cohort + "/enrollments",
                        "{\"enrollmentIds\": [\"%s\"]}".formatted(second),
                        "boris"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        assertThat(results.get(1).getResponse().getStatus()).isLessThan(500);
        MvcTestResult list =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?cohortId=" + cohort, "", "anna");
        assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + first + "')].status"))
                .containsExactly("ENDED");
        List<String> secondStatus = read(list, "$.items[?(@.id == '" + second + "')].status");
        assertThat(secondStatus).hasSize(1);
        assertThat(secondStatus.get(0)).isIn("ENDED", "ACTIVE");
    }

    private String endCohortPath() {
        return "/api/v1/tracks/" + track + "/cohorts/" + cohort + "/end";
    }

    private static String end(String outcome) {
        return "{\"endDate\": \"%s\", \"outcome\": \"%s\"}".formatted(TODAY, outcome);
    }

    private List<String> actions(String path) {
        MvcTestResult history = send(HttpMethod.GET, path, "", "anna");
        assertThat(history).hasStatusOk();
        return read(history, "$.items[*].action");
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
                try {
                    results.add(future.get());
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof AssertionError failure) {
                        throw failure;
                    }
                    throw e;
                }
            }
            return results;
        }
    }
}
