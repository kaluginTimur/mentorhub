package com.mentorhub.users.internal.security;

import com.mentorhub.users.Role;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Direct database setup of invitations for tests that run against committed data, as an administrator's request
 * would have left them. {@code TestUsers.deleteAll} removes the rows. Nothing is audited.
 */
public final class TestInvitations {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** The token is the last part of the link {@code https://app.test/invite/<token>}. */
    public record Invitation(UUID id, String token) {

        public String link() {
            return "https://app.test/invite/" + token;
        }
    }

    private final JdbcClient jdbc;

    public TestInvitations(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A pending invitation created by {@code createdBy}, valid for another three days. */
    public Invitation create(String email, UUID createdBy, Role... roles) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID id = jdbc.sql("insert into invitations (email, created_by, expires_at, token)"
                        + " values (:email, :createdBy, now() + interval '3 days', :token) returning id")
                .param("email", email)
                .param("createdBy", createdBy)
                .param("token", token)
                .query(UUID.class)
                .single();
        for (Role role : roles) {
            jdbc.sql("insert into invitation_roles (invitation_id, role) values (:id, :role)")
                    .param("id", id)
                    .param("role", role.name())
                    .update();
        }
        return new Invitation(id, token);
    }

    public void expire(UUID invitationId) {
        jdbc.sql("update invitations set expires_at = now() - interval '1 minute' where id = :id")
                .param("id", invitationId)
                .update();
    }

    public void revoke(UUID invitationId, UUID revokedBy) {
        jdbc.sql("update invitations set revoked_at = now(), revoked_by = :by where id = :id")
                .param("id", invitationId)
                .param("by", revokedBy)
                .update();
    }
}
