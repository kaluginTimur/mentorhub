package com.mentorhub.enrollments.internal.service;

import java.net.URI;
import java.time.Instant;

/**
 * The enrollment of a new student and the link of their invitation (ENR-19).
 *
 * @param invitationReused whether an open invitation for the email was used instead of a new one
 */
public record NewStudentEnrollmentItem(
        TrackEnrollmentItem enrollment, URI link, Instant expiresAt, boolean invitationReused) {}
