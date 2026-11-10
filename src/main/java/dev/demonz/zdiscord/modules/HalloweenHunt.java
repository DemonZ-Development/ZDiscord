package dev.demonz.zdiscord.modules;

import dev.demonz.zdiscord.storage.StorageManager;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class HalloweenHunt {

    private final String tallyStat;
    private final String windowMarkerKey;
    private final String finaleMarkerPrefix;

    private final StorageManager storage;
    private final Map<UUID, Long> scores = new HashMap<>();
    private final Set<LocalDate> claimedFinales = new HashSet<>();
    private String windowMarker;

    public HalloweenHunt(StorageManager storage) {
        this(storage, "halloween_kills", "halloween");
    }

    public HalloweenHunt(StorageManager storage, String tallyStat, String markerPrefix) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.tallyStat = Objects.requireNonNull(tallyStat, "tallyStat");
        String prefix = Objects.requireNonNull(markerPrefix, "markerPrefix");
        this.windowMarkerKey = prefix + ".window-start";
        this.finaleMarkerPrefix = prefix + ".finale.";
        windowMarker = storage.getData(windowMarkerKey, "");
        storage.loadStats().forEach((uuid, stats) -> {
            if (stats.containsKey(this.tallyStat)) {
                scores.put(uuid, Math.max(0L, stats.get(this.tallyStat)));
            }
        });
    }

    public synchronized boolean beginWindow(LocalDate start) {
        if (start == null) return false;
        String marker = start.toString();
        if (marker.equals(windowMarker)) return false;

        for (UUID uuid : scores.keySet()) {
            storage.saveStat(uuid, tallyStat, 0L);
        }
        storage.setData(windowMarkerKey, marker);
        windowMarker = marker;
        scores.clear();
        return true;
    }

    public synchronized long score(UUID uuid) {
        return scores.getOrDefault(Objects.requireNonNull(uuid, "uuid"), 0L);
    }

    public synchronized long addScore(UUID uuid, long amount) {
        long before = score(uuid);
        if (amount <= 0L || before == Long.MAX_VALUE) return before;

        long after = amount > Long.MAX_VALUE - before ? Long.MAX_VALUE : before + amount;
        storage.saveStat(uuid, tallyStat, after);
        scores.put(uuid, after);
        return after;
    }

    public synchronized List<Map.Entry<UUID, Long>> standings(int limit) {
        if (limit <= 0) return List.of();
        return scores.entrySet().stream()
                .filter(entry -> entry.getValue() > 0L)
                .map(entry -> Map.entry(entry.getKey(), entry.getValue()))
                .sorted(Map.Entry.<UUID, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .toList();
    }

    public synchronized boolean claimFinale(LocalDate windowStart) {
        if (windowStart == null
                || !windowStart.toString().equals(windowMarker)
                || claimedFinales.contains(windowStart)
                || scores.values().stream().noneMatch(value -> value > 0L)) {
            return false;
        }

        String finaleKey = finaleMarkerPrefix + windowStart;
        if (!storage.getData(finaleKey, "").isEmpty()) return false;
        storage.setData(finaleKey, "claimed");
        claimedFinales.add(windowStart);
        return true;
    }

    public static List<Long> crossedMilestones(long before, long after, List<Long> milestones) {
        if (after <= before || milestones == null) return List.of();
        return milestones.stream()
                .filter(Objects::nonNull)
                .filter(value -> value > 0L && value > before && value <= after)
                .distinct()
                .sorted()
                .toList();
    }
}
