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
    @DisplayName("COH-9.6 A cohort that finishes loses its mentors")
    void aCohortThatFinishesLosesItsMentors() {
        UUID clara = person("clara@x.test", "Clara", "Coordinator", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(clara, "clara");
        UUID track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
        UUID[] cohortIds = new UUID[4];
        UUID[] mentorIds = new UUID[4];
        UUID[] active = new UUID[4];
        UUID[] ended = new UUID[3];
        for (int i = 0; i < 4; i++) {
            cohortIds[i] = cohorts.create(track, "Cohort" + i, START);
            mentorIds[i] = person("m" + i + "@x.test", "Mentor", "Number" + i, UserStatus.ACTIVE, Role.MENTOR);
            tracks.addMentor(track, mentorIds[i]);
            cohorts.addMentor(cohortIds[i], mentorIds[i], admin);
            active[i] = enrollments.enroll(
                    person("a" + i + "@x.test", "Active", "Student" + i, UserStatus.ACTIVE, Role.STUDENT),
                    track,
                    admin,
                    START);
            cohorts.put(active[i], cohortIds[i]);
            if (i < 3) {
                ended[i] = enrollments.enroll(
                        person("e" + i + "@x.test", "Ended", "Student" + i, UserStatus.ACTIVE, Role.STUDENT),
                        track,
                        admin,
                        START);
                cohorts.put(ended[i], cohortIds[i]);
                enrollments.end(ended[i], ENDED_ON, "GRADUATED", admin);
            }
        }
        UUID ownMentor = person("own@x.test", "Own", "Mentor", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, ownMentor);
        enrollments.addMentor(active[0], ownMentor, admin);
        String base = "/api/v1/tracks/" + track;

        MvcTestResult ending = send(
                HttpMethod.POST,
                "/api/v1/enrollments/" + active[0] + "/end",
                "{\"endDate\": \"2026-12-01\", \"outcome\": \"GRADUATED\"}",
                "clara");
        MvcTestResult takenOut =
                send(HttpMethod.DELETE, base + "/cohorts/" + cohortIds[1] + "/enrollments/" + active[1], "", "clara");
        MvcTestResult moved = send(
                HttpMethod.POST,
                base + "/cohorts/" + cohortIds[3] + "/enrollments",
                "{\"enrollmentIds\": [\"%s\"]}".formatted(active[2]),
                "clara");

        assertThat(ending).hasStatusOk();
        assertThat(takenOut).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(moved).hasStatusOk();
        MvcTestResult list = send(HttpMethod.GET, base + "/cohorts", "", "clara");
        for (int i = 0; i < 3; i++) {
            assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + cohortIds[i] + "')].mentors[*].id"))
                    .isEmpty();
            assertThat(this.<List<Integer>>read(list, "$.items[?(@.id == '" + cohortIds[i] + "')].enrollmentCount"))
                    .containsExactly(0);
        }
        assertThat(this.<List<String>>read(list, "$.items[?(@.id == '" + cohortIds[3] + "')].mentors[*].id"))
                .containsExactly(mentorIds[3].toString());
        MvcTestResult enrollmentList = send(HttpMethod.GET, base + "/enrollments", "", "clara");
        assertThat(this.<List<String>>read(enrollmentList, "$.items[?(@.status == 'ENDED')].mentors[*].id"))
                .isEmpty();
        MvcTestResult onTrack = send(HttpMethod.GET, base + "/history", "", "clara");
        List<Map<String, Object>> trackRemovals = entries(onTrack, "TRACK_COHORT_MENTOR_REMOVED");
        assertThat(trackRemovals).hasSize(3);
        assertThat(trackRemovals)
                .extracting(entry -> inner(entry, "mentor", "id"))
                .containsExactlyInAnyOrder(mentorIds[0].toString(), mentorIds[1].toString(), mentorIds[2].toString());
        assertThat(trackRemovals)
                .allSatisfy(entry -> assertThat(inner(entry, "actor", "id")).isEqualTo(clara.toString()));
        for (int i = 0; i < 3; i++) {
            MvcTestResult onMentor = send(HttpMethod.GET, "/api/v1/users/" + mentorIds[i] + "/history", "", "admin");
            List<Map<String, Object>> removals = entries(onMentor, "USER_COHORT_MENTOR_REMOVED");
            assertThat(removals).hasSize(1);
            assertThat(inner(removals.get(0), "actor", "id")).isEqualTo(clara.toString());
            assertThat(inner(removals.get(0), "cohort", "name")).isEqualTo("Cohort" + i);
        }
        MvcTestResult onKept = send(HttpMethod.GET, "/api/v1/users/" + mentorIds[3] + "/history", "", "admin");
        assertThat(entries(onKept, "USER_COHORT_MENTOR_REMOVED")).isEmpty();
    }

    @Test
    @DisplayName("COH-9.7 A finished cohort gets no mentor")
    void aFinishedCohortGetsNoMentor() {
        UUID track = tracks.active("QA", "Quality Assurance");
        UUID cohort = cohorts.create(track, "Spring", START);
        UUID former = person("fred@x.test", "Fred", "Former", UserStatus.ACTIVE, Role.MENTOR);
        UUID candidate = person("cand@x.test", "Cand", "Idate", UserStatus.ACTIVE, Role.MENTOR);
        tracks.addMentor(track, former);
        tracks.addMentor(track, candidate);
        cohorts.addMentor(cohort, former, admin);
        UUID enrollment = enrollments.enroll(
                person("sam@x.test", "Sam", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        UUID newcomer = enrollments.enroll(
                person("new@x.test", "New", "Student", UserStatus.ACTIVE, Role.STUDENT), track, admin, START);
        cohorts.put(enrollment, cohort);
        assertThat(send(
                        HttpMethod.POST,
                        "/api/v1/enrollments/" + enrollment + "/end",
                        "{\"endDate\": \"2026-11-01\", \"outcome\": \"GRADUATED\"}",
                        "admin"))
                .hasStatusOk();
        int recorded = users.count("audit_log");
        String base = "/api/v1/tracks/" + track + "/cohorts/" + cohort;

        assertRefused(base, candidate, former, "cohort-not-active");

        assertThat(cohortMentors(track, cohort)).isEmpty();
        assertThat(users.count("audit_log")).isEqualTo(recorded);
        jdbc.sql("update tracks set status = 'ARCHIVED' where id = :id")
                .param("id", track)
                .update();
        assertRefused(base, candidate, former, "track-archived");
        assertThat(send(HttpMethod.POST, "/api/v1/tracks/" + track + "/restore", "", "admin"))
                .hasStatusOk();
        assertThat(send(
                        HttpMethod.POST,
                        base + "/enrollments",
                        "{\"enrollmentIds\": [\"%s\"]}".formatted(newcomer),
                        "admin"))
                .hasStatusOk();
        MvcTestResult assigned = send(
                HttpMethod.POST, base + "/mentors", "{\"userIds\": [\"%s\"]}".formatted(candidate), "admin");
        assertThat(assigned).hasStatusOk();
        assertThat(cohortMentors(track, cohort)).containsExactly(candidate.toString());
    }

    private void assertRefused(String base, UUID candidate, UUID former, String type) {
        String problem = "urn:mentorhub:problem:" + type;
        MvcTestResult candidates = send(HttpMethod.GET, base + "/mentor-candidates", "", "admin");
        MvcTestResult assigned = send(
                HttpMethod.POST, base + "/mentors", "{\"userIds\": [\"%s\"]}".formatted(candidate), "admin");
        MvcTestResult removed = send(HttpMethod.DELETE, base + "/mentors/" + former, "", "admin");
        for (MvcTestResult result : List.of(candidates, assigned, removed)) {
            assertThat(result).hasStatus(HttpStatus.CONFLICT);
            assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(problem);
        }
    }

    private List<String> cohortMentors(UUID track, UUID cohort) {
        MvcTestResult list = send(HttpMethod.GET, "/api/v1/tracks/" + track + "/cohorts", "", "admin");
        return read(list, "$.items[?(@.id == '" + cohort + "')].mentors[*].id");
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
