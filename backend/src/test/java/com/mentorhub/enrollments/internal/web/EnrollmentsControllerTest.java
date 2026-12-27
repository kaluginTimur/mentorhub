package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;

import com.mentorhub.enrollments.internal.domain.EnrollmentSort;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.enrollments.internal.service.CorrectedStudentItem;
import com.mentorhub.enrollments.internal.service.EnrollmentService;
import com.mentorhub.enrollments.internal.service.NamedCohort;
import com.mentorhub.enrollments.internal.service.NewStudentEnrollmentItem;
import com.mentorhub.enrollments.internal.service.TrackEnrollmentItem;
import com.mentorhub.enrollments.internal.service.TrackEnrollmentQuery;
import com.mentorhub.shared.ResultPage;
import com.mentorhub.support.ControllerSliceTest;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.Permission;
import com.mentorhub.users.Role;
import com.mentorhub.users.StudentInvitations.CorrectedLink;
import com.mentorhub.users.StudentInvitations.ReissuedLink;
import com.mentorhub.users.StudentInvitations.StudentLink;
import com.mentorhub.users.internal.security.TestAuthentications;
import com.mentorhub.web.Problems;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@ControllerSliceTest(EnrollmentsController.class)
class EnrollmentsControllerTest {

    static final UUID CALLER_ID = UUID.fromString("0b6f1d2e-6a51-4f36-9b0c-5f2d8f3a1c10");
    static final UUID ENROLLMENT_ID = UUID.fromString("7c2d9a10-1b3e-4f5a-8c6d-9e0f1a2b3c4d");

