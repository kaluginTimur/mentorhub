package com.mentorhub.enrollments.internal;

import java.net.URI;

/**
 * The 409 problem types of enrollments and cohorts; those other modules share are in {@link com.mentorhub.web.Problems}.
 */
public final class EnrollmentProblems {

    public static final URI STUDENT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:student-not-eligible");
    public static final URI STUDENT_ALREADY_ENROLLED = URI.create("urn:mentorhub:problem:student-already-enrolled");
    public static final URI ENROLLMENT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:enrollment-not-eligible");
    public static final URI COHORT_NOT_EMPTY = URI.create("urn:mentorhub:problem:cohort-not-empty");
    public static final URI ENROLLMENT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:enrollment-not-active");
    public static final URI COHORT_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:cohort-not-eligible");
    public static final URI COHORT_NOT_ACTIVE = URI.create("urn:mentorhub:problem:cohort-not-active");

    private EnrollmentProblems() {}
}
