package org.myweb.flowmat.crm.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.myweb.flowmat.crm.global.Fields;

/** When a repeating next step comes again (V8). Every turn is counted from the day the repeating began, never from the turn before. */
final class StepRepeats {
    static final List<String> EVERY = List.of("week", "two_weeks", "month", "three_months");
    /** Where the days of those who use this begin; whoever finishes a step without saying a day, as FlowMat's screens do, finishes it today here. */
    private static final ZoneId HERE = ZoneId.of("Asia/Seoul");

    private StepRepeats() {
    }

    static LocalDate today() {
        return LocalDate.now(HERE);
    }

    /** How often, as asked; null for not at all. */
    static String every(String asked) {
        String every = Fields.blank(asked) ? null : asked.trim().toLowerCase(Locale.ROOT);
        if (every != null && !EVERY.contains(every)) {
            throw Fields.bad("repeatEvery is " + String.join(", ", EVERY) + ".");
        }
        return every;
    }

    /** Starts the repeating at the step's own day, or ends it with null; one that goes on as it was keeps its turns. */
    static void set(CrmActivity step, String every) {
        if (every != null && every.equals(step.getRepeatEvery())) {
            return;
        }
        if (every != null && step.getNextStepOn() == null) {
            throw Fields.bad("A next step that repeats needs a date.");
        }
        step.setRepeatEvery(every);
        step.setRepeatFrom(every == null ? null : step.getNextStepOn());
        step.setRepeatTurn(every == null ? null : 0);
    }

    /** The turn after this one: the first on a day after both the step's own and today, so that turns missed are not caught up on. */
    static int nextTurn(CrmActivity step, LocalDate today) {
        LocalDate after = step.getNextStepOn() == null || step.getNextStepOn().isBefore(today) ? today : step.getNextStepOn();
        int turn = step.getRepeatTurn() + 1;
        while (!on(step, turn).isAfter(after)) {
            turn++;
        }
        return turn;
    }

    /** The day of a turn; a month with no such day has it on its last. */
    static LocalDate on(CrmActivity step, int turn) {
        LocalDate from = step.getRepeatFrom();
        return switch (step.getRepeatEvery()) {
            case "week" -> from.plusWeeks(turn);
            case "two_weeks" -> from.plusWeeks(2L * turn);
            case "month" -> from.plusMonths(turn);
            default -> from.plusMonths(3L * turn);
        };
    }
}
