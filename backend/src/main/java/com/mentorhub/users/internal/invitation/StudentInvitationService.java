package com.mentorhub.users.internal.invitation;

import com.mentorhub.users.Role;
import com.mentorhub.users.StudentInvitations;
import com.mentorhub.users.internal.domain.InvitationEmailReason;
import com.mentorhub.users.internal.domain.InvitationStatus;
import com.mentorhub.users.internal.domain.UserChange;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.persistence.InvitationAuditTrail;
import com.mentorhub.users.internal.persistence.InvitationRepository;
import com.mentorhub.users.internal.persistence.StoredInvitation;
import com.mentorhub.users.internal.persistence.StoredInvitationLink;
import com.mentorhub.users.internal.persistence.StoredStudentInvitation;
import com.mentorhub.users.internal.persistence.StoredUser;
import com.mentorhub.users.internal.persistence.UserAuditTrail;
import com.mentorhub.users.internal.persistence.UserRepository;
import com.mentorhub.users.internal.service.HistoryActor;
import com.mentorhub.users.internal.service.ProfileRules;
import com.mentorhub.web.ConflictException;
import com.mentorhub.web.FieldViolation;
import com.mentorhub.web.Problems;
import com.mentorhub.web.ValidationException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * New students and their invitations (ENR-19, INV-22). Lock order: the open invitation for the email
 * ({@link InvitationRepository#lockOpenByEmail}), then the new user, the order acceptance takes (the invitation row, then
 * the user row), so the two do not deadlock, except in the case noted in {@code createOrExtend}. Parallel requests for one email are decided by the unique index on the
 * users' email: the later insert waits for the earlier transaction and inserts nothing once it commits.
 */
@Service
class StudentInvitationService implements StudentInvitations {

    // An open invitation that blocks the insert can close before it is read back; then the insert is tried again.
    private static final int CREATE_ATTEMPTS = 3;

    private final UserRepository users;
    private final InvitationRepository invitations;
    private final UserAuditTrail userAuditTrail;
    private final InvitationAuditTrail invitationAuditTrail;
    private final InvitationProperties properties;
    private final InvitationEmailAddress emailAddress;
    private final InvitationEmailRequests emailRequests;

    StudentInvitationService(
            UserRepository users,
            InvitationRepository invitations,
            UserAuditTrail userAuditTrail,
            InvitationAuditTrail invitationAuditTrail,
            InvitationProperties properties,
            InvitationEmailAddress emailAddress,
            InvitationEmailRequests emailRequests) {
        this.users = users;
        this.invitations = invitations;
        this.userAuditTrail = userAuditTrail;
        this.invitationAuditTrail = invitationAuditTrail;
        this.properties = properties;
        this.emailAddress = emailAddress;
        this.emailRequests = emailRequests;
    }

    @Override
    public NewStudent validate(@Nullable String firstName, @Nullable String lastName, @Nullable String email) {
        List<FieldViolation> errors = new ArrayList<>();
        String validFirstName = ProfileRules.name("firstName", firstName, errors);
        if (validFirstName == null) {
            errors.add(new FieldViolation("firstName", "must not be blank"));
        }
        String validLastName = ProfileRules.name("lastName", lastName, errors);
        String validEmail = emailAddress.valid("email", email, errors);
        if (validFirstName == null || validEmail == null || !errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return new NewStudent(validFirstName, validLastName, validEmail);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public InvitedStudent create(UUID actorUserId, NewStudent student, boolean sendEmail) {
        if (users.findUserIdByEmail(student.email()).isPresent()) {
            throw userExists();
        }
        Optional<StoredInvitation> open = invitations.lockOpenByEmail(student.email());
        open.ifPresent(StudentInvitationService::requireOnlyStudentRole);
        if (users.insertUserIfAbsent(student.email(), student.firstName(), student.lastName()) == 0) {
            throw userExists();
        }
        UUID userId = users.findUserIdByEmail(student.email()).orElseThrow();
        users.assignRoleIfAbsent(userId, Role.STUDENT);
        userAuditTrail.record(
                actorUserId,
                userId,
                new UserChange.Created(
                        student.email(), student.firstName(), student.lastName(), List.of(Role.STUDENT.name())));

        Issued issued =
                open.isPresent() ? extend(actorUserId, open.get().id()) : createOrExtend(actorUserId, student.email());
        if (sendEmail) {
            // After the conflicts of the user and the invitation (IEM-5); a refusal rolls everything back.
            if (issued.reused()) {
                // The link has not changed, so the email sends the current link again.
                emailRequests.requestUnlessQueued(issued.invitationId(), InvitationEmailReason.RESENT, actorUserId);
            } else {
                emailRequests.request(issued.invitationId(), InvitationEmailReason.CREATED, actorUserId);
            }
        }
        return new InvitedStudent(userId, issued.link(), issued.expiresAt(), issued.reused());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public StudentLink link(UUID studentId) {
        StoredUser student = checkedStudent(studentId);
        StoredInvitation open =
                invitations.findOpenByEmail(student.email()).orElseThrow(StudentInvitationService::closed);
        requireOnlyStudentRole(open);
        // Rows are never deleted; the status is read again with the token, as the link of an invitation is (INV-8).
        StoredInvitationLink link = invitations.findLink(open.id()).orElseThrow();
        return switch (link.status()) {
            case PENDING -> new StudentLink(properties.link(link.token()), link.email(), link.expiresAt());
            case EXPIRED ->
                throw new ConflictException(
                        InvitationProblems.INVITATION_EXPIRED, "This invitation has expired. Get a new link.");
            case ACCEPTED, REVOKED -> throw closed();
        };
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, StudentInvitation> invitationsOf(Collection<UUID> studentIds) {
        return invitations.findOpenOfUsersWithoutIdentity(studentIds).stream()
                .collect(
                        Collectors.toMap(StoredStudentInvitation::userId, StudentInvitationService::studentInvitation));
    }

    private static StudentInvitation studentInvitation(StoredStudentInvitation stored) {
        InvitationStatus status = stored.status();
        if (status == null) {
            return new StudentInvitation(StudentInvitationStatus.NONE, null, null);
        }
        StoredStudentInvitation.LatestEmail email = stored.lastEmail();
        return new StudentInvitation(
                status == InvitationStatus.EXPIRED ? StudentInvitationStatus.EXPIRED : StudentInvitationStatus.PENDING,
                stored.expiresAt(),
                email == null
                        ? null
                        : new InvitationEmail(
                                InvitationEmailStatus.valueOf(email.status().name()),
                                email.requestedAt(),
                                email.requestedBy().id(),
                                HistoryActor.of(email.requestedBy()).name(),
                                email.finishedAt()));
    }

    /**
     * Locks the open invitation, or inserts one when none is open, before the student's row, and reads the student
     * only then, so an acceptance (the invitation row, then the user row) runs entirely before or after this.
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ReissuedLink reissue(UUID actorUserId, UUID studentId, boolean sendEmail) {
        // The email of a user never changes, so the one read before the locks is the one locked by.
        String email = users.findUser(studentId).orElseThrow().email();
        for (int attempt = 1; ; attempt++) {
            Optional<StoredInvitation> open = invitations.lockOpenByEmail(email);
            if (open.isPresent()) {
                lockAndCheckStudent(studentId);
                requireOnlyStudentRole(open.get());
                UUID invitationId = open.get().id();
                String token = InvitationTokens.newToken();
                invitations.replaceToken(invitationId, token, properties.linkLifetime());
                StoredInvitationLink link = invitations.findLink(invitationId).orElseThrow();
                invitationAuditTrail.linkReissued(actorUserId, invitationId, link.expiresAt());
                if (sendEmail) {
                    emailRequests.requestUnlessQueued(invitationId, InvitationEmailReason.LINK_REISSUED, actorUserId);
                }
                return new ReissuedLink(properties.link(token), link.email(), link.expiresAt(), false);
            }
            Set<Role> roles = Set.of(Role.STUDENT);
            String token = InvitationTokens.newToken();
            // A parallel insert for the email waits here for the other transaction; on conflict the loop locks it.
            Optional<UUID> inserted =
                    invitations.insertIfNoOpenInvitation(email, token, actorUserId, properties.linkLifetime(), roles);
            if (inserted.isPresent()) {
                // A refusal below rolls the insert back with the caller's transaction.
                lockAndCheckStudent(studentId);
                invitationAuditTrail.created(actorUserId, inserted.get(), email, roles);
                if (sendEmail) {
                    emailRequests.request(inserted.get(), InvitationEmailReason.CREATED, actorUserId);
                }
                StoredInvitationLink link = invitations.findLink(inserted.get()).orElseThrow();
                return new ReissuedLink(properties.link(token), link.email(), link.expiresAt(), true);
            }
            if (attempt == CREATE_ATTEMPTS) {
                throw new IllegalStateException("Could not insert an invitation for an email without open ones");
            }
        }
    }

    private void lockAndCheckStudent(UUID studentId) {
        users.lockUser(studentId);
        checkedStudent(studentId);
    }

    /** A student who may get an invitation from whoever may enroll them: no identity, active, the student role. */
    private StoredUser checkedStudent(UUID studentId) {
        StoredUser student = users.findUser(studentId).orElseThrow();
        if (users.hasIdentity(studentId)) {
            throw new ConflictException(
                    InvitationProblems.STUDENT_SIGNED_IN, "The student has already signed in to MentorHub.");
        }
        if (student.status() != UserStatus.ACTIVE || !student.roleNames().contains(Role.STUDENT.name())) {
            throw new ConflictException(
                    Problems.STUDENT_NOT_ELIGIBLE,
                    "The student is disabled or no longer has the student role; only an administrator gives access"
                            + " back.");
        }
        return student;
    }

    private static ConflictException closed() {
        return new ConflictException(
                InvitationProblems.INVITATION_CLOSED, "No invitation is open for this student. Get a new link.");
    }

    private Issued createOrExtend(UUID actorUserId, String email) {
        Set<Role> roles = Set.of(Role.STUDENT);
        for (int attempt = 1; ; attempt++) {
            String token = InvitationTokens.newToken();
            Optional<UUID> inserted =
                    invitations.insertIfNoOpenInvitation(email, token, actorUserId, properties.linkLifetime(), roles);
            if (inserted.isPresent()) {
                invitationAuditTrail.created(actorUserId, inserted.get(), email, roles);
                StoredInvitation invitation = invitations.find(inserted.get()).orElseThrow();
                return new Issued(invitation.id(), properties.link(token), invitation.expiresAt(), false);
            }
            // Known deadlock, left unhandled as practically unreachable: after this request found no open invitation
            // and inserted the user (uncommitted), an administrator commits an invitation for the email and the
            // invited person accepts it at once. The acceptance holds the invitation row and waits on this user's
            // unique email; this request's insert above conflicted and waits here on that row. PostgreSQL aborts
            // one of the two (40P01), answered as a 500.
            Optional<StoredInvitation> open = invitations.lockOpenByEmail(email);
            if (open.isPresent()) {
                requireOnlyStudentRole(open.get());
                return extend(actorUserId, open.get().id());
            }
            if (attempt == CREATE_ATTEMPTS) {
                throw new IllegalStateException("Could not insert an invitation for an email without open ones");
            }
        }
    }

    /** Restarts the expiry of the locked open invitation and keeps its link. */
    private Issued extend(UUID actorUserId, UUID invitationId) {
        invitations.extend(invitationId, properties.linkLifetime());
        StoredInvitationLink link = invitations.findLink(invitationId).orElseThrow();
        invitationAuditTrail.extended(actorUserId, invitationId, link.expiresAt());
        return new Issued(invitationId, properties.link(link.token()), link.expiresAt(), true);
    }

    private record Issued(UUID invitationId, URI link, Instant expiresAt, boolean reused) {}

    /** An open invitation is used only when it grants no role, known or not, other than the student role. */
    private static void requireOnlyStudentRole(StoredInvitation invitation) {
        if (invitation.roleNames().stream().anyMatch(role -> !role.equals(Role.STUDENT.name()))) {
            throw new ConflictException(
                    InvitationProblems.INVITATION_EXISTS,
                    "This person is already invited with other roles; they can be enrolled once they accept the"
                            + " invitation or it is revoked.");
        }
    }

    private static ConflictException userExists() {
        return new ConflictException(InvitationProblems.USER_EXISTS, "This person is already a MentorHub user.");
    }
}
