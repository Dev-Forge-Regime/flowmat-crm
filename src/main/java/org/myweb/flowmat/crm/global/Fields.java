package org.myweb.flowmat.crm.global;

/** The checks requests share: what is required, how long a text may be, and what a phone number and an e-mail look like. */
public final class Fields {

    private Fields() {
    }

    public static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public static String required(String value, String field) {
        if (blank(value)) {
            throw bad(field + " is required.");
        }
        return value.trim();
    }

    /** Trimmed, or null when blank; refused when longer than {@code max} or with a character the database cannot hold. */
    public static String text(String value, String field, int max) {
        StorableText.require(value, field);
        String trimmed = blank(value) ? null : value.trim();
        if (trimmed != null && trimmed.length() > max) {
            throw bad(field + " must be at most " + max + " characters.");
        }
        return trimmed;
    }

    public static String phone(String value) {
        String phone = text(value, "phone", 30);
        if (phone != null && !phone.matches("[0-9+()\\- ]{6,30}")) {
            throw bad("phone is digits, spaces, +, - and brackets, 6 to 30 of them.");
        }
        return phone;
    }

    public static String email(String value) {
        String email = text(value, "email", 100);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw bad("email is like name@example.com.");
        }
        return email;
    }

    public static BusinessException bad(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }
}
