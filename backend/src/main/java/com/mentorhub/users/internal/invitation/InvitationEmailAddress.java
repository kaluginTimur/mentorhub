package com.mentorhub.users.internal.invitation;

import com.mentorhub.users.internal.service.TextInput;
import com.mentorhub.web.FieldViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The rules of an invitation's email (INV-2): trimmed, at most 254 characters, well-formed. */
@Component
class InvitationEmailAddress {

    static final int MAX_LENGTH = 254;

    private final Validator validator;

    InvitationEmailAddress(Validator validator) {
        this.validator = validator;
    }

    /** The trimmed email, or {@code null} after adding its first violation, for {@code field}, to {@code errors}. */
    @Nullable
    String valid(String field, @Nullable String email, List<FieldViolation> errors) {
        String trimmed = TextInput.trimToNull(email);
        if (trimmed == null) {
            errors.add(new FieldViolation(field, "must not be blank"));
            return null;
        }
        if (TextInput.length(trimmed) > MAX_LENGTH) {
            errors.add(new FieldViolation(field, "must be at most " + MAX_LENGTH + " characters"));
            return null;
        }
        if (!validator.validateValue(EmailValue.class, "value", trimmed).isEmpty()) {
            errors.add(new FieldViolation(field, "must be a well-formed email address"));
            return null;
        }
        return trimmed;
    }

    /** Bean validation's {@code @Email} rules, applied to a single value. */
    private static final class EmailValue {

        @Email
        private @Nullable String value;
    }
}
