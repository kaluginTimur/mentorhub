package com.mentorhub.shared;

import com.mentorhub.web.FieldViolation;
import com.mentorhub.web.ValidationException;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The check of the search parameter {@code q} of a list: trimmed first, blank means no search, and the length in code
 * points (as PostgreSQL's {@code char_length} counts it) at most the caller's limit.
 */
public final class SearchText {

    private SearchText() {}

    /**
     * @return the trimmed search, or {@code null} for none
     * @throws ValidationException for {@code q} longer than {@code maxLength}
     */
    public static @Nullable String check(@Nullable String q, int maxLength) {
        String text = strip(q);
        if (text != null && tooLong(text, maxLength)) {
            throw new ValidationException(List.of(violation(maxLength)));
        }
        return text;
    }

    /**
     * For a caller that reports the violation together with others.
     *
     * @return the trimmed search, or {@code null} for none or after adding the violation of {@code q} to {@code errors}
     */
    public static @Nullable String check(@Nullable String q, int maxLength, List<FieldViolation> errors) {
        String text = strip(q);
        if (text != null && tooLong(text, maxLength)) {
            errors.add(violation(maxLength));
            return null;
        }
        return text;
    }

    private static @Nullable String strip(@Nullable String q) {
        if (q == null) {
            return null;
        }
        String text = q.strip();
        return text.isEmpty() ? null : text;
    }

    private static boolean tooLong(String text, int maxLength) {
        return text.codePointCount(0, text.length()) > maxLength;
    }

    private static FieldViolation violation(int maxLength) {
        return new FieldViolation("q", "must be at most " + maxLength + " characters");
    }
}
