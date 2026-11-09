package dev.demonz.zdiscord.util;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Drives the seasonal event clock: announces the countdown, fires the opening
 * and closing boundaries exactly once each per window, and greets late joiners.
 * All Bukkit-facing work is delegated to the callbacks so this stays testable.
 */
public final class HalloweenEasterEgg implements AutoCloseable {

    /**
     * Window lifecycle hooks. Every method has a no-op default so callers only
     * implement what they need.
     */
    public interface PhaseListener {
        default void onWindowOpen(LocalDate windowStart) { }

        default void onFinale(LocalDate windowStart, LocalDate windowEnd) { }

        /**
         */
        default void onCountdown(int daysRemaining, LocalDate windowStart) { }
    }

    private static final PhaseListener NO_PHASES = new PhaseListener() { };

    private final Clock clock;
    private final ScheduledExecutorService executor;
    private final Consumer<String> console;
    private final Runnable notifyOperators;
    private final PhaseListener phases;
    private final String label;
    private final String greeting;
    private final Set<UUID> greetedPlayers = new HashSet<>();
    private final Set<LocalDate> openedWindows = new HashSet<>();
    private final Set<LocalDate> finalisedWindows = new HashSet<>();
    private volatile HalloweenWindow window = HalloweenWindow.DEFAULT;
    private ScheduledFuture<?> midnightTask;
    private ScheduledFuture<?> periodicTask;
    private boolean running;
    private boolean closed;
    private LocalDate openedWindowStart;
    private LocalDate greetedWindowStart;

    public HalloweenEasterEgg(String name, Consumer<String> console, Runnable notifyOperators) {
        this(name, console, notifyOperators, HalloweenWindow.DEFAULT, NO_PHASES);
    }

    public HalloweenEasterEgg(String name, Consumer<String> console,
                              HalloweenWindow window, PhaseListener phases) {
        this(name, console, () -> { }, window, phases);
    }

    public HalloweenEasterEgg(String name, Consumer<String> console, Runnable notifyOperators,
                              HalloweenWindow window, PhaseListener phases) {
        this(name, console, notifyOperators, window, phases, ZoneId.systemDefault());
    }

    public HalloweenEasterEgg(String name, Consumer<String> console, Runnable notifyOperators,
                              HalloweenWindow window, PhaseListener phases, ZoneId zone) {
        this(name, console, notifyOperators, window, phases, zone, "Halloween", "Happy Halloween!");
    }

    public HalloweenEasterEgg(String name, Consumer<String> console, Runnable notifyOperators,
                              HalloweenWindow window, PhaseListener phases, ZoneId zone,
                              String label, String greeting) {
        this(Clock.system(zone == null ? ZoneId.systemDefault() : zone),
                newDaemonExecutor(name, label), console, notifyOperators, window, phases,
                label, greeting);
    }

    HalloweenEasterEgg(Clock clock, ScheduledExecutorService executor,
                       Consumer<String> console, Runnable notifyOperators) {
        this(clock, executor, console, notifyOperators, HalloweenWindow.DEFAULT, NO_PHASES,
                "Halloween", "Happy Halloween!");
    }

    HalloweenEasterEgg(Clock clock, ScheduledExecutorService executor,
                       Consumer<String> console, Runnable notifyOperators,
                       HalloweenWindow window, PhaseListener phases) {
        this(clock, executor, console, notifyOperators, window, phases,
                "Halloween", "Happy Halloween!");
    }

    HalloweenEasterEgg(Clock clock, ScheduledExecutorService executor,
                       Consumer<String> console, Runnable notifyOperators,
                       HalloweenWindow window, PhaseListener phases,
                       String label, String greeting) {
        this.clock = clock;
        this.executor = executor;
        this.console = console;
        this.notifyOperators = notifyOperators;
        this.window = window == null ? HalloweenWindow.DEFAULT : window;
        this.phases = phases == null ? NO_PHASES : phases;
        this.label = label == null || label.isBlank() ? "Halloween" : label;
        this.greeting = greeting == null || greeting.isBlank() ? "Happy Halloween!" : greeting;
    }

