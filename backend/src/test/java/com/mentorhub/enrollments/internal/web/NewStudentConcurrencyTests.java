package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.USER_EXISTS;
import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.support.EndpointTest;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Parallel new students through the real chain: never a server error, never two records of one person. */
@EndpointTest
class NewStudentConcurrencyTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    StudentInvitationApi api;
    TestUsers users;
    UUID first;
    UUID second;

    @BeforeEach
    void setUp() {
        api = new StudentInvitationApi(mvc, issuer);
        users = new TestUsers(jdbc);
        users.deleteAll();
        TestTracks tracks = new TestTracks(jdbc);
        first = tracks.active("QA", "Quality Assurance");
        second = tracks.active("SWE", "Software Engineering");
        for (String name : List.of("anna", "boris")) {
            UUID coordinator = users.create(name + "@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
            users.link(coordinator, name);
            tracks.addCoordinator(name.equals("anna") ? first : second, coordinator);
        }
    }

    @RepeatedTest(5)
    @DisplayName("ENR-19.5 Parallel new students with one email create one")
    void parallelNewStudentsWithOneEmailCreateOne() throws Exception {
        int usersBefore = users.count("users");

        List<MvcTestResult> results = StudentInvitationApi.inParallel(
                () -> api.enrollNew(first, "nina@x.test", "2026-09-01", "anna"),
                () -> api.enrollNew(second, "NINA@x.test", "2026-09-01", "boris"));

        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).sorted().toList();
        assertThat(statuses).containsExactly(201, 409);
        MvcTestResult refused = results.stream()
                .filter(r -> r.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(refused).bodyJson().extractingPath("$.type").isEqualTo(USER_EXISTS.toString());
        assertThat(refused).hasStatus(HttpStatus.CONFLICT);
        assertThat(users.count("users")).isEqualTo(usersBefore + 1);
        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(users.count("enrollments")).isEqualTo(1);
    }
}
