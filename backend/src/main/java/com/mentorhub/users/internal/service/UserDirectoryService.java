package com.mentorhub.users.internal.service;

import com.mentorhub.shared.CountedItems;
import com.mentorhub.users.DirectoryUser;
import com.mentorhub.users.Role;
import com.mentorhub.users.UserContact;
import com.mentorhub.users.UserDirectory;
import com.mentorhub.users.internal.domain.StoredRoles;
import com.mentorhub.users.internal.domain.UserStatus;
import com.mentorhub.users.internal.persistence.StoredUserSummary;
import com.mentorhub.users.internal.persistence.UserName;
import com.mentorhub.users.internal.persistence.UserRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserDirectoryService implements UserDirectory {

    private static final Comparator<DirectoryUser> ORDER = Comparator.comparing(
                    (DirectoryUser user) -> user.name().toLowerCase(Locale.ROOT))
            .thenComparing(user -> user.email().toLowerCase(Locale.ROOT))
            .thenComparing(DirectoryUser::id);

    private final UserRepository users;
    private final StoredRoles storedRoles;

    UserDirectoryService(UserRepository users, StoredRoles storedRoles) {
        this.users = users;
        this.storedRoles = storedRoles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> findUsers(Collection<UUID> userIds) {
        return findUsers(userIds, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> findUsers(Collection<UUID> userIds, @Nullable String text) {
        return sorted(users.findSummaries(userIds, text));
    }

    @Override
    @Transactional(readOnly = true)
    public CountedItems<DirectoryUser> findUsers(Collection<UUID> userIds, int page, int size) {
        return findUsers(userIds, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public CountedItems<DirectoryUser> findUsers(Collection<UUID> userIds, @Nullable String text, int page, int size) {
        if (userIds.isEmpty()) {
            return new CountedItems<>(List.of(), 0);
        }
        return new CountedItems<>(
                users.findSummaryPage(userIds, text, size, offset(page, size)).stream()
                        .map(this::directoryUser)
                        .toList(),
                users.countUsers(userIds, text));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> findActiveUsersWithRole(Role role) {
        return sorted(users.findActiveUsersWithRole(role));
    }

    @Override
    @Transactional(readOnly = true)
    public CountedItems<DirectoryUser> findActiveUsersWithRole(
            Role role, @Nullable String text, Collection<UUID> excludedUserIds, int page, int size) {
        return new CountedItems<>(
                users.findActiveWithRolePage(role, text, null, excludedUserIds, size, offset(page, size)).stream()
                        .map(this::directoryUser)
                        .toList(),
                users.countActiveWithRole(role, text, null, excludedUserIds));
    }

    @Override
    @Transactional(readOnly = true)
    public CountedItems<DirectoryUser> findActiveUsersWithRoleAmong(
            Collection<UUID> userIds,
            Role role,
            @Nullable String text,
            Collection<UUID> excludedUserIds,
            int page,
            int size) {
        if (userIds.isEmpty()) {
            return new CountedItems<>(List.of(), 0);
        }
        return new CountedItems<>(
                users.findActiveWithRolePage(role, text, userIds, excludedUserIds, size, offset(page, size)).stream()
                        .map(this::directoryUser)
                        .toList(),
                users.countActiveWithRole(role, text, userIds, excludedUserIds));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveWithRole(UUID userId, Role role) {
        return users.isActiveWithRole(userId, role);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> activeWithRole(Collection<UUID> userIds, Role role) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        return users.activeWithRole(userIds, role);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserContact> findActiveContactsWithRole(Collection<UUID> userIds, Role role) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return users.findActiveContactsWithRole(userIds, role).stream()
                .map(user -> new UserContact(
                        user.id(),
                        name(user.id(), user.email(), user.firstName(), user.lastName()),
                        user.email(),
                        user.phone()))
                .toList();
    }

    private List<DirectoryUser> sorted(List<StoredUserSummary> stored) {
        return stored.stream().map(this::directoryUser).sorted(ORDER).toList();
    }

    private DirectoryUser directoryUser(StoredUserSummary user) {
        return directoryUser(user, storedRoles);
    }

    static DirectoryUser directoryUser(StoredUserSummary user, StoredRoles storedRoles) {
        return new DirectoryUser(
                user.id(),
                name(user.id(), user.email(), user.firstName(), user.lastName()),
                user.email(),
                user.status() == UserStatus.DISABLED,
                storedRoles.roles(user.roleNames()),
                user.signedIn(),
                user.firstName(),
                user.lastName());
    }

    private static String name(UUID id, String email, @Nullable String firstName, @Nullable String lastName) {
        return HistoryActor.of(new UserName(id, email, firstName, lastName)).name();
    }

    private static long offset(int page, int size) {
        return (long) page * size;
    }
}
