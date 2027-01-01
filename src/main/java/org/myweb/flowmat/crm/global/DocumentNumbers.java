package org.myweb.flowmat.crm.global;

import java.util.Comparator;

/**
 * The order of document numbers such as SO-0001. They are padded to four digits, so as text SO-10000 comes before SO-9999; here
 * the digits at the end count as a number. Numbers of another kind (another text before the digits) order by that text.
 */
public final class DocumentNumbers {

    /** Lowest first; no null. */
    public static final Comparator<String> ORDER = Comparator.comparing(DocumentNumbers::text)
        .thenComparing(DocumentNumbers::digits, Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()))
        .thenComparing(Comparator.naturalOrder());

    private DocumentNumbers() {
    }

    private static String text(String number) {
        return number.substring(0, digitsFrom(number));
    }

    /** Without leading zeros, so that of two the longer is the greater; any length, as nothing is parsed. */
    private static String digits(String number) {
        int from = digitsFrom(number);
        while (from < number.length() && number.charAt(from) == '0') {
            from++;
        }
        return number.substring(from);
    }

    private static int digitsFrom(String number) {
        int from = number.length();
        while (from > 0 && number.charAt(from - 1) >= '0' && number.charAt(from - 1) <= '9') {
            from--;
        }
        return from;
    }
}
