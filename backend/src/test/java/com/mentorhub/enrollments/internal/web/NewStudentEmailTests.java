package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.correctionBody;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.invitationAudit;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.newStudentBody;
import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.support.Mailpit;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestInvitations;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The invitation email of a new student, of a coordinator's new link and of a corrected student, with a mail server (Mailpit). */
@EndpointTest
class NewStudentEmailTests {

    static final Mailpit mailpit = new Mailpit();
    private static boolean mailpitStarted;

    @DynamicPropertySource
    static void mailServer(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> startedMailpit().host());
        registry.add("spring.mail.port", () -> startedMailpit().smtpPort());
        registry.add("mentorhub.mail.from", () -> "MentorHub <no-reply@mentorhub.test>");
    }

    private static synchronized Mailpit startedMailpit() {
        if (!mailpitStarted) {
            mailpit.start();
            mailpitStarted = true;
        }
        return mailpit;
    }

    @AfterAll
    static void stopMailpit() {
        mailpit.stop();
    }

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    StudentInvitationApi api;
    TestUsers users;

    @BeforeEach
    void setUp() {
        api = new StudentInvitationApi(mvc, issuer);
        users = new TestUsers(jdbc);
        users.deleteAll();
        jdbc.sql("delete from event_publication").update();
        startedMailpit().deleteAll();
    }

    @AfterEach
    void awaitIdle() {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        Supplier<Boolean> idle = () -> users.count("event_publication") == 0;
        while (!idle.get() && Instant.now().isBefore(deadline)) {
            Thread.onSpinWait();
        }
    }

    @Test
    @DisplayName("IEM-3.4 An email is queued with a new student or a coordinator's new link")
    void anEmailIsQueuedWithANewStudentOrACoordinatorsNewLink() {
        UUID admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        UUID coordinator = users.create("clara@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID track = new TestTracks(jdbc).active("QA", "Quality Assurance");
        new TestTracks(jdbc).addCoordinator(track, coordinator);
        UUID other = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = new TestEnrollments(jdbc).enroll(other, track, admin, LocalDate.of(2026, 9, 1));
        new TestInvitations(jdbc).create("sam@x.test", admin, Role.STUDENT);

        MvcTestResult enrolled = api.enrollNew(track, newStudentBody("nina@x.test", "2026-09-01", null, true), "clara");
        MvcTestResult reissued = api.newLink(enrollment, "{\"sendEmail\": true}", "clara");

        assertThat(enrolled).hasStatus(HttpStatus.CREATED);
        assertThat(enrolled).bodyJson().extractingPath("$.link").asString().matches(StudentInvitationApi.LINK_PATTERN);
        assertThat(reissued).hasStatusOk();
        assertThat(reissued).bodyJson().extractingPath("$.link").asString().matches(StudentInvitationApi.LINK_PATTERN);
        assertThat(json(enrolled, "$.enrollment.student.email")).isEqualTo("nina@x.test");
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list).hasStatusOk();
        for (String email : new String[] {"nina@x.test", "sam@x.test"}) {
            assertThat(list)
                    .bodyJson()
                    .extractingPath("$.items[?(@.email == '%s')].lastEmail.requestedBy.id".formatted(email))
                    .asArray()
                    .containsExactly(coordinator.toString());
            assertThat(list)
                    .bodyJson()
                    .extractingPath("$.items[?(@.email == '%s')].lastEmail.requestedAt".formatted(email))
                    .asArray()
                    .hasSize(1);
        }
        // AUD-7: each request is audited with its reason and the coordinator as the actor.
        assertThat(invitationAudit(jdbc, "nina@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"), e -> e.get("reason"))
                .contains(org.assertj.core.groups.Tuple.tuple("INVITATION_EMAIL_REQUESTED", coordinator, "CREATED"));
        assertThat(invitationAudit(jdbc, "sam@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"), e -> e.get("reason"))
                .contains(org.assertj.core.groups.Tuple.tuple(
                        "INVITATION_EMAIL_REQUESTED", coordinator, "LINK_REISSUED"));
    }

    @Test
    @DisplayName("IEM-3.5 An email is queued with a corrected email")
    void anEmailIsQueuedWithACorrectedEmail() {
        UUID admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        UUID coordinator = users.create("clara@x.test", UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(coordinator, "clara");
        UUID track = new TestTracks(jdbc).active("QA", "Quality Assurance");
        new TestTracks(jdbc).addCoordinator(track, coordinator);
        UUID first = users.create("first@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = users.create("second@x.test", UserStatus.ACTIVE, Role.STUDENT);
        TestEnrollments enrollments = new TestEnrollments(jdbc);
        UUID forFirst = enrollments.enroll(first, track, admin, LocalDate.of(2026, 9, 1));
        UUID forSecond = enrollments.enroll(second, track, admin, LocalDate.of(2026, 9, 1));
        new TestInvitations(jdbc).create("first@x.test", admin, Role.STUDENT);

        MvcTestResult withInvitation =
                api.correct(forFirst, correctionBody("Anna", "Petrova", "first.new@x.test", true), "clara");
        MvcTestResult without =
                api.correct(forSecond, correctionBody("Anna", "Petrova", "second.new@x.test", true), "clara");

        assertThat(withInvitation).hasStatusOk();
        assertThat(withInvitation)
                .bodyJson()
                .extractingPath("$.link")
                .asString()
                .matches(StudentInvitationApi.LINK_PATTERN);
        assertThat(without).hasStatusOk();
        assertThat(without).bodyJson().doesNotHavePath("$.link");
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'first.new@x.test')].lastEmail.requestedBy.id")
                .asArray()
                .containsExactly(coordinator.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'first.new@x.test')].lastEmail.requestedAt")
                .asArray()
                .hasSize(1);
        assertThat(users.count("invitation_emails")).isEqualTo(1);
        assertThat(invitationAudit(jdbc, "first.new@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"))
                .contains(org.assertj.core.groups.Tuple.tuple("INVITATION_EMAIL_REQUESTED", coordinator));
        assertThat(users.count("invitations")).isEqualTo(2);
    }
}
