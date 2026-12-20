package com.mentorhub.enrollments.internal.web;

import com.jayway.jsonpath.JsonPath;
import com.mentorhub.users.internal.security.TestIssuer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Requests of the new-student and the student-invitation endpoint tests, through the real chain. */
final class StudentInvitationApi {

    static final String LINK_PATTERN = "https://app\\.test/invite/[A-Za-z0-9_-]{43}";
    static final URI USER_EXISTS = URI.create("urn:mentorhub:problem:user-exists");
    static final URI INVITATION_EXISTS = URI.create("urn:mentorhub:problem:invitation-exists");
    static final URI INVITATION_EXPIRED = URI.create("urn:mentorhub:problem:invitation-expired");
    static final URI INVITATION_CLOSED = URI.create("urn:mentorhub:problem:invitation-closed");
    static final URI STUDENT_SIGNED_IN = URI.create("urn:mentorhub:problem:student-signed-in");
    static final URI STUDENT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:student-not-eligible");
    static final URI ENROLLMENT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:enrollment-not-active");
    static final URI TRACK_ARCHIVED = URI.create("urn:mentorhub:problem:track-archived");
    static final URI COHORT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:cohort-not-eligible");
    static final URI EMAIL_UNAVAILABLE = URI.create("urn:mentorhub:problem:email-unavailable");

    private final MockMvcTester mvc;
    private final TestIssuer issuer;

    StudentInvitationApi(MockMvcTester mvc, TestIssuer issuer) {
        this.mvc = mvc;
        this.issuer = issuer;
    }

    MvcTestResult send(HttpMethod method, String uri, String body, String subject) {
        MockMvcRequestBuilder request = mvc.method(method)
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, issuer.token(subject).bearer());
        if (!body.isEmpty()) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    MvcTestResult enrollNew(UUID track, String email, String startDate, String caller) {
        return enrollNew(track, newStudentBody(email, startDate, null, false), caller);
    }

    MvcTestResult enrollNew(UUID track, String body, String caller) {
        return send(HttpMethod.POST, "/api/v1/tracks/" + track + "/new-students", body, caller);
    }

    static String newStudentBody(String email, String startDate, UUID cohort, boolean sendEmail) {
        return "{\"firstName\": \"Nina\", \"lastName\": \"Newman\", \"email\": \"%s\", \"startDate\": \"%s\"%s%s}"
                .formatted(
                        email,
                        startDate,
                        cohort == null ? "" : ", \"cohortId\": \"%s\"".formatted(cohort),
                        sendEmail ? ", \"sendEmail\": true" : "");
    }

    MvcTestResult readLink(UUID enrollment, String caller) {
        return send(HttpMethod.GET, "/api/v1/enrollments/" + enrollment + "/invitation-link", "", caller);
    }

    MvcTestResult newLink(UUID enrollment, String body, String caller) {
        return send(HttpMethod.POST, "/api/v1/enrollments/" + enrollment + "/invitation-link", body, caller);
    }

    MvcTestResult correct(UUID enrollment, String body, String caller) {
        return send(HttpMethod.PUT, "/api/v1/enrollments/" + enrollment + "/student", body, caller);
    }

    static String correctionBody(String firstName, String lastName, String email, Boolean sendEmail) {
        return "{\"firstName\": \"%s\", \"lastName\": \"%s\", \"email\": \"%s\"%s}"
                .formatted(firstName, lastName, email, sendEmail == null ? "" : ", \"sendEmail\": " + sendEmail);
    }

    MvcTestResult accept(String token, String subject, String email) {
        return mvc.post()
                .uri("/api/v1/invitations/accept")
                .header(
                        HttpHeaders.AUTHORIZATION,
                        issuer.token(subject)
                                .email(email, true)
                                .claim("given_name", "Other")
                                .claim("family_name", "Names")
                                .bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"%s\"}".formatted(token))
                .exchange();
    }

    MvcTestResult preview(String token) {
        return mvc.post()
                .uri("/api/v1/invitations/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"%s\"}".formatted(token))
                .exchange();
    }

    static String json(MvcTestResult result, String path) {
        return String.valueOf((Object) read(result, path));
    }

    static <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    /**
     * The audit entries about the invitations for an email (AUD-7), oldest first, with the columns action, actor,
     * email, roles, reason and expires_at; what an entry does not carry is null. Invitations are not audited by the
     * API's views, so the entries are read from the table.
     */
    static List<Map<String, Object>> invitationAudit(JdbcClient jdbc, String email) {
        return jdbc.sql("""
                        select a.action, a.actor_user_id as actor, a.details->>'email' as email,
                               a.details->>'roles' as roles, a.details->>'reason' as reason,
                               a.details->>'expiresAt' as expires_at
                        from audit_log a join invitations i on i.id = a.subject_id
                        where a.subject_type = 'INVITATION' and lower(i.email) = lower(:email)
                        order by a.occurred_at, a.id
                        """).param("email", email).query().listOfRows();
    }

    static String tokenOf(String link) {
        return link.substring(link.lastIndexOf('/') + 1);
    }

    @SafeVarargs
    static List<MvcTestResult> inParallel(Callable<MvcTestResult>... requests) throws Exception {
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
                results.add(future.get());
            }
            return results;
        }
    }
}