    private static ScheduledExecutorService newDaemonExecutor(String name, String label) {
        String threadLabel = label == null || label.isBlank() ? "Halloween" : label;
        return Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, name + "-" + threadLabel);
            thread.setDaemon(true);
            return thread;
        });
    }

    public synchronized void start() {
        if (running || closed) return;
        running = true;
        checkDate(true);
        if (running) {
            periodicTask = executor.scheduleWithFixedDelay(() -> checkDate(false), 7, 7, TimeUnit.HOURS);
        }
    }

    public synchronized void setWindow(HalloweenWindow window) {
        if (window == null || this.window.equals(window)) return;
        this.window = window;
        openedWindowStart = null;
        greetedWindowStart = null;
        openedWindows.clear();
        finalisedWindows.clear();
        greetedPlayers.clear();
        if (running) checkDate(true);
    }

    public HalloweenWindow getWindow() {
        return window;
    }

    public synchronized boolean isWindowActive() {
        return running && window.isActive(LocalDate.now(clock));
    }

    public long daysUntilStart() {
        return window.daysUntilStart(LocalDate.now(clock));
    }

    private synchronized void checkDate(boolean startup) {
        if (!running) return;
        LocalDate today = LocalDate.now(clock);
        HalloweenWindow current = window;

        if (openedWindowStart != null && current.endIn(openedWindowStart.getYear()).isBefore(today)) {
            finalise(current, openedWindowStart);
        }
        if (!running) return;
        if (startup) {
            finalise(current, current.mostRecentClosedStart(today));
        } else {
            LocalDate finaleFor = current.finaleOn(today);
            if (finaleFor != null) finalise(current, finaleFor);
        }
        if (!running) return;

        if (current.isActive(today)) {
            LocalDate startFor = current.windowStartOn(today);
            if (startFor != null && openedWindows.add(startFor)) {
                openedWindowStart = startFor;
                if (!startFor.equals(greetedWindowStart)) {
                    greetedWindowStart = startFor;
                    greetedPlayers.clear();
                }
                LocalDate announced = startFor;
                console.accept(greeting);
                fire(() -> phases.onWindowOpen(announced));
            }
            if (!running) return;
            try {
                notifyOperators.run();
            } catch (RuntimeException failure) {
                console.accept("Could not deliver " + label + " greeting: " + failure.getMessage());
            }
        } else {
            long days = current.daysUntilStart(today);
            LocalDate upcoming = current.nextStartOnOrAfter(today);
            if (startup && current.isCountdownMonth(today)) {
                console.accept(label + " in " + days + (days == 1 ? " day!" : " days!"));
            }
            fire(() -> phases.onCountdown((int) days, upcoming));
        }

        if (running) scheduleNextBoundary();
    }

    private void finalise(HalloweenWindow current, LocalDate windowStart) {
        if (!finalisedWindows.add(windowStart)) return;
        LocalDate windowEnd = current.endIn(windowStart.getYear());
        fire(() -> phases.onFinale(windowStart, windowEnd));
    }

    private void fire(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            console.accept(label + " phase callback failed: " + failure.getMessage());
        }
    }

    private void scheduleNextBoundary() {
        if (midnightTask != null) midnightTask.cancel(false);
        ZonedDateTime now = ZonedDateTime.now(clock);
        ZonedDateTime next = nextBoundary(now);
        long delay = Math.max(1L, Duration.between(now, next).toMillis());
        midnightTask = executor.schedule(() -> checkDate(false), delay, TimeUnit.MILLISECONDS);
    }

    private ZonedDateTime nextBoundary(ZonedDateTime now) {
        HalloweenWindow current = window;
        ZonedDateTime best = null;
        for (int year : new int[]{now.getYear() - 1, now.getYear(), now.getYear() + 1}) {
            ZonedDateTime startAt = current.startIn(year).atStartOfDay(now.getZone());
            ZonedDateTime finaleAt = current.endIn(year).plusDays(1).atStartOfDay(now.getZone());
            best = earlierFuture(best, startAt, now);
            best = earlierFuture(best, finaleAt, now);
        }
        return best == null
                ? now.plusDays(1)
                : best;
    }

    private static ZonedDateTime earlierFuture(ZonedDateTime best, ZonedDateTime candidate,
                                              ZonedDateTime now) {
        if (!candidate.isAfter(now)) return best;
        return best == null || candidate.isBefore(best) ? candidate : best;
    }

    public synchronized void greetPlayer(UUID playerId, Consumer<String> sendMessage) {
        if (!running) return;
        LocalDate startFor = window.windowStartOn(LocalDate.now(clock));
        if (startFor == null) return;
        if (!startFor.equals(greetedWindowStart)) {
            greetedWindowStart = startFor;
            greetedPlayers.clear();
        }
        if (greetedPlayers.contains(playerId)) return;
        sendMessage.accept(greeting);
        greetedPlayers.add(playerId);
    }

    @Override
    public synchronized void close() {
        running = false;
        closed = true;
        if (midnightTask != null) midnightTask.cancel(false);
        if (periodicTask != null) periodicTask.cancel(false);
        executor.shutdownNow();
        greetedPlayers.clear();
        openedWindows.clear();
        finalisedWindows.clear();
    }
}
