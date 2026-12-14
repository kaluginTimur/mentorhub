package com.mentorhub.enrollments.internal.web;

import static com.mentorhub.users.internal.security.ProblemAssertions.assertProblem;
import static org.mockito.Mockito.verifyNoInteractions;

import com.mentorhub.enrollments.internal.service.CohortService;
import com.mentorhub.support.ControllerSliceTest;
import com.mentorhub.users.Permission;
import com.mentorhub.users.internal.security.TestAuthentications;
import com.mentorhub.web.Problems;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@ControllerSliceTest(CohortsController.class)
class CohortsControllerTest {

    static final UUID CALLER_ID = UUID.fromString("0b6f1d2e-6a51-4f36-9b0c-5f2d8f3a1c10");
    static final UUID TRACK_ID = UUID.fromString("1a2b3c4d-1b3e-4f5a-8c6d-9e0f1a2b3c4d");
    static final UUID COHORT_ID = UUID.fromString("7c2d9a10-1b3e-4f5a-8c6d-9e0f1a2b3c4d");

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    CohortService cohorts;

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
        for (Permission permission :
                new Permission[] {Permission.ENROLLMENTS_MANAGE, Permission.ENROLLMENTS_MANAGE_COORDINATED}) {
            assertProblem(
                    mvc.post()
                            .uri("/api/v1/tracks/" + TRACK_ID + "/cohorts/" + COHORT_ID + "/end")
                            .with(TestAuthentications.activeUser(CALLER_ID, permission))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body)
                            .exchange(),
                    HttpStatus.BAD_REQUEST,
                    Problems.VALIDATION_FAILED);
        }
        verifyNoInteractions(cohorts);
    }
}
