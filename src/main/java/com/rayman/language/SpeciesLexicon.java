package com.rayman.language;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Shared vocabulary for a species — the collective linguistic memory that survives
 * individual death and bootstraps new members' personal lexicons.
 *
 * Held inside {@link com.rayman.social.SpeciesKnowledgeStore.Lineage}; one instance
 * per entity type.  Individual mobs get their own {@code SpeciesLexicon} as a personal
 * lexicon; the species-level instance is updated on death via {@link #absorb}.
 *
 * Thread safety: not required — all access is on the server thread.
 */
public class SpeciesLexicon {

    /** Hard cap on entries; weakest entry is evicted when exceeded. */
    public static final int MAX_ENTRIES = 32;

    /** compactKey → LexiconEntry */
    private final Map<Integer, LexiconEntry> entries = new LinkedHashMap<>();

    // ── Learning API ──────────────────────────────────────────────────────

    /**
     * Observe an utterance in a given situation slot (co-occurrence learning).
     * Creates the entry if it doesn't exist; evicts the weakest when over cap.
     */
    public void observe(Utterance utterance, int slot, float delta, long tick) {
        if (utterance == null || slot < 0 || slot >= LexiconEntry.SLOT_COUNT || delta <= 0f) return;
        int key = utterance.compactKey();
        LexiconEntry entry = entries.computeIfAbsent(key, k -> new LexiconEntry(utterance));
        entry.reinforce(slot, delta, tick);
        if (entries.size() > MAX_ENTRIES) evictWeakest();
    }

    /**
     * Absorb a foreign entry (e.g. from a dying mob) with an attenuation factor.
     * Merges meaning vectors and confidence additively — capped at 1.0.
     */
    public void absorb(LexiconEntry foreign, float inheritWeight) {
        if (foreign == null || inheritWeight <= 0f) return;
        int key = foreign.utterance.compactKey();
        LexiconEntry existing = entries.computeIfAbsent(key, k -> new LexiconEntry(foreign.utterance));
        for (int i = 0; i < LexiconEntry.SLOT_COUNT; i++) {
            existing.meaning[i] = Math.min(1f, existing.meaning[i] + foreign.meaning[i] * inheritWeight);
        }
        // M-11: use the same inheritWeight for confidence as for meaning (was *0.50f, causing
        // meaning to grow faster than confidence → semantically inconsistent inheritance).
        existing.confidence = Math.min(1f,
                existing.confidence + foreign.confidence * inheritWeight);
        existing.usageCount += Math.max(1, (int)(foreign.usageCount * inheritWeight));
        // M-10: update lastReinforcedTick so the absorbed entry doesn't decay immediately
        // (new entries created via computeIfAbsent have sentinel tick; absorb must set it)
        existing.lastReinforcedTick = foreign.lastReinforcedTick;
        if (entries.size() > MAX_ENTRIES) evictWeakest();
    }

    // ── Query API ─────────────────────────────────────────────────────────

    /** Lookup by utterance; returns null if not present. */
    public LexiconEntry get(Utterance utterance) {
        return utterance != null ? entries.get(utterance.compactKey()) : null;
    }

    /**
     * Top N entries ordered by confidence descending.
     * Returns an unmodifiable snapshot — safe to iterate while the lexicon mutates.
     */
    public List<LexiconEntry> topEntries(int n) {
        if (n <= 0) return Collections.emptyList();
        return entries.values().stream()
                .sorted((a, b) -> Float.compare(b.confidence, a.confidence))
                .limit(n)
                .collect(Collectors.toList());
    }

    public int size() { return entries.size(); }

    // ── Maintenance ───────────────────────────────────────────────────────

    /**
     * Decay all entries; remove those whose confidence and meaning have faded to near zero.
     * Call periodically (e.g. on mob death or once per minute server-time).
     */
    public void decay(long currentTick) {
        entries.values().forEach(e -> e.decay(currentTick));
        entries.entrySet().removeIf(e -> {
            LexiconEntry entry = e.getValue();
            if (entry.confidence >= 0.01f) return false;
            for (float m : entry.meaning) if (m >= 0.01f) return false;
            return true;
        });
    }

    // ── Serialization ─────────────────────────────────────────────────────

    /** Convert to a Gson-friendly flat list for persistence. */
    public List<SerialEntry> toSerialForm() {
        List<SerialEntry> list = new ArrayList<>(entries.size());
        for (LexiconEntry e : entries.values()) {
            list.add(new SerialEntry(e));
        }
        return list;
    }

    /** Reconstruct a SpeciesLexicon from a serialized list. */
    public static SpeciesLexicon fromSerialForm(List<SerialEntry> serial) {
        SpeciesLexicon lex = new SpeciesLexicon();
        if (serial == null) return lex;
        for (SerialEntry s : serial) {
            if (s.phonemes == null || s.phonemes.length == 0) continue;
            Utterance u = Utterance.fromPhonemes(s.phonemes);
            if (u == null) continue;
            LexiconEntry e = new LexiconEntry(u);
            int slots = Math.min(s.meaning != null ? s.meaning.length : 0, LexiconEntry.SLOT_COUNT);
            for (int i = 0; i < slots; i++) e.meaning[i] = s.meaning[i];
            e.confidence         = s.confidence;
            e.usageCount         = s.usageCount;
            e.lastReinforcedTick = s.lastReinforcedTick;
            lex.entries.put(u.compactKey(), e);
        }
        return lex;
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private void evictWeakest() {
        int weakestKey = -1;
        float weakestConf = Float.MAX_VALUE;
        for (Map.Entry<Integer, LexiconEntry> e : entries.entrySet()) {
            if (e.getValue().confidence < weakestConf) {
                weakestConf = e.getValue().confidence;
                weakestKey  = e.getKey();
            }
        }
        if (weakestKey >= 0) entries.remove(weakestKey);
    }

    // ── Nested serialization DTO ──────────────────────────────────────────

    /** Flat Gson-serializable representation of one LexiconEntry. */
    public static class SerialEntry {
        public int[]   phonemes;
        public float[] meaning = new float[LexiconEntry.SLOT_COUNT];
        public float   confidence;
        public int     usageCount;
        public long    lastReinforcedTick;

        /** Required by Gson. */
        public SerialEntry() {}

        SerialEntry(LexiconEntry e) {
            int[] ph = e.utterance.phonemes;
            this.phonemes            = new int[ph.length];
            System.arraycopy(ph, 0, this.phonemes, 0, ph.length);
            System.arraycopy(e.meaning, 0, this.meaning, 0, LexiconEntry.SLOT_COUNT);
            this.confidence          = e.confidence;
            this.usageCount          = e.usageCount;
            this.lastReinforcedTick  = e.lastReinforcedTick;
        }
    }
}
