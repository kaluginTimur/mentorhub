package com.mentorhub.enrollments.internal.domain;

/**
 * Must equal the {@code status} check of the {@code enrollments} table and the {@code EnrollmentStatus} enum of the
 * contract.
 */
public enum EnrollmentStatus {
    ACTIVE,
    ENDED
}
