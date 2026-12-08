package com.mentorhub.enrollments.internal.domain;

/**
 * Must equal the {@code outcome} check of the {@code enrollments} table and the {@code EnrollmentOutcome} enum of the
 * contract.
 */
public enum EnrollmentOutcome {
    GRADUATED,
    EXPELLED,
    WITHDRAWN
}