    static final UUID COHORT_ID = UUID.fromString("5a1c7e2b-3d4f-4e5a-8b6c-7d8e9f0a1b2c");
    static final UUID STUDENT_ID = UUID.fromString("1e2f3a4b-5c6d-4e7f-8a9b-0c1d2e3f4a5b");
    static final UUID TRACK_ID = UUID.fromString("9d8c7b6a-5e4f-4d3c-8b2a-1f0e9d8c7b6a");
    static final Instant EXPIRES_AT = Instant.parse("2026-10-19T09:00:30Z");
    static final URI LINK = URI.create("http://localhost:4200/invite/" + "x".repeat(43));
    static final String NEW_STUDENT_BODY =
            "{\"firstName\": \"Ivan\", \"email\": \"ivan@example.com\", \"startDate\": \"2026-09-01\"}";

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    EnrollmentService enrollments;

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"endDate\": \"2026-12-08\", \"outcome\": \"FINISHED\"}",
                "{\"endDate\": \"2026-12-08\", \"outcome\": \"graduated\"}",
                "{\"endDate\": \"2026-12-08\", \"outcome\": null}",
                "{\"endDate\": \"2026-02-30\", \"outcome\": \"GRADUATED\"}",
                "{\"endDate\": \"08.12.2026\", \"outcome\": \"GRADUATED\"}",
                "{\"endDate\": null, \"outcome\": \"GRADUATED\"}",
                "{}"
            })
    void anUnknownOutcomeOrAMalformedEndDateIsInvalidBeforeTheService(String body) {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/end")
                        .with(TestAuthentications.activeUser(CALLER_ID, Permission.ENROLLMENTS_MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .exchange(),
                HttpStatus.BAD_REQUEST,
                Problems.VALIDATION_FAILED);
        verifyNoInteractions(enrollments);
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=active", "status=GONE", "sort=NAME", "direction=desc", "direction=DOWN"})
    void listTrackEnrollmentsRejectsUnknownValues(String parameter) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1/tracks/" + TRACK_ID + "/enrollments?" + parameter)
                .with(reader())
                .exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .containsExactly(parameter.substring(0, parameter.indexOf('=')));
        verifyNoInteractions(enrollments);
    }

    @Test
    void listTrackEnrollmentsPassesTheFiltersTheOrderAndThePage() {
        UUID mentor = UUID.randomUUID();
        given(enrollments.listOfTrack(any(), any())).willReturn(new ResultPage<>(List.of(), 2, 10, 0));

        assertThat(mvc.get()
                        .uri("/api/v1/tracks/" + TRACK_ID + "/enrollments?q= ivan &status=ENDED&mentor=" + mentor
                                + "&cohortId=" + COHORT_ID + "&sort=END_DATE&direction=DESC&page=2&size=10")
                        .with(reader())
                        .exchange())
                .hasStatusOk();

        then(enrollments)
                .should()
                .listOfTrack(
                        TRACK_ID,
                        new TrackEnrollmentQuery(
                                " ivan ",
                                EnrollmentStatus.ENDED,
                                mentor,
                                COHORT_ID,
                                EnrollmentSort.END_DATE,
                                true,
                                2,
                                10));
    }

    @Test
    void listTrackEnrollmentsIsByTheStudentAscendingByDefault() {
        given(enrollments.listOfTrack(any(), any())).willReturn(new ResultPage<>(List.of(), 0, 25, 0));

        assertThat(mvc.get()
                        .uri("/api/v1/tracks/" + TRACK_ID + "/enrollments")
                        .with(reader())
                        .exchange())
                .hasStatusOk();

        then(enrollments)
                .should()
                .listOfTrack(
                        TRACK_ID,
                        new TrackEnrollmentQuery(null, null, null, null, EnrollmentSort.STUDENT, false, 0, 25));
    }

    static RequestPostProcessor reader() {
        return TestAuthentications.activeUser(CALLER_ID, Permission.ENROLLMENTS_READ);
    }

    static RequestPostProcessor withoutTheEnrollmentPermissions() {
        return TestAuthentications.activeUser(
                CALLER_ID, Permission.ENROLLMENTS_READ, Permission.USERS_INVITE, Permission.USERS_MANAGE);
    }

    static RequestPostProcessor coordinator() {
        return TestAuthentications.activeUser(CALLER_ID, Permission.ENROLLMENTS_MANAGE_COORDINATED);
    }

    static TrackEnrollmentItem newStudentEnrollmentItem() {
        return new TrackEnrollmentItem(
                ENROLLMENT_ID,
                new DirectoryUser(
                        STUDENT_ID, "Ivan", "ivan@example.com", false, Set.of(Role.STUDENT), false, "Ivan", null),
                LocalDate.parse("2026-09-01"),
                EnrollmentStatus.ACTIVE,
                null,
                null,
                new NamedCohort(COHORT_ID, "Autumn 2026"),
                List.of());
    }

    @Test
    @DisplayName("Enrolling a new student needs an enrollment permission")
    void enrollNewStudentWithoutThePermissionIsForbidden() {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/tracks/" + TRACK_ID + "/new-students")
                        .with(withoutTheEnrollmentPermissions())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_STUDENT_BODY)
                        .exchange(),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        verifyNoInteractions(enrollments);
    }

    @Test
    @DisplayName("A new student's enrollment is returned with the link, uncached")
    void enrollNewStudentReturnsTheEnrollmentAndTheLink() {
        given(enrollments.enrollNew(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .willReturn(new NewStudentEnrollmentItem(newStudentEnrollmentItem(), LINK, EXPIRES_AT, true));

        MvcTestResult result = mvc.post()
                .uri("/api/v1/tracks/" + TRACK_ID + "/new-students")
                .with(coordinator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\": \"Ivan\", \"lastName\": \"Sidorov\", \"email\": \"ivan@example.com\","
                        + " \"startDate\": \"2026-09-01\", \"cohortId\": \"" + COHORT_ID + "\", \"sendEmail\": true}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).headers().hasValue("Cache-Control", "no-store");
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {
                  "enrollment": {
                    "id": "7c2d9a10-1b3e-4f5a-8c6d-9e0f1a2b3c4d",
                    "student": {
                      "id": "1e2f3a4b-5c6d-4e7f-8a9b-0c1d2e3f4a5b",
                      "name": "Ivan",
                      "firstName": "Ivan",
                      "email": "ivan@example.com",
                      "disabled": false,
                      "studentRole": true,
                      "signedIn": false
                    },
                    "startDate": "2026-09-01",
                    "status": "ACTIVE",
                    "cohort": {"id": "5a1c7e2b-3d4f-4e5a-8b6c-7d8e9f0a1b2c", "name": "Autumn 2026"},
                    "mentors": []
                  },
                  "link": "http://localhost:4200/invite/xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
                  "expiresAt": "2026-10-19T09:00:30Z",
                  "invitationReused": true
                }
                """);
        then(enrollments)
                .should()
                .enrollNew(
                        TRACK_ID,
                        "Ivan",
                        "Sidorov",
                        "ivan@example.com",
                        LocalDate.parse("2026-09-01"),
                        COHORT_ID,
                        true);
    }

    @Test
    @DisplayName("The optional last name, cohort and email flag default to none")
    void enrollNewStudentWithoutTheOptionalValues() {
        given(enrollments.enrollNew(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .willReturn(new NewStudentEnrollmentItem(newStudentEnrollmentItem(), LINK, EXPIRES_AT, false));

        MvcTestResult result = mvc.post()
                .uri("/api/v1/tracks/" + TRACK_ID + "/new-students")
                .with(coordinator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_STUDENT_BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        then(enrollments)
                .should()
                .enrollNew(TRACK_ID, "Ivan", null, "ivan@example.com", LocalDate.parse("2026-09-01"), null, false);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"email\": \"ivan@example.com\", \"startDate\": \"2026-09-01\"}",
                "{\"firstName\": \"Ivan\", \"startDate\": \"2026-09-01\"}",
                "{\"firstName\": \"Ivan\", \"email\": \"ivan@example.com\"}",
                "{\"firstName\": \"Ivan\", \"email\": \"ivan@example.com\", \"startDate\": \"01.09.2026\"}",
                "{}"
            })
    @DisplayName("A missing or malformed required value is invalid before the service")
    void enrollNewStudentWithAnInvalidBodyIsRejectedBeforeTheService(String body) {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/tracks/" + TRACK_ID + "/new-students")
                        .with(coordinator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .exchange(),
                HttpStatus.BAD_REQUEST,
                Problems.VALIDATION_FAILED);
        verifyNoInteractions(enrollments);
    }

    @Test
    @DisplayName("Reading the link of an enrollment needs an enrollment permission")
    void getInvitationLinkWithoutThePermissionIsForbidden() {
        assertProblem(
                mvc.get()
                        .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/invitation-link")
                        .with(withoutTheEnrollmentPermissions())
                        .exchange(),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        verifyNoInteractions(enrollments);
    }

    @Test
    @DisplayName("The link of an enrollment's invitation is returned uncached")
    void getInvitationLinkReturnsTheLink() {
        given(enrollments.invitationLink(ENROLLMENT_ID))
                .willReturn(new StudentLink(LINK, "ivan@example.com", EXPIRES_AT));

        MvcTestResult result = mvc.get()
                .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/invitation-link")
                .with(coordinator())
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).headers().hasValue("Cache-Control", "no-store");
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {
                  "link": "http://localhost:4200/invite/xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
                  "email": "ivan@example.com",
                  "expiresAt": "2026-10-19T09:00:30Z"
                }
                """);
    }

    @Test
    @DisplayName("Giving an enrollment's student a new link needs an enrollment permission")
    void reissueInvitationLinkWithoutThePermissionIsForbidden() {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/invitation-link")
                        .with(withoutTheEnrollmentPermissions())
                        .exchange(),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        verifyNoInteractions(enrollments);
    }

    @Test
    @DisplayName("A new link is returned uncached; an absent body means no email")
    void reissueInvitationLinkWithoutABodyReturnsTheLink() {
        given(enrollments.reissueInvitationLink(any(), anyBoolean()))
                .willReturn(new ReissuedLink(LINK, "ivan@example.com", EXPIRES_AT, true));

        MvcTestResult result = mvc.post()
                .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/invitation-link")
                .with(coordinator())
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).headers().hasValue("Cache-Control", "no-store");
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {
                  "link": "http://localhost:4200/invite/xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
                  "email": "ivan@example.com",
                  "expiresAt": "2026-10-19T09:00:30Z",
                  "invitationCreated": true
                }
                """);
        then(enrollments).should().reissueInvitationLink(ENROLLMENT_ID, false);
    }

    @Test
    @DisplayName("The email flag of a new link reaches the service")
    void reissueInvitationLinkPassesTheEmailFlag() {
        given(enrollments.reissueInvitationLink(any(), anyBoolean()))
                .willReturn(new ReissuedLink(LINK, "ivan@example.com", EXPIRES_AT, false));

        mvc.post()
                .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/invitation-link")
                .with(coordinator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sendEmail\": true}")
                .exchange();

        then(enrollments).should().reissueInvitationLink(ENROLLMENT_ID, true);
    }

    static final String CORRECTION_BODY = "{\"firstName\": \"Ivan\", \"email\": \"ivan@example.com\"}";
    static final String CORRECTED_ENROLLMENT_JSON = """
                    "enrollment": {
                      "id": "7c2d9a10-1b3e-4f5a-8c6d-9e0f1a2b3c4d",
                      "student": {
                        "id": "1e2f3a4b-5c6d-4e7f-8a9b-0c1d2e3f4a5b",
                        "name": "Ivan",
                        "firstName": "Ivan",
                        "email": "ivan@example.com",
                        "disabled": false,
                        "studentRole": true,
                        "signedIn": false
                      },
                      "startDate": "2026-09-01",
                      "status": "ACTIVE",
                      "cohort": {"id": "5a1c7e2b-3d4f-4e5a-8b6c-7d8e9f0a1b2c", "name": "Autumn 2026"},
                      "mentors": []
                    }""";

    @Test
    @DisplayName("Correcting an enrollment's student needs an enrollment permission")
    void correctEnrollmentStudentWithoutThePermissionIsForbidden() {
        assertProblem(
                mvc.put()
                        .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/student")
                        .with(withoutTheEnrollmentPermissions())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CORRECTION_BODY)
                        .exchange(),
                HttpStatus.FORBIDDEN,
                Problems.FORBIDDEN);
        verifyNoInteractions(enrollments);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"firstName\": \"Ivan\"}",
                "{\"email\": \"ivan@example.com\"}",
                "{\"firstName\": \"Ivan\", \"email\": \"ivan@example.com\", \"sendEmail\": \"yes\"}",
                "{}"
            })
    @DisplayName("A missing or malformed value of a correction is invalid before the service")
    void correctEnrollmentStudentWithAnInvalidBodyIsRejectedBeforeTheService(String body) {
        assertProblem(
                mvc.put()
                        .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/student")
                        .with(coordinator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .exchange(),
                HttpStatus.BAD_REQUEST,
                Problems.VALIDATION_FAILED);
        verifyNoInteractions(enrollments);
    }

    @Test
    @DisplayName("A corrected enrollment with a replacing invitation is returned with the link, uncached")
    void correctEnrollmentStudentReturnsTheEnrollmentAndTheLink() {
        given(enrollments.correctStudent(any(), any(), any(), any(), anyBoolean()))
                .willReturn(new CorrectedStudentItem(
                        newStudentEnrollmentItem(), new CorrectedLink(LINK, EXPIRES_AT, true)));

        MvcTestResult result = mvc.put()
                .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/student")
                .with(coordinator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\": \"Ivan\", \"lastName\": \"Sidorov\", \"email\": \"ivan@example.com\","
                        + " \"sendEmail\": true}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).headers().hasValue("Cache-Control", "no-store");
        assertThat(result).bodyJson().isStrictlyEqualTo("{" + CORRECTED_ENROLLMENT_JSON + """
                ,
                  "link": "http://localhost:4200/invite/xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
                  "expiresAt": "2026-10-19T09:00:30Z",
                  "invitationReused": true
                }
                """);
        then(enrollments).should().correctStudent(ENROLLMENT_ID, "Ivan", "Sidorov", "ivan@example.com", true);
    }

    @Test
    @DisplayName("A corrected enrollment without a replacing invitation has no link, uncached")
    void correctEnrollmentStudentWithoutALinkReturnsTheEnrollmentOnly() {
        given(enrollments.correctStudent(any(), any(), any(), any(), anyBoolean()))
                .willReturn(new CorrectedStudentItem(newStudentEnrollmentItem(), null));

        MvcTestResult result = mvc.put()
                .uri("/api/v1/enrollments/" + ENROLLMENT_ID + "/student")
                .with(coordinator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(CORRECTION_BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).headers().hasValue("Cache-Control", "no-store");
        assertThat(result).bodyJson().isStrictlyEqualTo("{" + CORRECTED_ENROLLMENT_JSON + "}");
        then(enrollments)
                .should()
                .correctStudent(eq(ENROLLMENT_ID), eq("Ivan"), isNull(), eq("ivan@example.com"), eq(false));
    }
}
