package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.ENROLLMENT_NOT_ACTIVE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_CLOSED;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_EXISTS;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.INVITATION_EXPIRED;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.LINK_PATTERN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.STUDENT_NOT_ELIGIBLE;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.STUDENT_SIGNED_IN;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.TRACK_ARCHIVED;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.inParallel;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.invitationAudit;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.json;
import static com.mentorhub.enrollments.internal.web.StudentInvitationApi.tokenOf;
import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.mentorhub.enrollments.internal.TestEnrollments;
import com.mentorhub.support.EndpointTest;
import com.mentorhub.tracks.internal.TestTracks;
import com.mentorhub.users.Role;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.security.TestInvitations;
import com.mentorhub.users.internal.security.TestInvitations.Invitation;
import com.mentorhub.users.internal.security.TestIssuer;
import com.mentorhub.users.internal.security.TestUsers;
import com.mentorhub.web.Problems;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The invitation of a student who has not signed in, read and renewed by the coordinators of the track, through the
 * real chain. The students and their invitations are set up in the database, as the enrollment of a new student leaves
 * them.
 */
@EndpointTest
class StudentInvitationLinkEndpointTests {

    static final LocalDate START = LocalDate.of(2026, 9, 1);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestIssuer issuer;

    @Autowired
    JdbcClient jdbc;

    StudentInvitationApi api;
    TestUsers users;
    TestTracks tracks;
    TestEnrollments enrollments;
    TestInvitations invitations;
    UUID admin;
    UUID clara;
    UUID track;

    @BeforeEach
    void setUp() {
        api = new StudentInvitationApi(mvc, issuer);
        users = new TestUsers(jdbc);
        users.deleteAll();
        tracks = new TestTracks(jdbc);
        enrollments = new TestEnrollments(jdbc);
        invitations = new TestInvitations(jdbc);
        admin = users.create("admin@x.test", UserStatus.ACTIVE, Role.ADMIN);
        users.link(admin, "admin");
        clara = coordinator("clara@x.test", "clara");
        track = tracks.active("QA", "Quality Assurance");
        tracks.addCoordinator(track, clara);
    }

    @Test
    @DisplayName("INV-22.1 Another coordinator of the track reads the link and gives a new one")
    void anotherCoordinatorOfTheTrackReadsTheLinkAndGivesANewOne() {
        UUID second = coordinator("carl@x.test", "carl");
        tracks.addCoordinator(track, second);
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, clara, START);
        Invitation invitation = invitations.create("nina@x.test", clara, Role.STUDENT);

        MvcTestResult read = api.readLink(enrollment, "carl");
        MvcTestResult reissued = api.newLink(enrollment, "", "carl");

        assertThat(read).hasStatusOk();
        assertThat(read).bodyJson().extractingPath("$.link").isEqualTo(invitation.link());
        assertThat(read).bodyJson().extractingPath("$.email").isEqualTo("nina@x.test");
        assertThat(read).bodyJson().hasPath("$.expiresAt");
        assertThat(reissued).hasStatusOk();
        assertThat(reissued).bodyJson().extractingPath("$.link").asString().matches(LINK_PATTERN);
        String newLink = json(reissued, "$.link");
        assertThat(newLink).isNotEqualTo(invitation.link());
        assertThat(reissued).bodyJson().extractingPath("$.invitationCreated").isEqualTo(false);
        assertThat(Instant.parse(json(reissued, "$.expiresAt")))
                .isCloseTo(Instant.now().plus(7, ChronoUnit.DAYS), within(2, ChronoUnit.MINUTES));
        assertThat(api.preview(invitation.token())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(api.preview(tokenOf(newLink))).hasStatusOk();
        // AUD-7: the new link is audited with the coordinator who gave it and the new expiry.
        assertThat(invitationAudit(jdbc, "nina@x.test")).hasSize(1).first().satisfies(entry -> {
            assertThat(entry)
                    .containsEntry("action", "INVITATION_LINK_REISSUED")
                    .containsEntry("actor", second);
            assertThat(Instant.parse((String) entry.get("expires_at")))
                    .isCloseTo(Instant.parse(json(reissued, "$.expiresAt")), within(1, ChronoUnit.SECONDS));
        });
    }

