package com.mentorhub.tracks.internal;

import java.net.URI;

/** The 409 problem types of tracks; those other modules share are in {@link com.mentorhub.web.Problems}. */
public final class TrackProblems {

    public static final URI COORDINATOR_NOT_ELIGIBLE = URI.create("urn:mentorhub:problem:coordinator-not-eligible");
    public static final URI TRACK_HAS_ACTIVE_ENROLLMENTS =
            URI.create("urn:mentorhub:problem:track-has-active-enrollments");

    public static final URI MENTOR_LEADS_ENROLLMENTS = URI.create("urn:mentorhub:problem:mentor-leads-enrollments");
    public static final URI MENTOR_LEADS_COHORTS = URI.create("urn:mentorhub:problem:mentor-leads-cohorts");

    private TrackProblems() {}
}
