package com.ghosts.abyss.yuta;

import java.util.List;

public final class ClientYutaTechniqueCache {
    private static List<Entry> entries = List.of();
    private static int domainIdx = -1;
    public static void update(List<Entry> list, int idx) { entries = List.copyOf(list); domainIdx = idx; }
    public static List<Entry> getAll() { return entries; }
    public static int getDomainIdx() { return domainIdx; }
    public static int getCount() { return entries.size(); }
    public static void clear() { entries = List.of(); domainIdx = -1; }
    public static boolean enabled(int idx) { return idx >= 0 && idx < entries.size() && entries.get(idx).enabled(); }
    public record Entry(double skill, double cooldownTicks, String name, double ceCost, boolean enabled) {
        public Entry(double skill, double cooldownTicks, String name, double ceCost) {
            this(skill, cooldownTicks, name, ceCost, true);
        }
    }
}
