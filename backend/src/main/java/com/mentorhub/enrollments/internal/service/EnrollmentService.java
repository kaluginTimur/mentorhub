package com.mentorhub.enrollments.internal.service;

import com.mentorhub.enrollments.internal.EnrollmentProblems;
import com.mentorhub.enrollments.internal.domain.EnrollmentOutcome;
import com.mentorhub.enrollments.internal.domain.EnrollmentSort;
import com.mentorhub.enrollments.internal.domain.EnrollmentStatus;
import com.mentorhub.enrollments.internal.persistence.CohortRepository;
import com.mentorhub.enrollments.internal.persistence.EnrollmentRepository;
import com.mentorhub.enrollments.internal.persistence.LedEnrollment;
import com.mentorhub.enrollments.internal.persistence.StoredCohort;
import com.mentorhub.enrollments.internal.persistence.StoredEnrollment;
import com.mentorhub.shared.CountedItems;
import com.mentorhub.shared.ResultPage;
import com.mentorhub.shared.SearchText;
import com.mentorhub.tracks.TrackDirectory;
import com.mentorhub.tracks.TrackEnrollmentHistory;
import com.mentorhub.tracks.TrackSummary;
import com.mentorhub.users.CurrentUser;
import com.mentorhub.users.CurrentUserProvider;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.HistoryCohort;
import com.mentorhub.users.HistoryTrack;
import com.mentorhub.users.Role;
import com.mentorhub.users.StudentInvitations;
import com.mentorhub.users.StudentInvitations.CorrectedLink;
import com.mentorhub.users.StudentInvitations.InvitedStudent;
import com.mentorhub.users.StudentInvitations.NewStudent;
import com.mentorhub.users.StudentInvitations.ReissuedLink;
import com.mentorhub.users.StudentInvitations.StudentInvitation;
import com.mentorhub.users.StudentInvitations.StudentLink;
import com.mentorhub.users.UserDirectory;
import com.mentorhub.users.UserEnrollmentHistory;
import com.mentorhub.web.ConflictException;
import com.mentorhub.web.FieldViolation;
import com.mentorhub.web.NotFoundException;
import com.mentorhub.web.Problems;
import com.mentorhub.web.ValidationException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enrollments (ENR). The controller checks the permission; this service checks, in order, the request, the track or the
 * enrollment (404), the relation for a caller who may enroll only on the tracks they coordinate (403), then the
 * conflicts (409). The mentors of an enrollment are managed under the same relation to the enrollment's track. The
 * mentors who lead an active enrollment are its own and those of its cohort (COH-9), derived at each read; an ended
 * enrollment has none (ENR-16): its end removes its own, and the cohort's when the cohort finishes, and names them in
 * the histories.
 *
 * <p>Enrolling, ending and returning an enrollment and changing its mentors lock the track's row first
 * ({@link TrackDirectory#lockForEnrollment}), the lock that archiving, the changes of the track's mentors and of its
 * cohorts, their mentors included, take too, and only then read the enrollment. So these changes of one track run one
 * after another (TRK-5.6, ENR-13.7, ENR-16.5, ENR-16.7, ENR-17.6, COH-9.8, COH-9.9). Enrolling, ending and returning
 * then lock the student's row
 * ({@link StudyAccess}), so that these changes of one student on different tracks run one after another too
 * (ENR-18.5); ending locks the open invitation for the student's email before that row, as accepting it does
 * (INV-23). No other lock is taken. One active enrollment per student is decided by the unique index that the
 * insert and the return rely on (ENR-2.6, ENR-17.4).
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
    private final Clock clock;
    private final CohortMentorRemovals removals;
    private final StudyAccess study;
    private final StudentInvitations studentInvitations;

    EnrollmentService(
            CurrentUserProvider currentUser,
            EnrollmentRepository enrollments,
            CohortRepository cohorts,
            TrackDirectory tracks,
            TrackEnrollmentHistory trackHistory,
            UserDirectory users,
            UserEnrollmentHistory userHistory,
            MentorLoads loads,
            Clock clock,
            CohortMentorRemovals removals,
            StudyAccess study,
            StudentInvitations studentInvitations) {
        this.studentInvitations = studentInvitations;
        this.removals = removals;
        this.study = study;
        this.loads = loads;
        this.clock = clock;
        this.currentUser = currentUser;
        this.enrollments = enrollments;
        this.cohorts = cohorts;
        this.tracks = tracks;
        this.trackHistory = trackHistory;
        this.users = users;
        this.userHistory = userHistory;
    }

    /**
     * The enrollments of an active or an archived track that the query's filters leave, in its order: by the student's
     * name and then email, both in the direction, or by a date in the direction, those without an end date last, and
     * then by the student's name and email ascending. One student's enrollments that are still equal are always active
     * first, then by the latest end date, then the latest start date, then by id.
     *
     * @return with the invitation of each student of an active enrollment who has not signed in when the caller may
     *     enroll on the track (ENR-1), read for the page at once
     * @throws ValidationException for {@code q}
     */
    @Transactional(readOnly = true)
    public ResultPage<TrackEnrollmentItem> listOfTrack(UUID trackId, TrackEnrollmentQuery query) {
        String text = SearchText.check(query.text(), EnrollmentRules.MAX_QUERY_LENGTH);
        if (tracks.find(trackId).isEmpty()) {
            throw new NotFoundException();
        }
        int page = query.page();
        int size = query.size();
        // The names belong to the users module, so the order is made here and the page is cut from every enrollment
        // left; they are bounded by the track.
        Map<UUID, List<StoredEnrollment>> byStudent =
                enrollments.findByTrack(trackId, query.status(), query.mentorId(), query.cohortId()).stream()
                        .sorted(OF_ONE_STUDENT)
                        .collect(Collectors.groupingBy(StoredEnrollment::studentId));
        List<DirectoryUser> students = byStudent.isEmpty() ? List.of() : users.findUsers(byStudent.keySet(), text);
        if (query.sort() == EnrollmentSort.STUDENT && query.descending()) {
            students = students.reversed();
        }
        List<StoredEnrollment> all = new ArrayList<>();
        for (DirectoryUser student : students) {
            all.addAll(byStudent.getOrDefault(student.id(), List.of()));
        }
        // The sort is stable: the enrollments of one date stay by student, and one student's in their own order.
        switch (query.sort()) {
            case STUDENT -> {}
            case START_DATE -> all.sort(byDate(StoredEnrollment::startDate, query.descending()));
            case END_DATE -> all.sort(byDate(StoredEnrollment::endDate, query.descending()));
        }
        Map<UUID, DirectoryUser> studentById =
                students.stream().collect(Collectors.toMap(DirectoryUser::id, Function.identity()));
        int from = (int) Math.min((long) page * size, all.size());
        int to = (int) Math.min((long) from + size, all.size());
        List<StoredEnrollment> onPage = all.subList(from, to);
        List<DirectoryUser> studentOf = onPage.stream()
                .map(enrollment -> Objects.requireNonNull(studentById.get(enrollment.studentId())))
                .toList();
        Map<UUID, List<LeadingMentor>> mentors = leadingMentors(onPage);
        Map<UUID, StudentInvitation> invitations = EnrollmentRules.mayEnroll(tracks, currentUser.currentUser(), trackId)
                ? invitations(onPage, studentOf)
                : Map.of();
        Map<UUID, StoredCohort> cohortById = cohorts.findAll(onPage.stream()
                .map(StoredEnrollment::cohortId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<TrackEnrollmentItem> items = new ArrayList<>();
        for (int i = 0; i < onPage.size(); i++) {
            StoredEnrollment enrollment = onPage.get(i);
            items.add(item(
                    enrollment,
                    studentOf.get(i),
                    namedCohort(cohortById, enrollment.cohortId()),
                    mentors.getOrDefault(enrollment.id(), List.of()),
                    enrollment.status() == EnrollmentStatus.ACTIVE ? invitations.get(enrollment.studentId()) : null));
        }
        return new ResultPage<>(items, page, size, all.size());
    }

    /**
     * The active users with the student role and no active enrollment, and the former students (ENR-18).
     *
     * @param q searched in the email, first and last name after trimming; blank means no search
     * @throws ValidationException for {@code q}
     * @throws AccessDeniedException when the caller may enroll only on tracks they coordinate, and does not coordinate
     *     this one
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED}
     */
    @Transactional(readOnly = true)
    public ResultPage<DirectoryUser> candidates(UUID trackId, @Nullable String q, int page, int size) {
        String text = SearchText.check(q, EnrollmentRules.MAX_QUERY_LENGTH);
        TrackSummary track = tracks.find(trackId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, currentUser.currentUser(), trackId);
        if (track.archived()) {
            throw trackArchived();
        }
        CountedItems<DirectoryUser> candidates = study.candidates(text, page, size);
        return new ResultPage<>(candidates.items(), page, size, candidates.totalItems());
    }

    /**
     * Enrolls the student on the track from the start date, into the cohort if one is given, recorded in the track's
     * and the student's history. A former student is given their access back (ENR-18).
     *
     * @param cohortId a cohort of the track; {@code null} for none
     * @throws AccessDeniedException when the caller may enroll only on tracks they coordinate, and does not coordinate
     *     this one
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED}, {@link EnrollmentProblems#COHORT_NOT_ELIGIBLE},
     *     {@link Problems#STUDENT_NOT_ELIGIBLE} or {@link EnrollmentProblems#STUDENT_ALREADY_ENROLLED}, in this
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
        study.lock(List.of(studentId));
        if (!users.isActiveWithRole(studentId, Role.STUDENT) && !study.isFormerStudent(studentId)) {
            throw new ConflictException(
                    Problems.STUDENT_NOT_ELIGIBLE,
                    "Only an active user with the student role or a former student can be enrolled.");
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
        study.started(caller.id(), studentId);
        return item(enrollment);
    }

    /**
     * Enrolls a person who is not a user yet (ENR-19): creates the user with the student role and no linked identity and
     * gives them an invitation ({@link StudentInvitations#create}), then enrolls them as {@link #enroll} does, in one
     * transaction. The new user needs no lock of their own: no other transaction can see them before the commit.
     *
     * @param cohortId a cohort of the track; {@code null} for none
     * @throws com.mentorhub.web.ValidationException for {@code firstName}, {@code lastName} and {@code email}
     * @throws AccessDeniedException when the caller may enroll only on tracks they coordinate, and does not coordinate
     *     this one
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED}, {@link EnrollmentProblems#COHORT_NOT_ELIGIBLE}, then
     *     those of {@link StudentInvitations#create}, in this order
     */
    @Transactional
    public NewStudentEnrollmentItem enrollNew(
            UUID trackId,
            @Nullable String firstName,
            @Nullable String lastName,
            @Nullable String email,
            LocalDate startDate,
            @Nullable UUID cohortId,
            boolean sendEmail) {
        NewStudent student = studentInvitations.validate(firstName, lastName, email);
        CurrentUser caller = currentUser.currentUser();
        TrackSummary track = tracks.lockForEnrollment(trackId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, caller, trackId);
        if (track.archived()) {
            throw trackArchived();
        }
        StoredCohort cohort = cohortId == null
                ? null
                : cohorts.findOnTrack(trackId, cohortId)
                        .orElseThrow(() -> new ConflictException(
                                EnrollmentProblems.COHORT_NOT_ELIGIBLE, "The track has no cohort with this id."));
        InvitedStudent invited = studentInvitations.create(caller.id(), student, sendEmail);
        StoredEnrollment enrollment = enrollments
                .insertIfNoActive(invited.userId(), trackId, cohortId, startDate, caller.id())
                .orElseThrow(() -> new IllegalStateException("A new student already has an active enrollment"));
        HistoryCohort historyCohort = cohort == null ? null : new HistoryCohort(cohort.id(), cohort.name());
        trackHistory.recordStudentEnrolled(caller.id(), trackId, invited.userId(), startDate, historyCohort);
        userHistory.recordEnrolled(caller.id(), invited.userId(), historyTrack(track), startDate, historyCohort);
        return new NewStudentEnrollmentItem(
                item(enrollment), invited.link(), invited.expiresAt(), invited.invitationReused());
    }

    /**
     * The link of the pending invitation of the enrollment's student who has not signed in (INV-22). Takes no lock: a parallel new link may make the returned link stale, as for INV-8.
     *
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, then those of
     *     {@link StudentInvitations#link}
     */
    @Transactional(readOnly = true)
    public StudentLink invitationLink(UUID enrollmentId) {
        StoredEnrollment enrollment = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, currentUser.currentUser(), enrollment.trackId());
        if (enrollment.status() != EnrollmentStatus.ACTIVE) {
            throw enrollmentNotActive();
        }
        return studentInvitations.link(enrollment.studentId());
    }

    /**
     * Gives the enrollment's student who has not signed in a new link, or a new invitation when none is open (INV-22).
     * Under the track's lock, then the locks {@link StudentInvitations#reissue} takes.
     *
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, then those of
     *     {@link StudentInvitations#reissue}; an archived track has no active enrollment (TRK-5)
     */
    @Transactional
    public ReissuedLink reissueInvitationLink(UUID enrollmentId, boolean sendEmail) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        if (enrollment.status() != EnrollmentStatus.ACTIVE) {
            throw enrollmentNotActive();
        }
        return studentInvitations.reissue(caller.id(), enrollment.studentId(), sendEmail);
    }

    /**
     * Corrects the names and the email of the enrollment's student who has not signed in (ENR-20), and gives the student
     * an invitation for the new email when one for the old email was open. Under the track's lock, which serializes this
     * with the other changes of the student's active enrollment (a new link, an end, another correction), then the
     * locks {@link StudentInvitations#correct} takes. Recorded in the student's history only, not the track's.
     *
     * @throws com.mentorhub.web.ValidationException for {@code firstName}, {@code lastName} and {@code email}
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, then those of
     *     {@link StudentInvitations#correct}; an archived track has no active enrollment (TRK-5)
     */
    @Transactional
    public CorrectedStudentItem correctStudent(
            UUID enrollmentId,
            @Nullable String firstName,
            @Nullable String lastName,
            @Nullable String email,
            boolean sendEmail) {
        NewStudent corrected = studentInvitations.validate(firstName, lastName, email);
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        if (enrollment.status() != EnrollmentStatus.ACTIVE) {
            throw enrollmentNotActive();
        }
        Optional<CorrectedLink> link =
                studentInvitations.correct(caller.id(), enrollment.studentId(), corrected, sendEmail);
        return new CorrectedStudentItem(item(enrollment), link.orElse(null));
    }

    /**
     * The active users with the mentor role who are mentors of the enrollment's track and not mentors of the
     * enrollment, a mentor of its cohort included, each with what they lead on the track.
     *
     * @param q searched in the email, first and last name after trimming; blank means no search
     * @throws ValidationException for {@code q}
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED},
     *     {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE} or {@link Problems#STUDENT_NOT_ELIGIBLE}, in this
     *     order
     */
    @Transactional(readOnly = true)
    public ResultPage<MentorCandidateItem> mentorCandidates(UUID enrollmentId, @Nullable String q, int page, int size) {
        String text = SearchText.check(q, EnrollmentRules.MAX_QUERY_LENGTH);
        StoredEnrollment enrollment = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        EnrollmentRules.checkRelation(tracks, currentUser.currentUser(), enrollment.trackId());
        checkActive(trackOf(enrollment), enrollment);
        checkStudentEligible(enrollment);
        CountedItems<DirectoryUser> candidates = users.findActiveUsersWithRoleAmong(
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
     * and the mentor's history. Assigning a mentor of the enrollment again changes nothing, and neither they nor the
     * student are checked for it (ENR-9.8); parallel assignments are decided by the primary key, and only the one that
     * inserts records (ENR-9.4).
     *
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED}, then
     *     {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, then {@link Problems#STUDENT_NOT_ELIGIBLE}, then
     *     {@link Problems#MENTOR_NOT_ELIGIBLE}
     */
    @Transactional
    public TrackEnrollmentItem assignMentor(UUID enrollmentId, UUID userId) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        checkActive(trackOf(enrollment), enrollment);
        if (!enrollments.isMentor(enrollmentId, userId)) {
            checkStudentEligible(enrollment);
            if (!users.isActiveWithRole(userId, Role.MENTOR) || !tracks.isMentor(enrollment.trackId(), userId)) {
                throw new ConflictException(
                        Problems.MENTOR_NOT_ELIGIBLE,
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
     * Ends the active enrollment with the end date and the outcome, recorded in the track's, the student's and each of
     * its mentors' history (ENR-16, ENR-6.4). It keeps its cohort and loses its mentors, and the cohort loses its own when
     * it finishes (COH-9). A student left without an active enrollment loses access (ENR-18).
     *
     * @param endDate not after the center's current date, and not before the start date or, when the start date is
     *     still ahead, the current date
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED} or
     *     {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, in this order
     * @throws ValidationException for {@code endDate}, after the conflicts
     */
    @Transactional
    public TrackEnrollmentItem end(UUID enrollmentId, LocalDate endDate, EnrollmentOutcome outcome) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        TrackSummary track = trackOf(enrollment);
        checkActive(track, enrollment);
        checkEndDate(List.of(enrollment), endDate);
        study.lockForEnd(List.of(enrollment.studentId()));
        storeEnd(caller, track, enrollment, endDate, outcome);
        return item(reread(enrollmentId));
    }

    /**
     * Checks the end date against each active enrollment as ENR-16 does for one: not after the center's current date,
     * and not before the start date or, when the start date is still ahead, the current date. The caller holds the
     * track's lock.
     *
     * @throws ValidationException for {@code endDate}, naming the latest bound the date breaks
     */
    void checkEndDate(List<StoredEnrollment> active, LocalDate endDate) {
        LocalDate today = LocalDate.now(clock);
        if (endDate.isAfter(today)) {
            throw new ValidationException(List.of(new FieldViolation("endDate", "must not be after the current date")));
        }
        LocalDate earliest = active.stream()
                .map(enrollment -> enrollment.startDate().isAfter(today) ? today : enrollment.startDate())
                .max(Comparator.naturalOrder())
                .orElse(endDate);
        if (endDate.isBefore(earliest)) {
            throw new ValidationException(List.of(new FieldViolation(
                    "endDate",
                    earliest.equals(today)
                            ? "must not be before the current date"
                            : "must not be before the start date")));
        }
    }

    /**
     * Stores the end of the active enrollment, checked by {@link #checkEndDate}, removes its mentors and records the end
     * in the track's, the student's and each mentor's history, naming the mentors of the enrollment and of its cohort,
     * marked ones included (ENR-16, ENR-6.4). When the cohort has finished, its mentors are removed after the end is
     * recorded (COH-9). Then the student's access is closed when they have no active enrollment left (ENR-18). The
     * caller holds the track's lock and those of {@link StudyAccess#lockForEnd}.
     */
    void storeEnd(
            CurrentUser caller,
            TrackSummary track,
            StoredEnrollment enrollment,
            LocalDate endDate,
            EnrollmentOutcome outcome) {
        enrollments.end(enrollment.id(), endDate, outcome, caller.id());
        Set<UUID> mentorIds = new TreeSet<>(enrollments.deleteMentors(enrollment.id()));
        UUID cohortId = enrollment.cohortId();
        @Nullable StoredCohort cohort = cohortId == null ? null : storedCohort(cohortId);
        if (cohort != null) {
            mentorIds.addAll(cohorts.mentorIds(List.of(cohort.id())).getOrDefault(cohort.id(), Set.of()));
        }
        trackHistory.recordEnrollmentEnded(
                caller.id(), track.id(), enrollment.studentId(), endDate, outcome.name(), mentorIds);
        userHistory.recordEnrollmentEnded(
                caller.id(),
                enrollment.studentId(),
                historyTrack(track),
                cohort == null ? null : new HistoryCohort(cohort.id(), cohort.name()),
                endDate,
                outcome.name(),
                mentorIds);
        if (cohort != null) {
            removals.removeIfFinished(caller, track, cohort);
        }
        study.ended(caller.id(), enrollment.studentId(), outcome);
    }

    /**
     * Returns the ended enrollment to active, whatever the student's status or roles, recorded in the track's and the
     * student's history (ENR-17). It comes back in its cohort, without mentors of its own, which its end removed
     * (ENR-16). The student is given their access back (ENR-18). An active enrollment changes and records nothing.
     *
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED} or
     *     {@link EnrollmentProblems#STUDENT_ALREADY_ENROLLED}, in this order
     */
    @Transactional
    public TrackEnrollmentItem returnToActive(UUID enrollmentId) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        TrackSummary track = trackOf(enrollment);
        if (track.archived()) {
            throw EnrollmentRules.trackArchived("The track is archived; restore it to return its enrollments.");
        }
        if (enrollment.status() == EnrollmentStatus.ACTIVE) {
            return item(enrollment);
        }
        study.lock(List.of(enrollment.studentId()));
        if (enrollments.existActiveOfStudent(enrollment.studentId()) || !enrollments.returnToActive(enrollmentId)) {
            throw new ConflictException(
                    EnrollmentProblems.STUDENT_ALREADY_ENROLLED, "The student already has an active enrollment.");
        }
        trackHistory.recordEnrollmentReturned(caller.id(), track.id(), enrollment.studentId());
        userHistory.recordEnrollmentReturned(caller.id(), enrollment.studentId(), historyTrack(track));
        study.started(caller.id(), enrollment.studentId());
        return item(reread(enrollmentId));
    }

    /**
     * Removes the mentor from the enrollment, recorded in the track's, the student's and the mentor's history. A user
     * who is not a mentor of the enrollment, or an id no user has, changes nothing.
     *
     * @return the enrollment after the change
     * @throws AccessDeniedException when the caller may manage only the tracks they coordinate, and does not coordinate
     *     the enrollment's track
     * @throws ConflictException {@link Problems#TRACK_ARCHIVED} or
     *     {@link EnrollmentProblems#ENROLLMENT_NOT_ACTIVE}, in this order, also when the user is not a mentor of the
     *     enrollment
     */
    @Transactional
    public TrackEnrollmentItem removeMentor(UUID enrollmentId, UUID userId) {
        CurrentUser caller = currentUser.currentUser();
        StoredEnrollment enrollment = lockedEnrollment(enrollmentId);
        EnrollmentRules.checkRelation(tracks, caller, enrollment.trackId());
        checkActive(trackOf(enrollment), enrollment);
        if (enrollments.deleteMentor(enrollmentId, userId)) {
            trackHistory.recordMentorRemoved(caller.id(), enrollment.trackId(), enrollment.studentId(), userId);
            userHistory.recordMentorRemoved(
                    caller.id(), enrollment.studentId(), userId, historyTrack(enrollment.trackId()));
        }
        return item(enrollment);
    }

    /**
     * The caller's own enrollments, in any status, the active one first, then the ended ones, latest end first, with
     * the coordinators and, for the active one, the mentors to contact: those of the enrollment and of its cohort, each
     * once.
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
                        enrollment.endDate(),
                        enrollment.outcome(),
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
    public ResultPage<MentoredEnrollmentItem> mentored(int page, int size) {
        // Keyed by student: the enrollments are active ones, and a student has at most one (ENR-2.6).
        Map<UUID, LedEnrollment> byStudent = enrollments
                .findLedBy(currentUser.currentUser().id())
                .stream()
                .collect(Collectors.toMap(led -> led.enrollment().studentId(), Function.identity()));
        CountedItems<DirectoryUser> students = users.findUsers(byStudent.keySet(), page, size);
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
        return new ResultPage<>(items, page, size, students.totalItems());
    }

    private Map<UUID, TrackSummary> tracksOf(List<StoredEnrollment> list) {
        return tracks.findTracks(list.stream().map(StoredEnrollment::trackId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(TrackSummary::id, Function.identity()));
    }

    /** For the answer of a change, whose caller may enroll on the track: with the invitation, as ENR-4 says. */
    private TrackEnrollmentItem item(StoredEnrollment enrollment) {
        DirectoryUser student = users.findUsers(List.of(enrollment.studentId())).getFirst();
        UUID cohortId = enrollment.cohortId();
        return item(
                enrollment,
                student,
                cohortId == null ? null : namedCohort(cohorts.findAll(List.of(cohortId)), cohortId),
                leadingMentors(List.of(enrollment)).getOrDefault(enrollment.id(), List.of()),
                invitations(List.of(enrollment), List.of(student)).get(student.id()));
    }

    /**
     * The invitations of the students of the active enrollments who have not signed in, by student; {@code students}
     * holds the student of each enrollment, in the same order.
     */
    private Map<UUID, StudentInvitation> invitations(List<StoredEnrollment> list, List<DirectoryUser> students) {
        Set<UUID> notSignedIn = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).status() == EnrollmentStatus.ACTIVE
                    && !students.get(i).signedIn()) {
                notSignedIn.add(students.get(i).id());
            }
        }
        return notSignedIn.isEmpty() ? Map.of() : studentInvitations.invitationsOf(notSignedIn);
    }

    /**
     * The mentors who lead each active enrollment, in the directory's order: by name, then email, then id. An enrollment
     * without one is left out, and so is an ended one, which has none (ENR-16), even in a cohort that still has mentors.
     */
    private Map<UUID, List<LeadingMentor>> leadingMentors(List<StoredEnrollment> enrollmentList) {
        List<StoredEnrollment> list = enrollmentList.stream()
                .filter(enrollment -> enrollment.status() == EnrollmentStatus.ACTIVE)
                .toList();
        Map<UUID, Set<UUID>> direct =
                enrollments.mentorIds(list.stream().map(StoredEnrollment::id).toList());
        Map<UUID, Set<UUID>> ofCohort = cohorts.mentorIds(list.stream()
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
            Set<UUID> throughCohort = cohortId == null ? Set.of() : ofCohort.getOrDefault(cohortId, Set.of());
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

    /**
     * Locks the enrollment's track, then reads the enrollment under that lock. An enrollment never changes its track,
     * so the track read before the lock is the one locked.
     */
    private StoredEnrollment lockedEnrollment(UUID enrollmentId) {
        StoredEnrollment unlocked = enrollments.find(enrollmentId).orElseThrow(NotFoundException::new);
        tracks.lockForEnrollment(unlocked.trackId());
        return reread(enrollmentId);
    }

    // An enrollment's cohort is a stored cohort: the foreign key keeps it from being deleted.
    private StoredCohort storedCohort(UUID cohortId) {
        StoredCohort cohort = cohorts.findAll(List.of(cohortId)).get(cohortId);
        if (cohort == null) {
            throw new IllegalStateException("Enrollment cohort " + cohortId + " is not a stored cohort");
        }
        return cohort;
    }

    // Enrollments are never deleted.
    private StoredEnrollment reread(UUID enrollmentId) {
        return enrollments
                .find(enrollmentId)
                .orElseThrow(() -> new IllegalStateException("Enrollment " + enrollmentId + " is not stored"));
    }

    // An enrollment references its track, which is never deleted.
    private TrackSummary trackOf(StoredEnrollment enrollment) {
        return tracks.find(enrollment.trackId())
                .orElseThrow(() -> new IllegalStateException(
                        "Enrollment track " + enrollment.trackId() + " is not a stored track"));
    }

    private static void checkActive(TrackSummary track, StoredEnrollment enrollment) {
        if (track.archived()) {
            throw EnrollmentRules.trackArchived("The track is archived; restore it to change its enrollments.");
        }
        if (enrollment.status() != EnrollmentStatus.ACTIVE) {
            throw enrollmentNotActive();
        }
    }

    private static ConflictException enrollmentNotActive() {
        return new ConflictException(EnrollmentProblems.ENROLLMENT_NOT_ACTIVE, "The enrollment has ended.");
    }

    private void checkStudentEligible(StoredEnrollment enrollment) {
        if (!users.isActiveWithRole(enrollment.studentId(), Role.STUDENT)) {
            throw new ConflictException(
                    Problems.STUDENT_NOT_ELIGIBLE, "The student is disabled or no longer has the student role.");
        }
    }

    private static HistoryTrack historyTrack(TrackSummary track) {
        return new HistoryTrack(track.id(), track.code(), track.name());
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

    private static final Comparator<StoredEnrollment> OF_ONE_STUDENT = Comparator.comparing(
                    (StoredEnrollment enrollment) -> enrollment.status() != EnrollmentStatus.ACTIVE)
            .thenComparing(StoredEnrollment::endDate, Comparator.nullsFirst(Comparator.reverseOrder()))
            .thenComparing(StoredEnrollment::startDate, Comparator.reverseOrder())
            .thenComparing(StoredEnrollment::id);

    private static Comparator<StoredEnrollment> byDate(
            Function<StoredEnrollment, @Nullable LocalDate> date, boolean descending) {
        Comparator<LocalDate> direction = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        return Comparator.comparing(date, Comparator.nullsLast(direction));
    }

    private static TrackEnrollmentItem item(
            StoredEnrollment enrollment,
            DirectoryUser student,
            @Nullable NamedCohort cohort,
            List<LeadingMentor> mentors,
            @Nullable StudentInvitation invitation) {
        return new TrackEnrollmentItem(
                enrollment.id(),
                student,
                enrollment.startDate(),
                enrollment.status(),
                enrollment.endDate(),
                enrollment.outcome(),
                cohort,
                mentors,
                invitation);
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
