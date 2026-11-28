package com.foodapp.promotion_service.domain.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.foodapp.promotion_service.domain.model.recurrence.Recurrence;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.cglib.core.Local;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromotionRules {
    public void validate() {
        if (scheduleRules == null || scheduleRules.getRecurrence() == null || effect == null || stackingRules == null) {
            throw new IllegalArgumentException("Schedule, recurrence, effect and stacking rules are required");
        }
        try {
            java.time.ZoneId.of(scheduleRules.getTimezone());
        } catch (Exception ex) {
            throw new IllegalArgumentException("A valid schedule timezone is required");
        }
        if (effect.getType() == null || effect.getType().isBlank() || !Double.isFinite(effect.getValue()) || effect.getValue() < 0) {
            throw new IllegalArgumentException("Effect requires a type and a nonnegative finite value");
        }
        var windows = scheduleRules.getIntraDayWindows();
        if (windows == null || windows.isEmpty() || windows.stream().anyMatch(window -> window == null
                || window.getStartTime() == null || window.getEndTime() == null
                || !window.getStartTime().isBefore(window.getEndTime()))) {
            throw new IllegalArgumentException("Intraday windows require a start time before their end time");
        }
        Recurrence recurrence = scheduleRules.getRecurrence();
        if (recurrence instanceof com.foodapp.promotion_service.domain.model.recurrence.WeeklyRecurrence weekly) {
            if (weekly.getDaysOfWeek() == null || weekly.getDaysOfWeek().isEmpty())
                throw new IllegalArgumentException("Weekly recurrence requires days_of_week");
            try { weekly.getDaysOfWeek().forEach(java.time.DayOfWeek::valueOf); }
            catch (Exception ex) { throw new IllegalArgumentException("Invalid day of week"); }
        } else if (recurrence instanceof com.foodapp.promotion_service.domain.model.recurrence.MonthlyRecurrence monthly) {
            validateNumbers(monthly.getDaysOfMonth(), 31, "days_of_month");
        } else if (recurrence instanceof com.foodapp.promotion_service.domain.model.recurrence.AnnuallyRecurrence annual) {
            validateNumbers(annual.getDaysOfMonth(), 31, "days_of_month");
            validateNumbers(annual.getMonthsOfYear(), 12, "months_of_year");
        }
    }

    private static void validateNumbers(List<Integer> values, int maximum, String field) {
        if (values == null || values.isEmpty() || values.stream().anyMatch(value -> value == null || value < 1 || value > maximum)) {
            throw new IllegalArgumentException("Invalid " + field);
        }
    }

    @JsonProperty("schedule_rules") // time related
    private ScheduleRules scheduleRules;

    @JsonProperty("effect") // price related
    private Effect effect;

    @JsonProperty("stacking_rules") // priority related
    private StackingRules stackingRules;

    // --- Inner Static Classes ---

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScheduleRules {
        private String timezone;
        private Recurrence recurrence;

        @JsonProperty("intraday_windows")
        private List<IntraDayWindow> intraDayWindows;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IntraDayWindow {
        @JsonProperty("start_time")
        private LocalTime startTime;

        @JsonProperty("end_time")
        private LocalTime endTime;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Effect {
        private String type; // e.g., "PERCENTAGE_OFF_ORDER"
        private double value;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StackingRules {
        private int priority;
        private String behavior; // e.g., "EXCLUSIVE"
    }
}
