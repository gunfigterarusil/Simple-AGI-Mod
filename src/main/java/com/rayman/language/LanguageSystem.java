package com.rayman.language;

import com.rayman.social.CognitiveTier;
import net.minecraft.util.RandomSource;

import java.util.*;

import static java.util.Arrays.fill;

/**
 * Per-mob language processor — the cognitive unit that connects phoneme sequences
 * to situational meaning through co-occurrence learning.
 *
 * Key design principles:
 * - No hardcoded word meanings; all associations emerge from co-occurrence.
 * - Personal lexicon grows through individual experience.
 * - Species lexicon is a shared read-only reference that bootstraps new mobs.
 * - PRIMITIVE tier mobs have no language system (returns null utterances).
 * - INTELLIGENT+ mobs can supply semantic hints when sharing words (teaching).
 *
 * Phase 10: Emergent language — "мова яка виникає знизу вгору"
 */
public class LanguageSystem {

    private final CognitiveTier  tier;
    /** Shared species vocabulary — read at startup, never written here. */
    private final SpeciesLexicon speciesLexicon;
    /** Individual growing vocabulary — written here, absorbed into species on death. */
    private final SpeciesLexicon personalLexicon;

    private Utterance lastUtterance;
    /** Active meaning snapshot reset each tick — consumed by MindContext builder. */
    private final float[] activeMeaning = new float[LexiconEntry.SLOT_COUNT];
    /** Minimum ticks between vocalizations (prevents spam). */
    private int vocaliseCooldown = 0;
    private long currentTick = 0;

    // ── Construction ──────────────────────────────────────────────────────

    public LanguageSystem(CognitiveTier tier, SpeciesLexicon speciesLexicon) {
        this.tier           = tier;
        this.speciesLexicon = speciesLexicon != null ? speciesLexicon : new SpeciesLexicon();
        this.personalLexicon = new SpeciesLexicon();

        // Bootstrap personal lexicon from species knowledge (birth inheritance).
        // Inherit top words with 60% fidelity so newborns start with a partial vocabulary.
        if (tier.hasLanguage()) {
            for (LexiconEntry entry : this.speciesLexicon.topEntries(tier.lexiconCapacity / 2)) {
                personalLexicon.absorb(entry, 0.60f);
            }
        }
    }

    // ── Per-tick update ───────────────────────────────────────────────────

    /**
     * Advance internal clock, decay cooldown, clear active meaning vector.
     * Must be called once per AGI tick.
     */
    public void tick() {
        currentTick++;
        if (vocaliseCooldown > 0) vocaliseCooldown--;
        fill(activeMeaning, 0f);
        // Lightweight decay: full decay done less often (called externally with proper tick)
    }

    // ── Vocalization ──────────────────────────────────────────────────────

    /**
     * Attempt to produce a vocalization for a given situation slot.
     *
     * <p>Looks for an existing word that dominantly maps to {@code slot}; if none
     * exists, invents a random utterance bounded by the tier's phoneme capacity.
     * Self-reinforces the chosen word → slot association when {@code selfReinforce} is true.
     *
     * @param slot           Situation slot index (e.g. {@link LexiconEntry#SLOT_DANGER}).
     * @param rng            Mob's own RandomSource for reproducible session behavior.
     * @param selfReinforce  Whether to immediately reinforce this word → slot link (+0.05).
     * @return The produced utterance, or {@code null} if tier has no language or cooldown active.
     */
    public Utterance vocalize(int slot, RandomSource rng, boolean selfReinforce) {
        if (!tier.hasLanguage() || vocaliseCooldown > 0) return null;

        // Try to reuse a learned word for this slot
        Utterance word = findWordForSlot(slot);
        if (word == null) {
            // Invent a new word — length bounded by tier capability
            int len = 1 + rng.nextInt(tier.maxPhonemesPerWord);
            word = Utterance.random(rng, len);
        }

        lastUtterance    = word;
        vocaliseCooldown = 40; // ~2 s at 20 TPS

        if (selfReinforce) {
            personalLexicon.observe(word, slot, 0.05f, currentTick);
        }

        return word;
    }

    // ── Hearing / receiving ───────────────────────────────────────────────

