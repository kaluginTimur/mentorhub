package com.mentorhub.enrollments.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.support.TestClock;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

/** Details of ending and returning that no scenario names: callers, boundaries, a second end. */
@EndpointTest
class EnrollmentEndDetailsTests {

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
    UUID admin;
    UUID track;
    UUID enrollment;

    @BeforeEach
    void setUp() {
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clock.fixDate(TODAY);
        track = tracks.active("QA", "Quality Assurance");
        UUID student = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(student, "sam");
        enrollment = enrollments.enroll(student, track, admin, START);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    @Test
    void aMentorAndTheStudentThemselvesMayNeitherEndNorReturn() {
        UUID mentor = users.create("mia@x.test", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mia");
        tracks.addMentor(track, mentor);

        for (String subject : new String[] {"mia", "sam"}) {
            assertThat(end("{\"endDate\": \"2026-12-08\", \"outcome\": \"GRADUATED\"}", subject))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(giveBack(subject)).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(status()).isEqualTo("ACTIVE");
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    void anEnrollmentMayEndOnItsStartDate() {
        MvcTestResult ended = end("{\"endDate\": \"" + START + "\", \"outcome\": \"WITHDRAWN\"}", "admin");

        assertThat(ended).hasStatusOk();
        assertThat(ended).bodyJson().extractingPath("$.endDate").isEqualTo(START.toString());
    }

    @Test
    void aReturnClearsTheEndSoTheEnrollmentCanBeEndedAgainWithAnotherOutcome() {
        assertThat(end("{\"endDate\": \"2026-12-08\", \"outcome\": \"EXPELLED\"}", "admin"))
                .hasStatusOk();

        MvcTestResult returned = giveBack("admin");

        assertThat(returned).hasStatusOk();
        assertThat(returned).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(returned).bodyJson().doesNotHavePath("$.endDate");
        assertThat(returned).bodyJson().doesNotHavePath("$.outcome");
        MvcTestResult again = end("{\"endDate\": \"2026-12-01\", \"outcome\": \"GRADUATED\"}", "admin");
        assertThat(again).hasStatusOk();
        assertThat(again).bodyJson().extractingPath("$.endDate").isEqualTo("2026-12-01");
        assertThat(again).bodyJson().extractingPath("$.outcome").isEqualTo("GRADUATED");
    }

    @Test
    void anActiveEnrollmentCarriesNoEndDateOrOutcomeInTheStudentsOwnList() {
        MvcTestResult own = mvc.get()
                .uri("/api/v1/me/enrollments")
                .header(HttpHeaders.AUTHORIZATION, issuer.token("sam").bearer())
                .exchange();

        assertThat(own).hasStatusOk();
        assertThat(own).bodyJson().extractingPath("$.items[0].status").isEqualTo("ACTIVE");
        assertThat(own).bodyJson().doesNotHavePath("$.items[0].endDate");
        assertThat(own).bodyJson().doesNotHavePath("$.items[0].outcome");
    }

    private String status() {
        MvcTestResult list = mvc.get()
                .uri("/api/v1/tracks/" + track + "/enrollments")
                .header(HttpHeaders.AUTHORIZATION, issuer.token("admin").bearer())
                .exchange();
        return statusOf(list);
    }

    private static String statusOf(MvcTestResult list) {
        return com.jayway.jsonpath.JsonPath.read(
                new String(list.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8),
                "$.items[0].status");
    }

    private MvcTestResult end(String body, String subject) {
        return send("/api/v1/enrollments/" + enrollment + "/end", body, subject);
    }

    private MvcTestResult giveBack(String subject) {
        return send("/api/v1/enrollments/" + enrollment + "/return", "", subject);
    }

    private MvcTestResult send(String uri, String body, String subject) {
        MockMvcRequestBuilder request = mvc.method(HttpMethod.POST)
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, issuer.token(subject).bearer());
        if (!body.isEmpty()) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }
}
