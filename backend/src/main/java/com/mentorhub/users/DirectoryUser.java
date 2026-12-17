package com.mentorhub.users;

import java.util.Set;
import java.util.UUID;

/**
 * A user as another module shows them.
 *
 * @param name first and last name joined by a space, or the email when both are missing
 * @param roles the user's roles that this version knows; a stored role it does not know is left out (decision 0004)
 * @param signedIn whether a sign-in identity is linked to the user; a new student has none until they accept their
 *     invitation (ENR-19)
 */
public record DirectoryUser(UUID id, String name, String email, boolean disabled, Set<Role> roles, boolean signedIn) {

    public DirectoryUser {
        roles = Set.copyOf(roles);
    }
}