    /**
     * Process a heard utterance from another entity.
     *
     * <p>Activates the stored meaning vector (if known) → populates {@link #activeMeaning}.
     * Weakly reinforces the personal lexicon if a situational hint is provided.
     *
     * @param utterance     The phoneme sequence heard.
     * @param situationHint Slot hint from sender (-1 = no hint; INTELLIGENT+ can supply hints).
     * @param senderConf    Sender's confidence in this word (attenuates activation weight).
     */
    public void hear(Utterance utterance, int situationHint, float senderConf) {
        if (utterance == null || !tier.hasLanguage()) return;
        // FIX C6: was a hard reject — replace with confidence penalty so complex utterances
        // are partially understood (prefix matching intuition) rather than silently dropped.
        float complexityPenalty = utterance.length() > tier.maxPhonemesPerWord
                ? 0.5f / utterance.length() : 1f;
        float effectiveConf = Math.max(0f, senderConf) * complexityPenalty;

        // Activate meaning from personal or species lexicon
        LexiconEntry personal = personalLexicon.get(utterance);
        LexiconEntry species  = speciesLexicon.get(utterance);
        LexiconEntry source   = personal != null ? personal : species;

        if (source != null) {
            float weight = source.confidence * effectiveConf;
            for (int i = 0; i < LexiconEntry.SLOT_COUNT; i++) {
                activeMeaning[i] = Math.min(1f, activeMeaning[i] + source.meaning[i] * weight);
            }
        }

        // Weak reinforcement from hint (only if SOCIAL+ and hint is valid)
        if (tier.canLearn() && situationHint >= 0 && situationHint < LexiconEntry.SLOT_COUNT) {
            float delta = 0.03f * effectiveConf;
            personalLexicon.observe(utterance, situationHint, delta, currentTick);
        }

        lastUtterance = utterance;
    }

    /**
     * Strengthen the association between the last heard/produced utterance and a slot.
     * Called when the mob independently confirms the predicted situation
     * (e.g., hears DANGER word → then actually detects threat → reinforce).
     */
    public void reinforce(int slot, float strength) {
        if (lastUtterance == null || !tier.hasLanguage()) return;
        if (slot < 0 || slot >= LexiconEntry.SLOT_COUNT || strength <= 0f) return;
        personalLexicon.observe(lastUtterance, slot, strength, currentTick);
    }

    // ── Social lexicon exchange ────────────────────────────────────────────

    /**
     * Return the top N entries available for social sharing (SOCIAL+ only).
     * N is capped by {@link CognitiveTier#shareableWords}.
     */
    public List<LexiconEntry> getShareableEntries(int max) {
        if (!tier.canLearn()) return Collections.emptyList();
        return personalLexicon.topEntries(Math.min(max, tier.shareableWords));
    }

    /**
     * Receive shared lexicon entries from another entity during a social exchange.
     * Trust attenuates how strongly foreign words are absorbed.
     */
    public void receiveShared(List<LexiconEntry> entries, float trust) {
        if (!tier.canLearn() || entries == null || trust <= 0f) return;
        for (LexiconEntry entry : entries) {
            personalLexicon.absorb(entry, trust * 0.50f);
        }
    }

    // ── Generational transfer ─────────────────────────────────────────────

    /**
     * Entries with confidence ≥ {@link LexiconEntry#INHERIT_THRESHOLD} — ready for
     * absorption into the species lexicon upon this mob's death.
     */
    public List<LexiconEntry> getInheritableEntries() {
        List<LexiconEntry> list = new ArrayList<>();
        for (LexiconEntry e : personalLexicon.topEntries(personalLexicon.size())) {
            if (e.isInheritable()) list.add(e);
        }
        return list;
    }

    // ── Active meaning snapshot ───────────────────────────────────────────

    /**
     * A defensive copy of the current active meaning vector.
     * Used to populate {@link com.rayman.core.MindContext} each decision tick.
     */
    public float[] getActiveMeaning() { return activeMeaning.clone(); }

    /** Single-slot accessor; returns 0 for out-of-range indices. */
    public float activeMeaning(int slot) {
        return (slot >= 0 && slot < LexiconEntry.SLOT_COUNT) ? activeMeaning[slot] : 0f;
    }

    public CognitiveTier getTier()            { return tier; }
    public SpeciesLexicon getPersonalLexicon() { return personalLexicon; }

    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Find the word with dominant slot == {@code slot} and highest confidence.
     * Checks personal lexicon first, then species lexicon as fallback.
     */
    private Utterance findWordForSlot(int slot) {
        // Personal lexicon
        LexiconEntry best = null;
        for (LexiconEntry e : personalLexicon.topEntries(personalLexicon.size())) {
            if (e.dominantSlot() == slot && (best == null || e.confidence > best.confidence)) {
                best = e;
            }
        }
        if (best != null) return best.utterance;

        // Species fallback
        for (LexiconEntry e : speciesLexicon.topEntries(8)) {
            if (e.dominantSlot() == slot) return e.utterance;
        }
        return null;
    }
}
