package com.rayman.language;

import java.util.ArrayList;
import java.util.Random;

/**
 * Generates human-readable Ukrainian utterances from a bot's internal intent.
 *  
 * <p>The generator is designed with word economy in mind: bots produce 1-3 word
 * phrases, not full sentences. It layers three optional components:</p>
 * <ul>
 *   <li><b>Optional curse prefix</b> – triggered only in critical states.</li>
 *   <li><b>Optional emotional prefix</b> – drawn from the bot's FeelingsSystem.</li>
 *   <li><b>1-2 concept words</b> – core semantic payload.</li>
 * </ul>
 * 
 * <p>{@code UkrainianUtteranceGenerator} bridges the neural layer (which works
 * in abstract ontology / {@link LexiconEntry} slots) and the player-facing
 * text layer.</p>
 */
public final class UkrainianUtteranceGenerator {

    // ── simple helpers that mirror a real Feelings/Body/Nervous API ───

    /** Simulated fear factor 0..1 from FeelingsSystem. */
    public static float getFear() { return 0.0f; /* stub – override */ }

    /** Simulated adrenaline factor 0..1 from FeelingsSystem. */
    public static float getAdrenaline() { return 0.0f; /* stub – override */ }

    /** Simulated calm/peaceful factor 0..1. */
    public static float getCalm() { return 0.0f; /* stub – override */ }

    /** Health ratio 0..1 from BodyState. */
    public static float getHealthRatio() { return 1.0f; /* stub – override */ }

    /** Pain level 0..1 from BodyState. */
    public static float getPain() { return 0.0f; /* stub – override */ }

    /** Global panic flag from NervousSystem. */
    public static boolean isPanicking() { return false; /* stub – override */ }

    // ── core generation ──────────────────────────────────────────────

    private static final Random RNG = new Random();

    /** 
     * Produce a Ukrainian phrase given a {@link LexiconEntry} dominant slot.
     * 
     * @param dominantSlot one of {@link LexiconEntry#SLOT_DANGER} … {@link LexiconEntry#SLOT_CONTACT}
     * @return non-null, trimmed Ukrainian string (1-4 words typically)
     */
    public static String generate(int dominantSlot) {
        StringBuilder out = new StringBuilder();

        boolean curseMode = shouldCurse();

        // Optional curse prefix
        if (curseMode) {
            String curse = pick(UkrainianVocabulary.Concept.CURSE);
            out.append(curse).append("! ");
        }

        // Optional emotional prefix
        String emotion = pickEmotionalPrefix(dominantSlot, curseMode);
        if (emotion != null) {
            out.append(emotion).append(", ");
        }

        // Core concept words (1-2) based on slot
        appendCore(out, dominantSlot);

        return out.toString().trim();
    }

    // ── internal helpers ───────────────────────────────────────────────

    /** Curses appear when health is critically low, pain spikes, or panic sets in. */
    private static boolean shouldCurse() {
        return getHealthRatio() < 0.25f
            || getPain() > 0.6f
            || isPanicking();
    }

    /** Map LexiconEntry slots to vocabulary concepts. */
    private static UkrainianVocabulary.Concept mapSlot(int slot) {
        return switch (slot) {
            case LexiconEntry.SLOT_DANGER  -> UkrainianVocabulary.Concept.DANGER;
            case LexiconEntry.SLOT_FOOD    -> UkrainianVocabulary.Concept.FOOD;
            case LexiconEntry.SLOT_SAFE    -> UkrainianVocabulary.Concept.SAFE;
            case LexiconEntry.SLOT_ATTACK  -> UkrainianVocabulary.Concept.ATTACK;
            case LexiconEntry.SLOT_RETREAT -> UkrainianVocabulary.Concept.RETREAT;
            case LexiconEntry.SLOT_CONTACT -> UkrainianVocabulary.Concept.GREETING; // contact → greeting / social
            default                        -> UkrainianVocabulary.Concept.EMOTIONAL;
        };
    }

    /** Pick a random word from a concept pool. */
    private static String pick(UkrainianVocabulary.Concept c) {
        return UkrainianVocabulary.pick(c, RNG);
    }

    /** Build the emotional prefix based on internal state and slot. */
    private static String pickEmotionalPrefix(int slot, boolean curseMode) {
        float fear      = getFear();
        float calm      = getCalm();
        float adrenaline = getAdrenaline();

        if (curseMode || isPanicking()) {
            return pickWeighted(new String[]{"трясця", "блядь"}, new float[]{0.5f, 0.5f});
        }

        if (fear > 0.5f) {
            return chance(0.5f) ? "боюся" : "тікай";
        }
        if (adrenaline > 0.5f) {
            return chance(0.5f) ? "швидко" : "бий";
        }
        if (calm > 0.6f) {
            return chance(0.5f) ? "тиша" : "тепло";
        }

        // Default emotional prefix for RETREAT
        if (slot == LexiconEntry.SLOT_RETREAT) {
            return chance(0.5f) ? "рятуй" : "ховайся";
        }
        // Default emotional prefix for ATTACK
        if (slot == LexiconEntry.SLOT_ATTACK) {
            return chance(0.5f) ? "знищ" : "удар";
        }
        // Default for GREETING
        if (slot == LexiconEntry.SLOT_CONTACT) {
            return chance(0.5f) ? "добрий" : "привіт";
        }

        return null; // no prefix for neutral / unemotional utterances
    }

    /** Append 1-2 core words based on slot. */
    private static void appendCore(StringBuilder out, int slot) {
        UkrainianVocabulary.Concept concept = mapSlot(slot);

        // Determine total words for the core (1 or 2, weighted)
        int count = RNG.nextFloat() < 0.40f ? 1 : 2;

        if (count == 1) {
            out.append(pick(concept));
        } else {
            // Two words: try to avoid picking the same synonym twice
            String w1 = pick(concept);
            String w2;
            int guard = 0;
            do {
                w2 = pick(concept);
            } while (w1.equals(w2) && ++guard < 5);
            out.append(w1).append(", ").append(w2);
        }
    }

    // ── tiny utility ───────────────────────────────────────────────────

    private static boolean chance(float p) {
        return RNG.nextFloat() < p;
    }

    /** Weighted random choice from a String array. */
    private static String pickWeighted(String[] items, float[] weights) {
        float total = 0f;
        for (float w : weights) total += w;
        float r = RNG.nextFloat() * total;
        float cum = 0f;
        for (int i = 0; i < items.length; i++) {
            cum += weights[i];
            if (r <= cum) return items[i];
        }
        return items[items.length - 1];
    }

}
