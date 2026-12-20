package com.mentorhub.enrollments.internal.service;

import com.mentorhub.users.StudentInvitations.CorrectedLink;
import org.jspecify.annotations.Nullable;

/**
 * The enrollment after the correction of its student (ENR-20).
 *
 * @param link the invitation that took the place of the old one; {@code null} when none did
 */
public record CorrectedStudentItem(
        TrackEnrollmentItem enrollment, @Nullable CorrectedLink link) {}
