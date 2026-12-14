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

/** Parallel removals from a track and changes that give a finished cohort an active enrollment. */
@EndpointTest
class FinishedCohortMentorsConcurrencyTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final LocalDate ENDED_ON = LocalDate.of(2026, 11, 1);
    static final String MENTOR_LEADS_COHORTS = "urn:mentorhub:problem:mentor-leads-cohorts";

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
        for (String name : List.of("anna", "boris", "carl", "dora")) {
            UUID id = name.equals("anna") ? admin : users.create(name + "@x.test", UserStatus.ACTIVE, Role.ADMIN);
            users.link(id, name);
        }
    }

    @RepeatedTest(10)
    @DisplayName("COH-9.7 A removal from the track at the moment of a return or an addition into a finished cohort"
            + " never leaves a mentor from outside the track")
    void aRemovalAtTheMomentOfAReturnOrAnAdditionNeverLeavesAMentorFromOutsideTheTrack() throws Exception {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID first = cohorts.create(track, "First", START);
        UUID second = cohorts.create(track, "Second", START);
        UUID firstMentor = users.create("m1@x.test", UserStatus.ACTIVE, Role.MENTOR);
        UUID secondMentor = users.create("m2@x.test", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, firstMentor);
        tracks.addMentor(track, secondMentor);
        cohorts.addMentor(first, firstMentor, admin);
        cohorts.addMentor(second, secondMentor, admin);
        UUID endedInFirst =
                enrollments.enroll(users.create("s1@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID endedInSecond =
                enrollments.enroll(users.create("s2@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID free = enrollments.enroll(users.create("s3@x.test", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(endedInFirst, first);
        cohorts.put(endedInSecond, second);
        enrollments.end(endedInFirst, ENDED_ON, "GRADUATED", admin);
        enrollments.end(endedInSecond, ENDED_ON, "GRADUATED", admin);

        List<MvcTestResult> results = inParallel(
                () -> send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + firstMentor, "", "anna"),
                () -> send(HttpMethod.POST, "/api/v1/enrollments/" + endedInFirst + "/return", "", "boris"),
                () -> send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + secondMentor, "", "carl"),
                () -> send(
                        HttpMethod.POST,
                        "/api/v1/tracks/" + track + "/cohorts/" + second + "/enrollments",
                        "{\"enrollmentIds\": [\"%s\"]}".formatted(free),
                        "dora"));

        assertThat(results.get(1).getResponse().getStatus()).isEqualTo(200);
        assertThat(results.get(3).getResponse().getStatus()).isEqualTo(200);
        for (int removal : List.of(0, 2)) {
            MvcTestResult result = results.get(removal);
            assertThat(result.getResponse().getStatus()).isIn(200, 409);
            if (result.getResponse().getStatus() == 409) {
                assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(MENTOR_LEADS_COHORTS);
            }
        }
        MvcTestResult cohortList = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "anna");
        assertThat(this.<List<Integer>>read(cohortList, "$.items[*].enrollmentCount"))
                .containsExactly(1, 1);
        List<String> onTrack = read(send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "anna"), "$.mentors[*].id");
        for (UUID[] pair : List.of(new UUID[] {first, firstMentor}, new UUID[] {second, secondMentor})) {
            List<String> inCohort = read(cohortList, "$.items[?(@.id == '" + pair[0] + "')].mentors[*].id");
            assertThat(onTrack.contains(pair[1].toString())).isEqualTo(inCohort.contains(pair[1].toString()));
        }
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
