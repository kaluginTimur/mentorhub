const EMAIL_LIMIT = 254;
const EMAIL_FORMAT = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** The message for an email that is too long or malformed; undefined for a valid one. The text is trimmed by the caller. */
export function emailFormatMessage(text: string): string | undefined {
  if (text.length > EMAIL_LIMIT) {
    return `Use at most ${EMAIL_LIMIT} characters`;
  }
  return EMAIL_FORMAT.test(text) ? undefined : 'Enter a valid email address';
}
