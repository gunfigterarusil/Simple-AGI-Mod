package com.rayman.social;

/**
 * Cognitive complexity tier for a species.
 *
 * Gates: language capacity, memory depth, WorldModel resolution, trade eligibility.
 * Assigned once in MobBehaviorProfile.forMob() and never changes during the mob's life.
 *
 * Tier progression mirrors biological cognitive evolution:
 *   PRIMITIVE → reflex only (fish, squid)
 *   SIMPLE    → basic learned fear (zombie, skeleton)
 *   SOCIAL    → shared signals, rudimentary words (wolf, dolphin)
 *   INTELLIGENT → full language, teaching (fox, villager)
 *   SAPIENT   → metalinguistic awareness (BotEntity only)
 */
public enum CognitiveTier {

    //              lvl  maxPhon  lexCap  shareWds  memCap  wmRes  canTrade
    PRIMITIVE   (1,  0,      0,       0,     20,    32,   false),
    SIMPLE      (2,  1,     12,       0,     40,    16,   false),
    SOCIAL      (3,  2,     24,       4,     60,     8,   true),
    INTELLIGENT (4,  3,     48,       8,     80,     6,   true),
    SAPIENT     (5,  3,     96,      16,    200,     4,   true);

    /** Tier level 1–5. */
    public final int level;
    /** Max phonemes in one word. 0 = no language. */
    public final int maxPhonemesPerWord;
    /** Max distinct words in the personal lexicon. */
    public final int lexiconCapacity;
    /** Max words shared per social exchange. */
    public final int shareableWords;
    /** Max episodic memory events. */
    public final int memoryCapacity;
    /** WorldModel grid cell size in blocks. Smaller = finer spatial memory. */
    public final int worldModelResolution;
    /** Whether this tier can initiate or accept resource trades. */
    public final boolean canInitiateTrade;

    CognitiveTier(int level, int maxPhonemesPerWord, int lexiconCapacity,
                  int shareableWords, int memoryCapacity,
                  int worldModelResolution, boolean canInitiateTrade) {
        this.level                = level;
        this.maxPhonemesPerWord   = maxPhonemesPerWord;
        this.lexiconCapacity      = lexiconCapacity;
        this.shareableWords       = shareableWords;
        this.memoryCapacity       = memoryCapacity;
        this.worldModelResolution = worldModelResolution;
        this.canInitiateTrade     = canInitiateTrade;
    }

    /** True if this tier can produce or comprehend any language at all. */
    public boolean hasLanguage() { return maxPhonemesPerWord > 0; }

    /** True if this tier can supply semantic hints during lexicon exchange (teaching). */
    public boolean canTeach()    { return level >= INTELLIGENT.level; }

    /** True if this tier can receive and integrate shared lexicon entries. */
    public boolean canLearn()    { return level >= SOCIAL.level; }
}
