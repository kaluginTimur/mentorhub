package com.mentorhub.users;

import java.util.UUID;

/**
 * Told by the {@code users} module, inside the transaction of an invitation's acceptance, that the acceptance linked
 * the first sign-in identity of a user (INV-12): not when accepting again (INV-14), when linking another identity to a
 * user who has one, or when reactivating a user with the identity linked before. Implemented by a module that records
 * it, so that {@code users} does not depend on that module; an exception rolls the acceptance back.
 *
 * <p>Called after the acceptance is recorded, with the invitation's and the user's rows locked, in that order.
 */
public interface FirstSignIns {

    /**
     * @param userId {@code users.id} of the user who signed in, also the actor of what is recorded
     */
    void signedInFirst(UUID userId);
}
