package org.myweb.flowmat.crm.local;

/** Korean business registration numbers, by the rules FlowMat keeps its partners' by (FlowMat ADR-051 decision 2). */
final class BusinessNumber {
    private static final int[] WEIGHTS = {1, 3, 7, 1, 3, 7, 1, 3, 5};

    private BusinessNumber() {
    }

    /** The ten digits of a number typed with or without hyphens and spaces; null when it is not ten digits. */
    static String digits(String typed) {
        String digits = typed.replaceAll("[\\s-]", "");
        return digits.matches("[0-9]{10}") ? digits : null;
    }

    /** Whether ten digits end in their check digit. */
    static boolean valid(String digits) {
        int sum = 0;
        for (int i = 0; i < WEIGHTS.length; i++) {
            sum += (digits.charAt(i) - '0') * WEIGHTS[i];
        }
        sum += (digits.charAt(8) - '0') * 5 / 10;
        return (10 - sum % 10) % 10 == digits.charAt(9) - '0';
    }

    /** 123-45-67890; null for none. */
    static String formatted(String digits) {
        return digits == null ? null : digits.substring(0, 3) + "-" + digits.substring(3, 5) + "-" + digits.substring(5);
    }
}
