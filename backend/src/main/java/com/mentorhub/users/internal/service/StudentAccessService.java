package com.mentorhub.users.internal.service;

import com.mentorhub.shared.CountedItems;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.Role;
import com.mentorhub.users.StudentAccess;
import com.mentorhub.users.StudyEnd;
import com.mentorhub.users.internal.domain.DisableReason;
import com.mentorhub.users.internal.domain.StoredRoles;
import com.mentorhub.users.internal.domain.UserChange;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.persistence.StoredUser;
import com.mentorhub.users.internal.persistence.UserAuditTrail;
import com.mentorhub.users.internal.persistence.UserRepository;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies ENR-18 to a user's roles and status, and INV-23 to their invitation. Takes user row locks
 * ({@link UserRepository#lockUser}), for an end after the open invitations' ({@link InvitationClosing}), never the
 * administrator lock: it never removes the administrator role, and never disables a user who holds a known role, so
 * the lockout rules (USR-7) cannot be broken by it.
 */
@Service
class StudentAccessService implements StudentAccess {

    private static final Set<DisableReason> STUDY_END_REASONS = Arrays.stream(StudyEnd.values())
            .map(StudentAccessService::disableReason)
            .collect(() -> EnumSet.noneOf(DisableReason.class), Set::add, Set::addAll);

    private final UserRepository users;
    private final StoredRoles storedRoles;
    private final UserAuditTrail auditTrail;
    private final InvitationClosing invitationClosing;

    StudentAccessService(
            UserRepository users,
            StoredRoles storedRoles,
            UserAuditTrail auditTrail,
            InvitationClosing invitationClosing) {
        this.users = users;
        this.storedRoles = storedRoles;
        this.auditTrail = auditTrail;
        this.invitationClosing = invitationClosing;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockStudents(Collection<UUID> userIds) {
        userIds.stream().distinct().sorted().forEach(users::lockUser);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockStudentsForEnd(Collection<UUID> userIds) {
        invitationClosing.lockOpen(userIds);
        lockStudents(userIds);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void closeInvitation(UUID actorUserId, UUID userId) {
        invitationClosing.close(actorUserId, userId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void closeAccess(UUID actorUserId, UUID userId, StudyEnd end) {
        StoredUser user = stored(userId);
        Set<Role> roles = knownRoles(user);
        if (roles.remove(Role.STUDENT)) {
            users.removeRoles(userId, List.of(Role.STUDENT));
            auditTrail.record(
                    actorUserId, userId, new UserChange.RolesChanged(List.of(), List.of(Role.STUDENT.name())));
        }
        if (user.status() == UserStatus.ACTIVE && roles.isEmpty()) {
            DisableReason reason = disableReason(end);
            users.disable(userId, reason, null);
            auditTrail.record(actorUserId, userId, new UserChange.Disabled(reason, null));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void openAccess(UUID actorUserId, UUID userId) {
        StoredUser user = stored(userId);
        if (!knownRoles(user).contains(Role.STUDENT)) {
            users.assignRoleIfAbsent(userId, Role.STUDENT);
            auditTrail.record(
                    actorUserId, userId, new UserChange.RolesChanged(List.of(Role.STUDENT.name()), List.of()));
        }
        DisableReason reason = user.disabledReason();
        if (user.status() == UserStatus.DISABLED && reason != null && STUDY_END_REASONS.contains(reason)) {
            users.enable(userId);
            auditTrail.record(actorUserId, userId, new UserChange.Enabled(reason, user.disabledComment()));
        }
    }

    // The roles-and-status half of the former-student rule (ENR-18) is also written in SQL in
    // UserRepository.candidateWhere; keep the two in step.
    @Override
    @Transactional(readOnly = true)
    public boolean qualifiesAsFormerStudent(UUID userId) {
        return users.findUser(userId)
                .map(user -> {
                    Set<Role> others = knownRoles(user);
                    others.remove(Role.STUDENT);
                    DisableReason reason = user.disabledReason();
                    return others.isEmpty()
                            && (user.status() == UserStatus.ACTIVE
                                    || (reason != null && STUDY_END_REASONS.contains(reason)));
                })
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public CountedItems<DirectoryUser> findEnrollmentCandidates(
            @Nullable String text,
            Collection<UUID> formerStudentIds,
            Collection<UUID> excludedUserIds,
            int page,
            int size) {
        List<DirectoryUser> items = users
                .findEnrollmentCandidatePage(
                        text, formerStudentIds, STUDY_END_REASONS, excludedUserIds, size, (long) page * size)
                .stream()
                .map(user -> UserDirectoryService.directoryUser(user, storedRoles))
                .toList();
        return new CountedItems<>(
                items, users.countEnrollmentCandidates(text, formerStudentIds, STUDY_END_REASONS, excludedUserIds));
    }

    private StoredUser stored(UUID userId) {
        // Called for the student of a stored enrollment, which references a user that is never deleted.
        return users.findUser(userId)
                .orElseThrow(() -> new IllegalStateException("Student " + userId + " is not a stored user"));
    }

    private Set<Role> knownRoles(StoredUser user) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        roles.addAll(storedRoles.roles(user.roleNames()));
        return roles;
    }

    private static DisableReason disableReason(StudyEnd end) {
        return switch (end) {
            case GRADUATED -> DisableReason.GRADUATED;
            case EXPELLED -> DisableReason.EXPELLED;
            case LEFT_PROGRAM -> DisableReason.LEFT_PROGRAM;
        };
    }
}
