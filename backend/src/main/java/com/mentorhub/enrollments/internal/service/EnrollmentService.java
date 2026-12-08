package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.EnrollmentProblems;
import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.enrollments.internal.persistence.CohortRepository;
import com.mentorhub.enrollments.internal.persistence.EnrollmentRepository;
import com.mentorhub.enrollments.internal.persistence.LedEnrollment;
import com.mentorhub.enrollments.internal.persistence.StoredCohort;
import com.mentorhub.enrollments.internal.persistence.StoredEnrollment;
import com.mentorhub.tracks.TrackDirectory;
import com.mentorhub.tracks.TrackEnrollmentHistory;
import com.mentorhub.tracks.TrackSummary;
import com.mentorhub.users.CurrentUser;
import com.mentorhub.users.CurrentUserProvider;
import com.mentorhub.users.DirectoryPage;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.HistoryCohort;
import com.mentorhub.users.HistoryTrack;
import com.mentorhub.users.Role;
import com.mentorhub.users.UserDirectory;
import com.mentorhub.users.UserEnrollmentHistory;
import com.mentorhub.web.ConflictException;
import com.mentorhub.web.NotFoundException;
import com.mentorhub.web.ValidationException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Enrollments (ENR). The controller checks the permission; this service checks, in order, the request, the track or the
 * enrollment (404), the relation for a caller who may enroll only on the tracks they coordinate (403), then the
 * conflicts (409). The mentors of an enrollment are managed under the same relation to the enrollment's track. The
 * mentors who lead an enrollment are its own and, while it is active, those of its cohort (COH-9), derived at each
 * read.
 *
 * <p>Enrolling and assigning a mentor of an enrollment lock the track's row first
 * ({@link TrackDirectory#lockForEnrollment}), so enrolling on a track and archiving it, or assigning a mentor and
 * removing them from the track, run one after another (TRK-5.6, ENR-13.7); no other lock is taken. One active enrollment per student is decided by
 * the unique index the insert relies on (ENR-2.6).
 */
@Service
public class EnrollmentService {

    private final CurrentUserProvider currentUser;
    private final EnrollmentRepository enrollments;
    private final CohortRepository cohorts;
    private final TrackDirectory tracks;
    private final TrackEnrollmentHistory trackHistory;
    private final UserDirectory users;
    private final UserEnrollmentHistory userHistory;
    private final MentorLoads loads;

    EnrollmentService(
            CurrentUserProvider currentUser,
            EnrollmentRepository enrollments,
            CohortRepository cohorts,
            TrackDirectory tracks,
            TrackEnrollmentHistory trackHistory,
            UserDirectory users,
            UserEnrollmentHistory userHistory,
            MentorLoads loads) {
        this.loads = loads;
        this.currentUser = currentUser;
        this.enrollments = enrollments;
        this.cohorts = cohorts;
        this.tracks = tracks;
        this.trackHistory = trackHistory;
        this.users = users;
        this.userHistory = userHistory;
    }

    /**
     * The enrollments of an active or an archived track, sorted by the student's name, then email, then id.
     *
     * @param mentorId narrows to the enrollments the user leads (ENR-15); {@code null} for all
     * @param cohortId narrows to the enrollments in the cohort (ENR-4); a cohort of another track, or an id no cohort
     *     has, gives an empty page; {@code null} for all
     */
    @Transactional(readOnly = true)
    public EnrollmentPage<TrackEnrollmentItem> listOfTrack(
            UUID trackId, @Nullable UUID mentorId, @Nullable UUID cohortId, int page, int size) {
        if (tracks.find(trackId).isEmpty()) {
            throw new NotFoundException();
        }
        List<StoredEnrollment> ofTrack = enrollments.findByTrack(trackId, mentorId, cohortId);
        // Keyed by student over every status: holds only while a student has at most one enrollment on a
        // track. Once an enrollment can end and the student return, toMap throws on the duplicate key.
        Map<UUID, StoredEnrollment> byStudent =
                ofTrack.stream().collect(Collectors.toMap(StoredEnrollment::studentId, Function.identity()));
        DirectoryPage students = users.findUsers(byStudent.keySet(), page, size);
        List<StoredEnrollment> onPage = students.items().stream()
                .map(student -> stored(byStudent.get(student.id()), student))
                .toList();
        Map<UUID, List<LeadingMentor>> mentors = leadingMentors(onPage);
        Map<UUID, StoredCohort> cohortById = cohorts.findAll(onPage.stream()
                .map(StoredEnrollment::cohortId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<TrackEnrollmentItem> items = new ArrayList<>();
        for (int i = 0; i < onPage.size(); i++) {
            StoredEnrollment enrollment = onPage.get(i);
            items.add(item(
                    enrollment,
                    students.items().get(i),
                    namedCohort(cohortById, enrollment.cohortId()),
                    mentors.getOrDefault(enrollment.id(), List.of())));
        }
        return new EnrollmentPage<>(items, page, size, students.totalItems());
    }

    /**
     * The active users with the student role and no active enrollment.
     *
     * @param q searched in the email, first and last name after trimming; blank means no search
     * @throws ValidationException for {@code q}
     * @throws AccessDeniedException when the caller may enroll only on tracks they coordinate, and does not coordinate
     *     this one
     * @throws ConflictException {@link EnrollmentProblems#TRACK_ARCHIVED}
     */
    @Transactional(readOnly = true)
    public EnrollmentPage<DirectoryUser> candidates(UUID trackId, @Nullable String q, int page, int size) {
        String text = EnrollmentRules.searchText(q);
        TrackSummary track = tracks.find(trackId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, currentUser.currentUser(), trackId);
        if (track.archived()) {
            throw trackArchived();
        }
        DirectoryPage candidates =
                users.findActiveUsersWithRole(Role.STUDENT, text, enrollments.findActiveStudentIds(), page, size);
        return new EnrollmentPage<>(candidates.items(), page, size, candidates.totalItems());
    }

    /**
     * Enrolls the student on the track from the start date, into the cohort if one is given, recorded in the track's
     * and the student's history.
     *
     * @param cohortId a cohort of the track; {@code null} for none
     * @throws AccessDeniedException when the caller may enroll only on tracks they coordinate, and does not coordinate
     *     this one
     * @throws ConflictException {@link EnrollmentProblems#TRACK_ARCHIVED}, {@link EnrollmentProblems#COHORT_NOT_ELIGIBLE},
     *     {@link EnrollmentProblems#STUDENT_NOT_ELIGIBLE} or {@link EnrollmentProblems#STUDENT_ALREADY_ENROLLED}, in this
     *     order
     */
    @Transactional
    public TrackEnrollmentItem enroll(UUID trackId, UUID studentId, LocalDate startDate, @Nullable UUID cohortId) {
        CurrentUser caller = currentUser.currentUser();
        TrackSummary track = tracks.lockForEnrollment(trackId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, caller, trackId);
        if (track.archived()) {
            throw trackArchived();
        }
        // Read under the track's lock, which deleting a cohort takes too (COH-4).
        StoredCohort cohort = cohortId == null
                ? null
                : cohorts.findOnTrack(trackId, cohortId)
                        .orElseThrow(() -> new ConflictException(
                                EnrollmentProblems.COHORT_NOT_ELIGIBLE, "The track has no cohort with this id."));
        if (!users.isActiveWithRole(studentId, Role.STUDENT)) {
            throw new ConflictException(
                    EnrollmentProblems.STUDENT_NOT_ELIGIBLE,
                    "Only an active user with the student role can be enrolled.");
        }
        StoredEnrollment enrollment = enrollments
                .insertIfNoActive(studentId, trackId, cohortId, startDate, caller.id())
                .orElseThrow(() -> new ConflictException(
                        EnrollmentProblems.STUDENT_ALREADY_ENROLLED, "The student already has an active enrollment."));
        HistoryCohort historyCohort = cohort == null ? null : new HistoryCohort(cohort.id(), cohort.name());
        trackHistory.recordStudentEnrolled(caller.id(), trackId, studentId, startDate, historyCohort);
        userHistory.recordEnrolled(
                caller.id(),
                studentId,
                new HistoryTrack(track.id(), track.code(), track.name()),
                startDate,
                historyCohort);
        return item(enrollment);
    }

    /**
     * The active users with the mentor role who are mentors of the enrollment's track and not mentors of the
     * enrollment, a mentor of its cohort included, each with what they lead on the track.
     *
     * @param q searched in the email, first and last name after trimming; blank means no search
     * @throws ValidationException for {@code q}
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     */
    @Transactional(readOnly = true)
    public EnrollmentPage<MentorCandidateItem> mentorCandidates(
            UUID enrollmentId, @Nullable String q, int page, int size) {
        String text = EnrollmentRules.searchText(q);
        StoredEnrollment enrollment = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, currentUser.currentUser(), enrollment.trackId());
        DirectoryPage candidates = users.findActiveUsersWithRoleAmong(
                tracks.mentorIds(enrollment.trackId()),
                Role.MENTOR,
                text,
                enrollments.mentorIds(List.of(enrollmentId)).getOrDefault(enrollmentId, Set.of()),
                page,
                size);
        return loads.page(enrollment.trackId(), candidates, page, size);
    }

    /**
     * Assigns a mentor of the enrollment's track as a mentor of the enrollment, recorded in the track's, the student's
     * and the mentor's history. A mentor of the enrollment is not checked again and changes nothing; parallel assignments are decided by the
     * primary key, and only the one that inserts records (ENR-9.4).
     *
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link EnrollmentProblems#MENTOR_NOT_ELIGIBLE}
     */
    @Transactional
    public TrackEnrollmentItem assignMentor(UUID enrollmentId, UUID userId) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        // An enrollment never changes its track, which is never deleted.
        tracks.lockForEnrollment(enrollment.trackId());
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        if (!enrollments.isMentor(enrollmentId, userId)) {
            if (!users.isActiveWithRole(userId, Role.MENTOR) || !tracks.isMentor(enrollment.trackId(), userId)) {
                throw new ConflictException(
                        EnrollmentProblems.MENTOR_NOT_ELIGIBLE,
                        "Only an active user with the mentor role who is a mentor of the track can be assigned.");
            }
            if (enrollments.insertMentor(enrollmentId, userId, caller.id())) {
                trackHistory.recordMentorAssigned(caller.id(), enrollment.trackId(), enrollment.studentId(), userId);
                userHistory.recordMentorAssigned(
                        caller.id(), enrollment.studentId(), userId, historyTrack(enrollment.trackId()));
            }
        }
        return item(enrollment);
    }

    /**
     * Ends the active enrollment with the end date and the outcome (ENR-16).
     *
     * @return the enrollment after the change
     */
    @Transactional
    public TrackEnrollmentItem end(UUID enrollmentId, LocalDate endDate, EnrollmentOutcome outcome) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }

    /**
     * Returns the ended enrollment to active (ENR-17); an active one changes nothing.
     *
     * @return the enrollment after the change
     */
    @Transactional
    public TrackEnrollmentItem returnToActive(UUID enrollmentId) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }

    /**
     * Removes the mentor from the enrollment, recorded in the track's, the student's and the mentor's history. A user
     * who is not a mentor of the enrollment, or an id no user has, changes nothing.
     *
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     */
    @Transactional
    public TrackEnrollmentItem removeMentor(UUID enrollmentId, UUID userId) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        if (enrollments.deleteMentor(enrollmentId, userId)) {
            trackHistory.recordMentorRemoved(caller.id(), enrollment.trackId(), enrollment.studentId(), userId);
            userHistory.recordMentorRemoved(
                    caller.id(), enrollment.studentId(), userId, historyTrack(enrollment.trackId()));
        }
        return item(enrollment);
    }

    /**
     * The caller's own enrollments, newest first, with the coordinators and the mentors to contact: those of the
     * enrollment and of its cohort, each once.
     */
    @Transactional(readOnly = true)
    public List<OwnEnrollment> mine() {
        List<StoredEnrollment> own =
                enrollments.findByStudent(currentUser.currentUser().id());
        if (own.isEmpty()) {
            return List.of();
        }
        Map<UUID, TrackSummary> trackById = tracksOf(own);
        Map<UUID, List<LeadingMentor>> mentors = leadingMentors(own);
        return own.stream()
                .map(enrollment -> new OwnEnrollment(
                        enrollment.id(),
                        track(trackById, enrollment.trackId()),
                        enrollment.startDate(),
                        enrollment.status(),
                        null,
                        null,
                        users.findActiveContactsWithRole(tracks.coordinatorIds(enrollment.trackId()), Role.COORDINATOR),
                        users.findActiveContactsWithRole(
                                mentors.getOrDefault(enrollment.id(), List.of()).stream()
                                        .map(mentor -> mentor.user().id())
                                        .toList(),
                                Role.MENTOR)))
                .toList();
    }

    /**
     * The enrollments the caller leads now, as a mentor of the enrollment or of its cohort, each once, sorted by the
     * student's name, then email, then id. The controller checks the permission; the relation is the filter itself
     * (ENR-11).
     */
    @Transactional(readOnly = true)
    public EnrollmentPage<MentoredEnrollmentItem> mentored(int page, int size) {
        // Keyed by student: holds only while a student has at most one enrollment. Once an enrollment can end and
        // the student return, toMap throws on the duplicate key.
        Map<UUID, LedEnrollment> byStudent = enrollments
                .findLedBy(currentUser.currentUser().id())
                .stream()
                .collect(Collectors.toMap(led -> led.enrollment().studentId(), Function.identity()));
        DirectoryPage students = users.findUsers(byStudent.keySet(), page, size);
        List<LedEnrollment> onPage = students.items().stream()
                .map(student -> led(byStudent.get(student.id()), student))
                .toList();
        List<StoredEnrollment> stored =
                onPage.stream().map(LedEnrollment::enrollment).toList();
        Map<UUID, TrackSummary> trackById = tracksOf(stored);
        Map<UUID, StoredCohort> cohortById = cohorts.findAll(stored.stream()
                .map(StoredEnrollment::cohortId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<MentoredEnrollmentItem> items = new ArrayList<>();
        for (int i = 0; i < onPage.size(); i++) {
            StoredEnrollment enrollment = stored.get(i);
            items.add(new MentoredEnrollmentItem(
                    enrollment.id(),
                    students.items().get(i),
                    track(trackById, enrollment.trackId()),
                    enrollment.startDate(),
                    enrollment.status(),
                    namedCohort(cohortById, enrollment.cohortId()),
                    !onPage.get(i).direct()));
        }
        return new EnrollmentPage<>(items, page, size, students.totalItems());
    }

    private Map<UUID, TrackSummary> tracksOf(List<StoredEnrollment> list) {
        return tracks.findTracks(list.stream().map(StoredEnrollment::trackId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(TrackSummary::id, Function.identity()));
    }

    private TrackEnrollmentItem item(StoredEnrollment enrollment) {
        DirectoryUser student = users.findUsers(List.of(enrollment.studentId())).getFirst();
        UUID cohortId = enrollment.cohortId();
        return item(
                enrollment,
                student,
                cohortId == null ? null : namedCohort(cohorts.findAll(List.of(cohortId)), cohortId),
                leadingMentors(List.of(enrollment)).getOrDefault(enrollment.id(), List.of()));
    }

    /**
     * The mentors who lead each enrollment, in the directory's order: by name, then email, then id. An enrollment
     * without one is left out.
     */
    private Map<UUID, List<LeadingMentor>> leadingMentors(List<StoredEnrollment> list) {
        Map<UUID, Set<UUID>> direct =
                enrollments.mentorIds(list.stream().map(StoredEnrollment::id).toList());
        Map<UUID, Set<UUID>> ofCohort = cohorts.mentorIds(list.stream()
                .filter(enrollment -> enrollment.status() == EnrollmentStatus.ACTIVE)
                .map(StoredEnrollment::cohortId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Set<UUID> all = new HashSet<>();
        direct.values().forEach(all::addAll);
        ofCohort.values().forEach(all::addAll);
        if (all.isEmpty()) {
            return Map.of();
        }
        List<DirectoryUser> mentors = users.findUsers(all);
        Map<UUID, List<LeadingMentor>> result = new HashMap<>();
        for (StoredEnrollment enrollment : list) {
            Set<UUID> own = direct.getOrDefault(enrollment.id(), Set.of());
            UUID cohortId = enrollment.cohortId();
            Set<UUID> throughCohort = cohortId == null || enrollment.status() != EnrollmentStatus.ACTIVE
                    ? Set.of()
                    : ofCohort.getOrDefault(cohortId, Set.of());
            List<LeadingMentor> leading = mentors.stream()
                    .filter(mentor -> own.contains(mentor.id()) || throughCohort.contains(mentor.id()))
                    .map(mentor -> new LeadingMentor(mentor, !own.contains(mentor.id())))
                    .toList();
            if (!leading.isEmpty()) {
                result.put(enrollment.id(), leading);
            }
        }
        return result;
    }

    // An enrollment references its track, which is never deleted.
    private HistoryTrack historyTrack(UUID trackId) {
        TrackSummary track = tracks.find(trackId)
                .orElseThrow(() -> new IllegalStateException("Enrollment track " + trackId + " is not a stored track"));
        return new HistoryTrack(track.id(), track.code(), track.name());
    }

    // An enrollment references its track and its student, neither of which is ever deleted.
    private static LedEnrollment led(@Nullable LedEnrollment enrollment, DirectoryUser student) {
        if (enrollment == null) {
            throw new IllegalStateException("No enrollment of student " + student.id());
        }
        return enrollment;
    }

    // An enrollment references its track and its student, neither of which is ever deleted.
    private static StoredEnrollment stored(@Nullable StoredEnrollment enrollment, DirectoryUser student) {
        if (enrollment == null) {
            throw new IllegalStateException("No enrollment of student " + student.id());
        }
        return enrollment;
    }

    private static TrackEnrollmentItem item(
            StoredEnrollment enrollment,
            DirectoryUser student,
            @Nullable NamedCohort cohort,
            List<LeadingMentor> mentors) {
        return new TrackEnrollmentItem(
                enrollment.id(), student, enrollment.startDate(), enrollment.status(), null, null, cohort, mentors);
    }

    // An enrollment's cohort is a stored cohort: the foreign key keeps it from being deleted.
    private static @Nullable NamedCohort namedCohort(Map<UUID, StoredCohort> cohortById, @Nullable UUID cohortId) {
        if (cohortId == null) {
            return null;
        }
        StoredCohort cohort = cohortById.get(cohortId);
        if (cohort == null) {
            throw new IllegalStateException("Enrollment cohort " + cohortId + " is not a stored cohort");
        }
        return new NamedCohort(cohort.id(), cohort.name());
    }

    private static TrackSummary track(Map<UUID, TrackSummary> trackById, UUID trackId) {
        TrackSummary track = trackById.get(trackId);
        if (track == null) {
            throw new IllegalStateException("Enrollment track " + trackId + " is not a stored track");
        }
        return track;
    }

    private static ConflictException trackArchived() {
        return EnrollmentRules.trackArchived("The track is archived; restore it to enroll students.");
    }
}
