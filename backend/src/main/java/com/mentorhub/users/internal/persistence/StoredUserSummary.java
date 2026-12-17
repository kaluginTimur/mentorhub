package com.mentorhub.users.internal.persistence;

import com.mentorhub.users.internal.domain.UserStatus;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A user in a list, with the names of its stored roles, including names the code may not know.
 *
 * @param signedIn whether a sign-in identity is linked to the user
 */
public record StoredUserSummary(
        UUID id,
        String email,
        @Nullable String firstName,
        @Nullable String lastName,
        UserStatus status,
        boolean signedIn,
        List<String> roleNames) {

    public StoredUserSummary {
        roleNames = List.copyOf(roleNames);
    }
}
