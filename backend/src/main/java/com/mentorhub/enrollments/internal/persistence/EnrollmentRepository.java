package com.mentorhub.enrollments.internal.persistence;

import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.shared.UuidArray;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EnrollmentRepository {

    private static final String COLUMNS = "id, student_id, track_id, start_date, status, cohort_id, end_date, outcome";

    /**
     * The active enrollments {@code :mentorId} leads: those they are a mentor of, and those in a cohort they are a mentor
     * of (COH-9); an ended one has no mentors (ENR-16). For a query over {@code enrollments} without an alias.
     */
    private static final String LED_BY = """
            (status = 'ACTIVE'
             and (id in (select enrollment_id from enrollment_mentors where mentor_id = :mentorId)
                  or cohort_id in (select cohort_id from cohort_mentors where mentor_id = :mentorId)))""";

    private final JdbcClient jdbc;

    EnrollmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts an active enrollment, unless the student has one: the unique index of one active enrollment per student
     * decides, parallel inserts included (ENR-2.6).
     *
     * @param cohortId a cohort of the track; {@code null} for none
     * @return empty when the student already has an active enrollment
     */
    public Optional<StoredEnrollment> insertIfNoActive(
            UUID studentId, UUID trackId, @Nullable UUID cohortId, LocalDate startDate, UUID enrolledBy) {
        return jdbc.sql("""
                        insert into enrollments (student_id, track_id, cohort_id, start_date, status, enrolled_by)
                        values (:studentId, :trackId, :cohortId, :startDate, 'ACTIVE', :enrolledBy)
                        on conflict do nothing
                        returning\s""" + COLUMNS)
                .param("studentId", studentId)
                .param("trackId", trackId)
                .param("cohortId", cohortId, Types.OTHER)
                .param("startDate", startDate)
                .param("enrolledBy", enrolledBy)
                .query(EnrollmentRepository::storedEnrollment)
                .optional();
    }

    public Optional<StoredEnrollment> find(UUID enrollmentId) {
        return jdbc.sql("select " + COLUMNS + " from enrollments where id = :id")
                .param("id", enrollmentId)
                .query(EnrollmentRepository::storedEnrollment)
                .optional();
    }

    /**
     * Locks the enrollment's row until the end of the caller's transaction and reads it.
     *
     * @return empty for an id no enrollment has
     */
    public Optional<StoredEnrollment> lock(UUID enrollmentId) {
        return jdbc.sql("select " + COLUMNS + " from enrollments where id = :id for no key update")
                .param("id", enrollmentId)
                .query(EnrollmentRepository::storedEnrollment)
                .optional();
    }

    /** Ends the active enrollment; the moment recorded is the database's. */
    public void end(UUID enrollmentId, LocalDate endDate, EnrollmentOutcome outcome, UUID endedBy) {
        jdbc.sql("""
                        update enrollments
                        set status = 'ENDED', end_date = :endDate, outcome = :outcome, ended_by = :endedBy,
                            ended_at = clock_timestamp()
                        where id = :id and status = 'ACTIVE'""")
                .param("endDate", endDate)
                .param("outcome", outcome.name())
                .param("endedBy", endedBy)
                .param("id", enrollmentId)
                .update();
    }

    /**
     * Returns the ended enrollment to active, unless the student has an active enrollment: the unique index of one
     * active enrollment per student decides, a parallel enrollment included (ENR-17.4).
     *
     * @return whether it was returned
     */
    public boolean returnToActive(UUID enrollmentId) {
        try {
            return jdbc.sql("""
                                    update enrollments
                                    set status = 'ACTIVE', end_date = null, outcome = null, ended_by = null,
                                        ended_at = null
                                    where id = :id and status = 'ENDED'""").param("id", enrollmentId).update() > 0;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    /** Whether the student has an active enrollment, on any track. */
    public boolean existActiveOfStudent(UUID studentId) {
        return jdbc.sql("select exists (select 1 from enrollments where student_id = :studentId and status = 'ACTIVE')")
                .param("studentId", studentId)
                .query(Boolean.class)
                .single();
    }

    /**
     * Every enrollment of the track that the filters, narrowing together, leave.
     *
     * @param status {@code null} for any
     * @param mentorId narrows to the active enrollments the user leads, as a mentor of the enrollment or of its cohort;
     *     {@code null} for all
     * @param cohortId narrows to the enrollments in the cohort; {@code null} for all
     */
    public List<StoredEnrollment> findByTrack(
            UUID trackId, @Nullable EnrollmentStatus status, @Nullable UUID mentorId, @Nullable UUID cohortId) {
        StringBuilder sql = new StringBuilder("select " + COLUMNS + " from enrollments where track_id = :trackId");
        Map<String, Object> params = new HashMap<>();
        params.put("trackId", trackId);
        if (status != null) {
            sql.append(" and status = :status");
            params.put("status", status.name());
        }
        if (mentorId != null) {
            sql.append(" and " + LED_BY);
            params.put("mentorId", mentorId);
        }
        if (cohortId != null) {
            sql.append(" and cohort_id = :cohortId");
            params.put("cohortId", cohortId);
        }
        return jdbc.sql(sql.toString())
                .params(params)
                .query(EnrollmentRepository::storedEnrollment)
                .list();
    }

    /**
     * The active enrollments of the track that are not in the excluded cohort.
     *
     * @param excludedCohortId {@code null} to exclude none
     * @param withoutCohort narrows to the enrollments in no cohort
     */
    public List<StoredEnrollment> findActiveByTrackOutside(
            UUID trackId, @Nullable UUID excludedCohortId, boolean withoutCohort) {
        StringBuilder sql = new StringBuilder(
                "select " + COLUMNS + " from enrollments where track_id = :trackId and status = 'ACTIVE'");
        Map<String, Object> params = new HashMap<>();
        params.put("trackId", trackId);
        if (withoutCohort) {
            sql.append(" and cohort_id is null");
        } else if (excludedCohortId != null) {
            sql.append(" and cohort_id is distinct from :cohortId");
            params.put("cohortId", excludedCohortId);
        }
        return jdbc.sql(sql.toString())
                .params(params)
                .query(EnrollmentRepository::storedEnrollment)
                .list();
    }

    /** The enrollments with the given ids, in any status; ids no enrollment has are left out. */
    public List<StoredEnrollment> findAll(Collection<UUID> enrollmentIds) {
        if (enrollmentIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select " + COLUMNS + " from enrollments where id = any(:ids)")
                .param("ids", UuidArray.of(enrollmentIds))
                .query(EnrollmentRepository::storedEnrollment)
                .list();
    }

    /**
     * Puts the enrollment into the cohort, or into none. The composite foreign key keeps the cohort one of the
     * enrollment's track.
     */
    public void setCohort(UUID enrollmentId, @Nullable UUID cohortId) {
        jdbc.sql("update enrollments set cohort_id = :cohortId where id = :id")
                .param("cohortId", cohortId, Types.OTHER)
                .param("id", enrollmentId)
                .update();
    }

    /**
     * The number of active enrollments each user leads, as a mentor of the enrollment or of its cohort and each once,
     * per track; a user who leads none on a track is left out of it, and so is a track without any.
     */
    public Map<UUID, Map<UUID, Integer>> countActiveLed(Collection<UUID> trackIds) {
        if (trackIds.isEmpty()) {
            return Map.of();
        }
        record Row(UUID trackId, UUID mentorId, int count) {}
        return jdbc
                .sql("""
                        select e.track_id, l.mentor_id, count(distinct e.id) as led
                        from enrollments e
                        join (select enrollment_id, null::uuid as cohort_id, mentor_id from enrollment_mentors
                              union all
                              select null::uuid, cohort_id, mentor_id from cohort_mentors) l
                            on l.enrollment_id = e.id or l.cohort_id = e.cohort_id
                        where e.track_id in (:ids) and e.status = 'ACTIVE'
                        group by e.track_id, l.mentor_id""")
                .param("ids", trackIds)
                .query((rs, rowNum) -> new Row(
                        rs.getObject("track_id", UUID.class), rs.getObject("mentor_id", UUID.class), rs.getInt("led")))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Row::trackId, Collectors.toMap(Row::mentorId, Row::count)));
    }

    /**
     * Every enrollment of the student, in any status: the active one first, then the ended ones by the end date and the
     * moment recorded, latest first (ENR-5).
     */
    public List<StoredEnrollment> findByStudent(UUID studentId) {
        return jdbc.sql("select " + COLUMNS + " from enrollments where student_id = :studentId"
                        + " order by status = 'ACTIVE' desc, end_date desc, ended_at desc, created_at desc, id")
                .param("studentId", studentId)
                .query(EnrollmentRepository::storedEnrollment)
                .list();
    }

    /**
     * Every active enrollment the user leads now, as a mentor of it or of its cohort, each once (ENR-11).
     */
    public List<LedEnrollment> findLedBy(UUID mentorId) {
        return jdbc.sql("select " + COLUMNS + ", exists (select 1 from enrollment_mentors m"
                        + " where m.enrollment_id = enrollments.id and m.mentor_id = :mentorId) as direct"
                        + " from enrollments where " + LED_BY)
                .param("mentorId", mentorId)
                .query((rs, rowNum) -> new LedEnrollment(storedEnrollment(rs, rowNum), rs.getBoolean("direct")))
                .list();
    }

    /** The students who have an active enrollment, on any track. */
    public List<UUID> findActiveStudentIds() {
        return jdbc.sql("select student_id from enrollments where status = 'ACTIVE'")
                .query((rs, rowNum) -> rs.getObject("student_id", UUID.class))
                .list();
    }

    /** The students who have an ended enrollment and no active one, on any track. */
    public List<UUID> findFormerStudentIds() {
        return jdbc.sql("""
                        select student_id from enrollments
                        group by student_id
                        having bool_and(status = 'ENDED')
                        """)
                .query((rs, rowNum) -> rs.getObject("student_id", UUID.class))
                .list();
    }

    /** Whether the student has an ended enrollment and no active one, on any track. */
    public boolean isFormerStudent(UUID studentId) {
        return jdbc.sql("""
                        select coalesce(bool_and(status = 'ENDED'), false)
                        from enrollments where student_id = :studentId
                        """).param("studentId", studentId).query(Boolean.class).single();
    }

    public boolean existActiveOnTrack(UUID trackId) {
        return jdbc.sql("select exists (select 1 from enrollments where track_id = :trackId and status = 'ACTIVE')")
                .param("trackId", trackId)
                .query(Boolean.class)
                .single();
    }

    public boolean existActiveLedOnTrack(UUID trackId, UUID mentorId) {
        return jdbc.sql("""
                        select exists (
                            select 1 from enrollments e
                            join enrollment_mentors m on m.enrollment_id = e.id
                            where e.track_id = :trackId and e.status = 'ACTIVE' and m.mentor_id = :mentorId
                        )
                        """)
                .param("trackId", trackId)
                .param("mentorId", mentorId)
                .query(Boolean.class)
                .single();
    }

    /**
     * Adds the mentor to the enrollment, unless they are one: the primary key decides, parallel inserts included
     * (ENR-9.4).
     *
     * @return whether a row was inserted
     */
    public boolean insertMentor(UUID enrollmentId, UUID mentorId, UUID assignedBy) {
        return jdbc.sql("""
                        insert into enrollment_mentors (enrollment_id, mentor_id, assigned_by)
                        values (:enrollmentId, :mentorId, :assignedBy)
                        on conflict do nothing""")
                        .param("enrollmentId", enrollmentId)
                        .param("mentorId", mentorId)
                        .param("assignedBy", assignedBy)
                        .update()
                > 0;
    }

    /** @return whether a row was deleted */
    public boolean deleteMentor(UUID enrollmentId, UUID mentorId) {
        return jdbc.sql("delete from enrollment_mentors where enrollment_id = :enrollmentId and mentor_id = :mentorId")
                        .param("enrollmentId", enrollmentId)
                        .param("mentorId", mentorId)
                        .update()
                > 0;
    }

    /**
     * Removes every mentor of the enrollment.
     *
     * @return the ids of the mentors removed
     */
    public List<UUID> deleteMentors(UUID enrollmentId) {
        return jdbc.sql("delete from enrollment_mentors where enrollment_id = :enrollmentId returning mentor_id")
                .param("enrollmentId", enrollmentId)
                .query((rs, rowNum) -> rs.getObject("mentor_id", UUID.class))
                .list();
    }

    public boolean isMentor(UUID enrollmentId, UUID userId) {
        return jdbc.sql("select exists (select 1 from enrollment_mentors"
                        + " where enrollment_id = :enrollmentId and mentor_id = :userId)")
                .param("enrollmentId", enrollmentId)
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }

    /** The mentors of each of the enrollments; an enrollment without one is left out. */
    public Map<UUID, Set<UUID>> mentorIds(Collection<UUID> enrollmentIds) {
        if (enrollmentIds.isEmpty()) {
            return Map.of();
        }
        record Row(UUID enrollmentId, UUID mentorId) {}
        return jdbc
                .sql("select enrollment_id, mentor_id from enrollment_mentors where enrollment_id in (:ids)")
                .param("ids", enrollmentIds)
                .query((rs, rowNum) ->
                        new Row(rs.getObject("enrollment_id", UUID.class), rs.getObject("mentor_id", UUID.class)))
                .list()
                .stream()
                .collect(Collectors.groupingBy(
                        Row::enrollmentId, Collectors.mapping(Row::mentorId, Collectors.toSet())));
    }

    private static StoredEnrollment storedEnrollment(ResultSet rs, int rowNum) throws SQLException {
        return new StoredEnrollment(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("track_id", UUID.class),
                rs.getObject("start_date", LocalDate.class),
                EnrollmentStatus.valueOf(rs.getString("status")),
                rs.getObject("cohort_id", UUID.class),
                rs.getObject("end_date", LocalDate.class),
                outcome(rs.getString("outcome")));
    }

    private static @Nullable EnrollmentOutcome outcome(@Nullable String outcome) {
        return outcome == null ? null : EnrollmentOutcome.valueOf(outcome);
    }
}
