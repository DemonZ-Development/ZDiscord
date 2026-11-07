package dev.demonz.zdiscord.util;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class FestivalCalendar {

    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]*$");

    public record Festival(String id, String name, MonthDay date, String wish) {
        public Festival {
            id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
            name = name == null || name.isBlank() ? id : name.trim();
            wish = wish == null ? "" : wish.trim();
        }

        public LocalDate nextOnOrAfter(LocalDate today) {
            return FestivalCalendar.nextOnOrAfter(date, today);
        }

        public long daysUntil(LocalDate today) {
            return FestivalCalendar.daysUntil(date, today);
        }

        public boolean isToday(LocalDate today) {
            return today != null && date.equals(MonthDay.from(today));
        }
    }

    private FestivalCalendar() {
    }

    public static List<Festival> defaults() {
        return List.of(
                new Festival("christmas", "Christmas", MonthDay.of(12, 25),
                        "Merry Christmas! Wishing you a wonderful holiday season."),
                new Festival("new-year", "New Year", MonthDay.of(1, 1),
                        "Happy New Year! Wishing you a great year ahead."),
                new Festival("halloween", "Halloween", MonthDay.of(10, 31),
                        "Happy Halloween! Stay safe out there."),
                new Festival("valentines", "Valentine's Day", MonthDay.of(2, 14),
                        "Happy Valentine's Day!"),
                new Festival("st-patricks", "St. Patrick's Day", MonthDay.of(3, 17),
                        "Happy St. Patrick's Day!"),
                new Festival("april-fools", "April Fools' Day", MonthDay.of(4, 1),
                        "Happy April Fools' Day!"));
    }

    public static List<Festival> parse(List<? extends Map<?, ?>> entries, Consumer<String> warn) {
        if (entries == null || entries.isEmpty()) return defaults();
        Consumer<String> sink = warn == null ? ignored -> { } : warn;
        List<Festival> result = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (Map<?, ?> entry : entries) {
            if (entry == null) continue;
            String id = text(entry, "id").toLowerCase(Locale.ROOT);
            String name = text(entry, "name");
            String wish = text(entry, "wish");
            if (wish.isEmpty()) wish = text(entry, "message");
            String dateText = text(entry, "date");
            MonthDay date = parseMonthDay(dateText);
            if (!ID_PATTERN.matcher(id).matches()) {
                sink.accept("Skipping festival with invalid id: " + id);
                continue;
            }
            if (date == null) {
                sink.accept("Skipping festival " + id + " with invalid date: " + dateText);
                continue;
            }
            if (!seen.add(id)) {
                sink.accept("Skipping duplicate festival id: " + id);
                continue;
            }
            result.add(new Festival(id, name.isBlank() ? id : name, date, wish));
        }
        return result.isEmpty() ? defaults() : List.copyOf(result);
    }

    public static MonthDay parseMonthDay(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        int separator = trimmed.indexOf('-');
        if (separator < 0) return null;
        try {
            int month = Integer.parseInt(trimmed.substring(0, separator).trim());
            int day = Integer.parseInt(trimmed.substring(separator + 1).trim());
            return MonthDay.of(month, day);
        } catch (RuntimeException failure) {
            return null;
        }
    }

    public static LocalDate nextOnOrAfter(MonthDay date, LocalDate today) {
        if (date == null || today == null) return null;
        LocalDate candidate = dateOn(date, today.getYear());
        return candidate.isBefore(today) ? dateOn(date, today.getYear() + 1) : candidate;
    }

    public static long daysUntil(MonthDay date, LocalDate today) {
        LocalDate next = nextOnOrAfter(date, today);
        return next == null ? -1L : ChronoUnit.DAYS.between(today, next);
    }

    public static boolean isWithinWindow(MonthDay date, LocalDate today, int windowDays) {
        if (today == null || windowDays < 0) return false;
        long days = daysUntil(date, today);
        return days >= 0 && days <= windowDays;
    }

    private static LocalDate dateOn(MonthDay date, int year) {
        try {
            return date.atYear(year);
        } catch (RuntimeException failure) {
            return MonthDay.of(date.getMonthValue(), 28).atYear(year);
        }
    }

    private static String text(Map<?, ?> entry, String key) {
        Object value = entry.get(key);
        return value == null ? "" : value.toString().trim();
    }
}
