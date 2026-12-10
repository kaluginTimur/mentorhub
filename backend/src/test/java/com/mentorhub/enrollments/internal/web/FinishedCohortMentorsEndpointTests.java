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
import java.util.List;
import java.util.Map;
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

/** The mentors of a finished cohort (COH-9, ENR-13) through the real chain. */
@EndpointTest
class FinishedCohortMentorsEndpointTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);
    static final LocalDate ENDED_ON = LocalDate.of(2026, 11, 1);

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
    @DisplayName("ENR-13.11 A mentor of a finished cohort leaves the track and stays recorded as its mentor")
    void aMentorOfAFinishedCohortLeavesTheTrackAndStaysRecordedAsItsMentor() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID mentor = person("mia@x.test", "Mia", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, mentor);
        cohorts.addMentor(cohort, mentor, admin);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, cohort);
        enrollments.end(enrollment, ENDED_ON, "GRADUATED", admin);

        MvcTestResult removed = send(HttpMethod.DELETE, "/api/v1/tracks/" + track + "/mentors/" + mentor, "", "admin");

        assertThat(removed).hasStatusOk();
        MvcTestResult view = send(HttpMethod.GET, "/api/v1/tracks/" + track, "", "admin");
        assertThat(this.<List<String>>read(view, "$.mentors[*].id")).isEmpty();
        MvcTestResult history = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "admin");
        assertThat(this.<List<String>>read(history, "$.items[*].action")).containsExactly("TRACK_MENTOR_REMOVED");
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "admin");
        assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + cohort + "')].mentors[*].id"))
                .containsExactly(mentor.toString());
        MvcTestResult led =
                send(HttpMethod.GET, "/api/v1/tracks/" + track + "/enrollments?mentor=" + mentor, "", "admin");
        assertThat(led).hasStatusOk();
        assertThat(this.<List<String>>read(led, "$.items[*].id")).containsExactly(enrollment.toString());
        assertThat(this.<List<String>>read(led, "$.items[*].status")).containsExactly("ENDED");
    }

    @Test
    @DisplayName("COH-9.6 A finished cohort with an active enrollment again loses its mentors from outside the track")
    void aFinishedCohortWithAnActiveEnrollmentAgainLosesItsMentorsFromOutsideTheTrack() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID kept = person("kate@x.test", "Kate", "Kept", UserStatus.ACTIVE, Role.MENTOR);
        UUID gone = person("gus@x.test", "Gus", "Gone", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, kept);
        UUID first = cohorts.create(track, "First", START);
        UUID second = cohorts.create(track, "Second", START);
        UUID third = cohorts.create(track, "Third", START);
        List<UUID> all = List.of(first, second, third);
        UUID[] ended = new UUID[3];
        for (int i = 0; i < 3; i++) {
            cohorts.addMentor(all.get(i), kept, admin);
            cohorts.addMentor(all.get(i), gone, admin);
            ended[i] = enrollments.enroll(
                    person("e" + i + "@x.test", "Ended", "Student" + i, UserStatus.ACTIVE, Role.STUDENT),
                    track,
                    admin,
                    START);
            cohorts.put(ended[i], all.get(i));
            enrollments.end(ended[i], ENDED_ON, "GRADUATED", admin);
        }
        UUID free = enrollments.enroll(
                person("free@x.test", "Free", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID newcomer = person("new@x.test", "New", "Student", UserStatus.ACTIVE, Role.STUDENT);

        MvcTestResult added = send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/cohorts/" + first + "/enrollments",
                "{\"enrollmentIds\": [\"%s\"]}".formatted(free),
                "clara");
        MvcTestResult enrolled = send(
                HttpMethod.POST,
                "/api/v1/tracks/" + track + "/enrollments",
                "{\"studentId\": \"%s\", \"startDate\": \"2026-12-01\", \"cohortId\": \"%s\"}"
                        .formatted(newcomer, second),
                "clara");
        MvcTestResult returned = send(HttpMethod.POST, "/api/v1/enrollments/" + ended[2] + "/return", "", "clara");

        assertThat(added).hasStatusOk();
        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        assertThat(returned).hasStatusOk();
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "clara");
        for (UUID cohort : all) {
            assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + cohort + "')].mentors[*].id"))
                    .containsExactly(kept.toString());
        }
        MvcTestResult onTrack = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/history", "", "clara");
        List<Map<String, Object>> trackRemovals = entries(onTrack, "TRACK_COHORT_MENTOR_REMOVED");
        assertThat(trackRemovals).hasSize(3);
        assertThat(trackRemovals)
                .extracting(entry -> inner(entry, "cohort", "name"))
                .containsExactlyInAnyOrder("First", "Second", "Third");
        MvcTestResult onUser = send(HttpMethod.GET, "/api/v1/users/" + gone + "/history", "", "clara");
        List<Map<String, Object>> userRemovals = entries(onUser, "USER_COHORT_MENTOR_REMOVED");
        assertThat(userRemovals).hasSize(3);
        for (List<Map<String, Object>> removals : List.of(trackRemovals, userRemovals)) {
            assertThat(removals)
                    .allSatisfy(entry -> assertThat(inner(entry, "actor", "id")).isEqualTo(clara.toString()));
        }
        assertThat(trackRemovals)
                .allSatisfy(entry -> assertThat(inner(entry, "mentor", "id")).isEqualTo(gone.toString()));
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

    private <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    private static List<Map<String, Object>> entries(MvcTestResult history, String action) {
        return JsonPath.read(
                new String(history.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.items[?(@.action == '%s')]".formatted(action));
    }

    @SuppressWarnings("unchecked")
    private static Object inner(Map<String, Object> entry, String object, String field) {
        Map<String, Object> inner = (Map<String, Object>) entry.get(object);
        return inner == null ? null : inner.get(field);
    }
}
