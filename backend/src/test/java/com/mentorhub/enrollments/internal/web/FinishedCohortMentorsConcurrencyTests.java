package com.mentorhub.enrollments.internal.web;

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

/** Parallel changes that finish a cohort and changes of its mentors (COH-9). */
@EndpointTest
class FinishedCohortMentorsConcurrencyTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final LocalDate ENDED_ON = LocalDate.of(2026, 11, 1);
    static final String COHORT_NOT_ACTIVE = "urn:mentorhub:problem:cohort-not-active";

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
        admin = users.create("anna@x.test", UserStatus.ACTIVE, Role.ADMIN);
        for (String name : List.of("anna", "boris", "carl", "dora", "erik", "fred")) {
            UUID id = name.equals("anna") ? admin : users.create(name + "@x.test", UserStatus.ACTIVE, Role.ADMIN);
            users.link(id, name);
        }
    }

    @RepeatedTest(10)
    @DisplayName("COH-9.8 A finishing at the moment of an assignment never leaves a finished cohort with a mentor")
    void aFinishingAtTheMomentOfAnAssignmentNeverLeavesAFinishedCohortWithAMentor() throws Exception {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID mentor = users.create("m1@x.test", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        UUID[] cohortIds = new UUID[4];
        UUID[] activeIds = new UUID[4];
        for (int i = 0; i < 4; i++) {
            cohortIds[i] = cohorts.create(track, "Cohort" + i, START);
            activeIds[i] = enrollments.enroll(
                    users.create("a" + i + "@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
            cohorts.put(activeIds[i], cohortIds[i]);
            if (i < 3) {
                UUID ended = enrollments.enroll(
                        users.create("e" + i + "@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
                cohorts.put(ended, cohortIds[i]);
                enrollments.end(ended, ENDED_ON, "GRADUATED", admin);
            }
        }
        String base = "/api/v1/tracks/" + track + "/cohorts/";
        String assignment = "{\"userIds\": [\"%s\"]}".formatted(mentor);

        List<MvcTestResult> results = inParallel(
                () -> send(
                        HttpMethod.POST,
                        "/api/v1/enrollments/" + activeIds[0] + "/end",
                        "{\"endDate\": \"2026-12-01\", \"outcome\": \"GRADUATED\"}",
                        "anna"),
                () -> send(HttpMethod.DELETE, base + cohortIds[1] + "/enrollments/" + activeIds[1], "", "boris"),
                () -> send(
                        HttpMethod.POST,
                        base + cohortIds[3] + "/enrollments",
                        "{\"enrollmentIds\": [\"%s\"]}".formatted(activeIds[2]),
                        "carl"),
                () -> send(HttpMethod.POST, base + cohortIds[0] + "/mentors", assignment, "dora"),
                () -> send(HttpMethod.POST, base + cohortIds[1] + "/mentors", assignment, "erik"),
                () -> send(HttpMethod.POST, base + cohortIds[2] + "/mentors", assignment, "fred"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        assertThat(results.get(1).getResponse().getStatus()).isEqualTo(204);
        assertThat(results.get(2).getResponse().getStatus()).isEqualTo(200);
        List<UUID> assignedTo = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            MvcTestResult assignmentResult = results.get(3 + i);
            assertThat(assignmentResult.getResponse().getStatus()).isIn(200, 409);
            if (assignmentResult.getResponse().getStatus() == 409) {
                assertThat(assignmentResult).bodyJson().extractingPath("$.type").isEqualTo(COHORT_NOT_ACTIVE);
            } else {
                assignedTo.add(cohortIds[i]);
            }
        }
        MvcTestResult cohortList = send(HttpMethod.GET, base.substring(0, base.length() - 1), "", "anna");
        for (int i = 0; i < 3; i++) {
            assertThat(this.<List<Integer>>read(
                            cohortList, "$.items[?(@.id == '" + cohortIds[i] + "')].enrollmentCount"))
                    .containsExactly(0);
            assertThat(this.<List<String>>read(cohortList, "$.items[?(@.id == '" + cohortIds[i] + "')].mentors[*].id"))
                    .isEmpty();
        }
        List<String> onTrack = actions("/api/v1/tracks/" + track + "/history");
        List<String> onMentor = actions("/api/v1/users/" + mentor + "/history");
        assertThat(onTrack.stream().filter("TRACK_COHORT_MENTOR_ASSIGNED"::equals))
                .hasSize(assignedTo.size());
        assertThat(onTrack.stream().filter("TRACK_COHORT_MENTOR_REMOVED"::equals))
                .hasSize(assignedTo.size());
        assertThat(onMentor.stream().filter("USER_COHORT_MENTOR_ASSIGNED"::equals))
                .hasSize(assignedTo.size());
        assertThat(onMentor.stream().filter("USER_COHORT_MENTOR_REMOVED"::equals))
                .hasSize(assignedTo.size());
        List<String> namedInTheEnd = read(
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "anna"),
                "$.items[?(@.action == 'TRACK_ENROLLMENT_ENDED')].mentors[*].id");
        if (assignedTo.contains(cohortIds[0])) {
            assertThat(namedInTheEnd).containsExactly(mentor.toString());
        } else {
            assertThat(namedInTheEnd).isEmpty();
        }
    }

    @RepeatedTest(10)
    @DisplayName("COH-9.9 Parallel ends of the last enrollments of a cohort remove its mentors once")
    void parallelEndsOfTheLastEnrollmentsOfACohortRemoveItsMentorsOnce() throws Exception {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID mentor = users.create("m1@x.test", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        cohorts.addMentor(cohort, mentor, admin);
        UUID ended = enrollments.enroll(users.create("e@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID first = enrollments.enroll(users.create("a@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID second =
                enrollments.enroll(users.create("b@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        for (UUID enrollment : List.of(ended, first, second)) {
            cohorts.put(enrollment, cohort);
        }
        enrollments.end(ended, ENDED_ON, "GRADUATED", admin);
        String body = "{\"endDate\": \"2026-12-01\", \"outcome\": \"GRADUATED\"}";

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + first + "/end", body, "anna"),
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + second + "/end", body, "boris"));

        assertThat(results.get(0).getResponse().getStatus()).isEqualTo(200);
        assertThat(results.get(1).getResponse().getStatus()).isEqualTo(200);
        MvcTestResult cohortList = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "anna");
        assertThat(this.<List<String>>read(cohortList, "$.items[0].mentors[*].id"))
                .isEmpty();
        assertThat(this.<Integer>read(cohortList, "$.items[0].enrollmentCount")).isZero();
        assertThat(actions("/api/v1/tracks/" + track + "/history"))
                .filteredOn("TRACK_COHORT_MENTOR_REMOVED"::equals)
                .hasSize(1);
        assertThat(actions("/api/v1/users/" + mentor + "/history"))
                .filteredOn("USER_COHORT_MENTOR_REMOVED"::equals)
                .hasSize(1);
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
