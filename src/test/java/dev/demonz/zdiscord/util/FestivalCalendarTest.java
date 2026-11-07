package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FestivalCalendarTest {

    @Test
    void defaultsIncludeChristmasNewYearAndAdditionalFestivals() {
        var festivals = FestivalCalendar.defaults();
        assertEquals(List.of("christmas", "new-year", "halloween", "valentines", "st-patricks", "april-fools"),
                festivals.stream().map(FestivalCalendar.Festival::id).toList());
        assertEquals(MonthDay.of(12, 25), festivals.get(0).date());
        assertEquals(MonthDay.of(1, 1), festivals.get(1).date());
        assertEquals(MonthDay.of(10, 31), festivals.get(2).date());
    }

    @Test
    void daysUntilCountsDownAndWrapsIntoNextYear() {
        MonthDay christmas = MonthDay.of(12, 25);
        assertEquals(1L, FestivalCalendar.daysUntil(christmas, LocalDate.of(2026, 12, 24)));
        assertEquals(0L, FestivalCalendar.daysUntil(christmas, LocalDate.of(2026, 12, 25)));
        assertEquals(364L, FestivalCalendar.daysUntil(christmas, LocalDate.of(2026, 12, 26)));
        assertEquals(LocalDate.of(2027, 12, 25),
                FestivalCalendar.nextOnOrAfter(christmas, LocalDate.of(2026, 12, 26)));
    }

    @Test
    void newYearCountdownWindowIsOneMonth() {
        MonthDay newYear = MonthDay.of(1, 1);
        assertEquals(30L, FestivalCalendar.daysUntil(newYear, LocalDate.of(2026, 12, 2)));
        assertEquals(31L, FestivalCalendar.daysUntil(newYear, LocalDate.of(2026, 12, 1)));
        assertTrue(FestivalCalendar.isWithinWindow(newYear, LocalDate.of(2026, 12, 2), 30));
        assertFalse(FestivalCalendar.isWithinWindow(newYear, LocalDate.of(2026, 12, 1), 30));
        assertTrue(FestivalCalendar.isWithinWindow(newYear, LocalDate.of(2027, 1, 1), 30));
        assertFalse(FestivalCalendar.isWithinWindow(newYear, LocalDate.of(2027, 1, 2), 30));
    }

    @Test
    void leapDayFestivalFallsBackInNonLeapYears() {
        MonthDay leapDay = MonthDay.of(2, 29);
        assertEquals(LocalDate.of(2028, 2, 29),
                FestivalCalendar.nextOnOrAfter(leapDay, LocalDate.of(2028, 2, 29)));
        assertEquals(LocalDate.of(2027, 2, 28),
                FestivalCalendar.nextOnOrAfter(leapDay, LocalDate.of(2027, 1, 1)));
    }

    @Test
    void parseKeepsValidEntriesAndSkipsInvalidOnes() {
        List<String> warnings = new ArrayList<>();
        var festivals = FestivalCalendar.parse(List.of(
                Map.of("id", "custom-day", "name", "Custom Day", "date", "06-15", "wish", "Have a great day!"),
                Map.of("id", "bad date", "name", "Broken", "date", "13-40", "wish", "Nope"),
                Map.of("id", "custom-day", "name", "Duplicate", "date", "06-16", "wish", "Duplicate"),
                Map.of("id", "silent", "date", "07-04")), warnings::add);

        assertEquals(2, festivals.size());
        assertEquals("custom-day", festivals.get(0).id());
        assertEquals("Have a great day!", festivals.get(0).wish());
        assertEquals("silent", festivals.get(1).id());
        assertEquals(2, warnings.size());
    }

    @Test
    void parseFallsBackToDefaultsWhenEmptyOrFullyInvalid() {
        assertEquals(FestivalCalendar.defaults(),
                FestivalCalendar.parse(List.of(), warning -> { }));
        assertEquals(FestivalCalendar.defaults(),
                FestivalCalendar.parse(List.of(Map.of("id", "x", "date", "nope")), warning -> { }));
    }
}
