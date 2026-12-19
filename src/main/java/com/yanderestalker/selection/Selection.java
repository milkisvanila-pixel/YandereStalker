package com.yanderestalker.selection;

import java.util.*;

public final class Selection {
    private UUID favorite;
    private final Map<UUID,Integer> scores = new HashMap<>();
    private final Map<UUID,Map<String,Long>> timers = new HashMap<>();
    public UUID favorite() { return favorite; }
    public int score(UUID id) { return scores.getOrDefault(id,0); }
    public boolean accept(UUID id, String signal, long tick, int cooldown, int points) {
        if (favorite != null && !favorite.equals(id)) return false;
        var clock = timers.computeIfAbsent(id, key -> new HashMap<>());
        if (clock.getOrDefault(signal,0L) > tick) return false;
        clock.put(signal,tick+cooldown);
        scores.put(id, Math.clamp(score(id)+points, 0, 100));
        return true;
    }

    public boolean decide() {
        if (favorite != null) return false;
        var leaders = scores.entrySet().stream().sorted(Map.Entry.<UUID,Integer>comparingByValue().reversed())
            .limit(2).toList();
        if (leaders.isEmpty() || leaders.getFirst().getValue() < 30 ||
            leaders.size() > 1 && leaders.getFirst().getValue()-leaders.getLast().getValue() < 3) return false;
        favorite = leaders.getFirst().getKey();
        return true;
    }
}