    @Test
    @DisplayName("INV-22.2 An expired invitation is renewed and a new one created when none is open")
    void anExpiredInvitationIsRenewedAndANewOneCreatedWhenNoneIsOpen() {
        UUID first = users.create("first@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID second = users.create("second@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID forFirst = enrollments.enroll(first, track, admin, START);
        UUID forSecond = enrollments.enroll(second, track, admin, START);
        Invitation expired = invitations.create("first@x.test", admin, Role.STUDENT);
        invitations.expire(expired.id());
        invitations.revoke(
                invitations.create("second@x.test", admin, Role.STUDENT).id(), admin);

        assertProblem(api.readLink(forFirst, "clara"), HttpStatus.CONFLICT, INVITATION_EXPIRED);
        assertProblem(api.readLink(forSecond, "clara"), HttpStatus.CONFLICT, INVITATION_CLOSED);
        MvcTestResult renewed = api.newLink(forFirst, "", "clara");
        MvcTestResult created = api.newLink(forSecond, "", "clara");

        assertThat(renewed).hasStatusOk();
        assertThat(renewed).bodyJson().extractingPath("$.invitationCreated").isEqualTo(false);
        assertThat(created).hasStatusOk();
        assertThat(created).bodyJson().extractingPath("$.invitationCreated").isEqualTo(true);
        assertThat(api.preview(expired.token())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(api.preview(tokenOf(json(renewed, "$.link")))).hasStatusOk();
        assertThat(api.preview(tokenOf(json(created, "$.link")))).hasStatusOk();
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.id == '%s')].status".formatted(expired.id()))
                .asArray()
                .containsExactly("PENDING");
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'second@x.test' && @.status == 'PENDING')].createdBy.id")
                .asArray()
                .containsExactly(clara.toString());
        assertThat(list)
                .bodyJson()
                .extractingPath("$.items[?(@.email == 'second@x.test' && @.status == 'PENDING')].roles[*]")
                .asArray()
                .containsExactly("STUDENT");
        assertThat(users.count("invitations")).isEqualTo(3);
        // AUD-7: a renewed invitation is audited as a new link, a new one as created, both by the coordinator.
        assertThat(invitationAudit(jdbc, "first@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("INVITATION_LINK_REISSUED", clara));
        assertThat(invitationAudit(jdbc, "second@x.test"))
                .extracting(e -> e.get("action"), e -> e.get("actor"), e -> e.get("roles"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("INVITATION_CREATED", clara, "[\"STUDENT\"]"));
    }

    @Test
    @DisplayName("INV-22.3 Callers who may not enroll on the track are refused")
    void callersWhoMayNotEnrollOnTheTrackAreRefused() {
        UUID elsewhere = coordinator("cora@x.test", "cora");
        tracks.addCoordinator(tracks.active("SWE", "Software Engineering"), elsewhere);
        UUID mentor = users.create("mia@x.test", UserStatus.ACTIVE, Role.MENTOR);
        users.link(mentor, "mia");
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        enrollments.addMentor(enrollment, mentor, admin);
        Invitation invitation = invitations.create("nina@x.test", admin, Role.STUDENT);

        for (String caller : List.of("cora", "mia")) {
            assertProblem(api.readLink(enrollment, caller), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
            assertProblem(api.newLink(enrollment, "", caller), HttpStatus.FORBIDDEN, Problems.FORBIDDEN);
        }

        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(api.preview(invitation.token())).hasStatusOk();
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("INV-22.4 Students and invitations outside the rule are refused")
    void studentsAndInvitationsOutsideTheRuleAreRefused() {
        UUID signedIn = users.create("in@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.link(signedIn, "in");
        UUID ended = users.create("ended@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID disabled = users.create("off@x.test", UserStatus.ACTIVE, Role.STUDENT);
        users.disable(disabled, "OTHER", "Left for personal reasons");
        UUID demoted = users.create("demoted@x.test", UserStatus.ACTIVE, Role.MENTOR);
        UUID mixed = users.create("mixed@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID forSignedIn = enrollments.enroll(signedIn, track, admin, START);
        UUID forEnded = enrollments.enroll(ended, track, admin, START);
        enrollments.end(forEnded, LocalDate.of(2026, 10, 1), "WITHDRAWN", admin);
        UUID forDisabled = enrollments.enroll(disabled, track, admin, START);
        UUID forDemoted = enrollments.enroll(demoted, track, admin, START);
        UUID forMixed = enrollments.enroll(mixed, track, admin, START);
        Invitation open = invitations.create("mixed@x.test", admin, Role.MENTOR, Role.STUDENT);

        assertRefused(forSignedIn, STUDENT_SIGNED_IN);
        assertRefused(forEnded, ENROLLMENT_NOT_ACTIVE);
        assertRefused(forDisabled, STUDENT_NOT_ELIGIBLE);
        assertRefused(forDemoted, STUDENT_NOT_ELIGIBLE);
        assertRefused(forMixed, INVITATION_EXISTS);

        assertThat(users.count("invitations")).isEqualTo(1);
        assertThat(api.preview(open.token())).hasStatusOk();
        assertThat(users.count("audit_log")).isZero();
    }

    @Test
    @DisplayName("INV-22.5 On an archived track the link is read and not renewed")
    void onAnArchivedTrackTheLinkIsReadAndNotRenewed() {
        UUID archived = tracks.archived("OLD", "Old Track");
        tracks.addCoordinator(archived, clara);
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, archived, admin, START);
        Invitation invitation = invitations.create("nina@x.test", clara, Role.STUDENT);

        MvcTestResult read = api.readLink(enrollment, "clara");
        MvcTestResult reissued = api.newLink(enrollment, "", "clara");

        assertThat(read).hasStatusOk();
        assertThat(read).bodyJson().extractingPath("$.link").isEqualTo(invitation.link());
        assertProblem(reissued, HttpStatus.CONFLICT, TRACK_ARCHIVED);
        assertThat(api.preview(invitation.token())).hasStatusOk();
        assertThat(users.count("invitations")).isEqualTo(1);
    }

    @RepeatedTest(5)
    @DisplayName("INV-22.6 Parallel new links when none is open create one invitation")
    void parallelNewLinksWhenNoneIsOpenCreateOneInvitation() throws Exception {
        UUID second = coordinator("carl@x.test", "carl");
        tracks.addCoordinator(track, second);
        UUID student = users.create("nina@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);

        List<MvcTestResult> results =
                inParallel(() -> api.newLink(enrollment, "", "clara"), () -> api.newLink(enrollment, "", "carl"));

        for (MvcTestResult result : results) {
            assertThat(result).hasStatusOk();
        }
        assertThat(users.count("invitations")).isEqualTo(1);
        MvcTestResult list = api.send(HttpMethod.GET, "/api/v1/invitations", "", "admin");
        assertThat(list).bodyJson().extractingPath("$.items[0].status").isEqualTo("PENDING");
        assertThat(list).bodyJson().extractingPath("$.items[0].email").isEqualTo("nina@x.test");
        List<Integer> working = results.stream()
                .map(result -> api.preview(tokenOf(json(result, "$.link")))
                        .getResponse()
                        .getStatus())
                .sorted()
                .toList();
        assertThat(working).containsExactly(200, 404);
    }

    @Test
    @DisplayName("INV-9.2 The responses with a link are not cached")
    void theResponsesOfACoordinatorWithALinkAreNotCached() {
        UUID student = users.create("sam@x.test", UserStatus.ACTIVE, Role.STUDENT);
        UUID enrollment = enrollments.enroll(student, track, admin, START);
        invitations.create("sam@x.test", clara, Role.STUDENT);

        for (MvcTestResult result : List.of(
                api.enrollNew(track, "nina@x.test", "2026-09-01", "clara"),
                api.readLink(enrollment, "clara"),
                api.newLink(enrollment, "", "clara"))) {
            assertThat(result).hasStatus2xxSuccessful();
            assertThat(result).headers().hasValue(HttpHeaders.CACHE_CONTROL, "no-store");
        }
    }

    private void assertRefused(UUID enrollment, java.net.URI type) {
        assertProblem(api.readLink(enrollment, "clara"), HttpStatus.CONFLICT, type);
        assertProblem(api.newLink(enrollment, "", "clara"), HttpStatus.CONFLICT, type);
    }

    private UUID coordinator(String email, String subject) {
        UUID id = users.create(email, UserStatus.ACTIVE, Role.COORDINATOR);
        users.link(id, subject);
        return id;
    }
}
