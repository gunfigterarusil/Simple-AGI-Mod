package com.rayman.language;

/**
 * <b>OntologicalRoot</b> – the shared semantic substrate underlying ALL languages.
 *
 * <p>These 256 integer constants represent the abstract conceptual primitives
 * that a neural layer reasons over <b>before</b> any surface language
 * (Ukrainian, English, Japanese, …) is chosen.  In other words, bots do
 * <i>ontological thinking</i> in this space and then <i>render</i> the
 * selected concept via a language-specific vocabulary layer such as
 * {@link UkrainianVocabulary}.</p>
 *
 * <p>The space is deliberately flat (plain {@code int} constants) so that
 * it compiles to zero-overhead literals in the Java classfile and can be
 * trivially mapped to arrays, NN input vectors, or compact enum ordinals.</p>
 *
 * <h3>Layout</h3>
 * <table>
 *   <tr><th>Range</th><th>Domain</th></tr>
 *   <tr><td>0  – 15</td><td>Core Entity</td></tr>
 *   <tr><td>16 – 31</td><td>Agent &amp; Self</td></tr>
 *   <tr><td>32 – 47</td><td>Location &amp; Space</td></tr>
 *   <tr><td>48 – 63</td><td>Time &amp; Event</td></tr>
 *   <tr><td>64 – 79</td><td>Action / Intention</td></tr>
 *   <tr><td>80 – 95</td><td>Perception / Sensation</td></tr>
 *   <tr><td>96 – 111</td><td>Emotion / Affect</td></tr>
 *   <tr><td>112 – 127</td><td>Valence (Good/Bad)</td></tr>
 *   <tr><td>128 – 143</td><td>Social / Communication</td></tr>
 *   <tr><td>144 – 159</td><td>Trade / Economy</td></tr>
 *   <tr><td>160 – 175</td><td>Tools / Craft</td></tr>
 *   <tr><td>176 – 191</td><td>Material / Resource</td></tr>
 *   <tr><td>192 – 207</td><td>Biome / Environment</td></tr>
 *   <tr><td>208 – 223</td><td>Threat / Combat</td></tr>
 *   <tr><td>224 – 239</td><td>Mystery / Unknown</td></tr>
 *   <tr><td>240 – 255</td><td>Meta / Placeholder</td></tr>
 * </table>
 */
public final class OntologicalRoot {

    private OntologicalRoot() { /* no instances */ }

    // ═══════════════════════════════════════════════════════════════
    //  0 – 15   Core Entity
    // ═══════════════════════════════════════════════════════════════
    public static final int ENTITY            = 0;
    public static final int OBJECT           = 1;
    public static final int THING            = 2;
    public static final int ITEM             = 3;
    public static final int ARTIFACT         = 4;
    public static final int BEING            = 5;
    public static final int CREATURE         = 6;
    public static final int LIVING           = 7;
    public static final int DEAD             = 8;
    public static final int INANIMATE        = 9;
    public static final int CONTAINER        = 10;
    public static final int PART             = 11;
    public static final int WHOLE            = 12;
    public static final int GROUP            = 13;
    public static final int SET              = 14;
    public static final int COLLECTION       = 15;

    // ═══════════════════════════════════════════════════════════════
    //  16 – 31  Agent & Self
    // ═══════════════════════════════════════════════════════════════
    public static final int AGENT            = 16;
    public static final int SELF             = 17;
    public static final int OTHER            = 18;
    public static final int ALLY            = 19;
    public static final int ENEMY           = 20;
    public static final int NEUTRAL         = 21;
    public static final int FRIEND           = 22;
    public static final int RIVAL            = 23;
    public static final int LEADER           = 24;
    public static final int FOLLOWER         = 25;
    public static final int STRANGER         = 26;
    public static final int FAMILIAR         = 27;
    public static final int MASTER           = 28;
    public static final int SERVANT          = 29;
    public static final int TRADER           = 30;
    public static final int WANDERER         = 31;

    // ═══════════════════════════════════════════════════════════════
    //  32 – 47  Location & Space
    // ═══════════════════════════════════════════════════════════════
    public static final int LOCATION         = 32;
    public static final int PLACE            = 33;
    public static final int POSITION         = 34;
    public static final int DIRECTION        = 35;
    public static final int PATH             = 36;
    public static final int DISTANCE         = 37;
    public static final int PROXIMITY        = 38;
    public static final int INSIDE           = 39;
    public static final int OUTSIDE          = 40;
    public static final int ABOVE            = 41;
    public static final int BELOW            = 42;
    public static final int NEAR             = 43;
    public static final int FAR              = 44;
    public static final int CENTER           = 45;
    public static final int EDGE             = 46;
    public static final int CORNER           = 47;

    // ═══════════════════════════════════════════════════════════════
    //  48 – 63  Time & Event
    // ═══════════════════════════════════════════════════════════════
    public static final int TIME             = 48;
    public static final int MOMENT           = 49;
    public static final int NOW              = 50;
    public static final int BEFORE           = 51;
    public static final int AFTER            = 52;
    public static final int DURING           = 53;
    public static final int SOON             = 54;
    public static final int LATER            = 55;
    public static final int FOREVER          = 56;
    public static final int NEVER            = 57;
    public static final int EVENT            = 58;
    public static final int ACTION           = 59;
    public static final int CHANGE           = 60;
    public static final int BEGIN            = 61;
    public static final int END              = 62;
    public static final int REPEAT           = 63;

    // ═══════════════════════════════════════════════════════════════
    //  64 – 79  Intention / Plan
    // ═══════════════════════════════════════════════════════════════
    public static final int INTENTION        = 64;
    public static final int PLAN             = 65;
    public static final int GOAL             = 66;
    public static final int DESIRE           = 67;
    public static final int WANT             = 68;
    public static final int NEED             = 69;
    public static final int TRY              = 70;
    public static final int ATTEMPT          = 71;
    public static final int FAIL             = 72;
    public static final int SUCCEED          = 73;
    public static final int STOP             = 74;
    public static final int CONTINUE         = 75;
    public static final int CREATE           = 76;
    public static final int DESTROY          = 77;
    public static final int MODIFY           = 78;
    public static final int USE              = 79;

    // ═══════════════════════════════════════════════════════════════
    //  80 – 95  Perception / Sensation
    // ═══════════════════════════════════════════════════════════════
    public static final int PERCEPTION       = 80;
    public static final int SIGHT            = 81;
    public static final int SOUND            = 82;
    public static final int TOUCH            = 83;
    public static final int SMELL            = 84;
    public static final int TASTE            = 85;
    public static final int AURA             = 86;
    public static final int LIGHT            = 87;
    public static final int DARK             = 88;
    public static final int COLOR            = 89;
    public static final int TEXTURE          = 90;
    public static final int SHAPE            = 91;
    public static final int SIZE             = 92;
    public static final int QUALITY          = 93;
    public static final int INTENSITY        = 94;
    public static final int CLARITY          = 95;

    // ═══════════════════════════════════════════════════════════════
    //  96 – 111  Emotion / Affect
    // ═══════════════════════════════════════════════════════════════
    public static final int EMOTION          = 96;
    public static final int FEAR             = 97;
    public static final int ANGER            = 98;
    public static final int JOY              = 99;
    public static final int SADNESS          = 100;
    public static final int SURPRISE         = 101;
    public static final int DISGUST          = 102;
    public static final int TRUST            = 103;
    public static final int ANTICIPATION     = 104;
    public static final int HOPE             = 105;
    public static final int DESPAIR          = 106;
    public static final int BOREDOM          = 107;
    public static final int CURIOSITY        = 108;
    public static final int PAIN             = 109;
    public static final int RELIEF           = 110;
    public static final int LOVE             = 111;

    // ═══════════════════════════════════════════════════════════════
    //  112 – 127  Valence (Good / Bad / Neutral)
    // ═══════════════════════════════════════════════════════════════
    public static final int VALENCE          = 112;
    public static final int GOOD             = 113;
    public static final int BAD              = 114;
    public static final int NEUTRAL_VALENCE  = 115;
    public static final int BETTER           = 116;
    public static final int WORSE            = 117;
    public static final int BEST             = 118;
    public static final int WORST            = 119;
    public static final int ENOUGH           = 120;
    public static final int LACK             = 121;
    public static final int EXCESS           = 122;
    public static final int PERFECT          = 123;
    public static final int BROKEN           = 124;
    public static final int PURE             = 125;
    public static final int CORRUPT          = 126;
    public static final int HEALTHY          = 127;

    // ═══════════════════════════════════════════════════════════════
    //  128 – 143  Social / Communication
    // ═══════════════════════════════════════════════════════════════
    public static final int SOCIAL           = 128;
    public static final int SPEECH           = 129;
    public static final int MESSAGE          = 130;
    public static final int NAME             = 131;
    public static final int PROMISE          = 132;
    public static final int LIE              = 133;
    public static final int TRUTH            = 134;
    public static final int QUESTION         = 135;
    public static final int ANSWER           = 136;
    public static final int GREET            = 137;
    public static final int FAREWELL         = 138;
    public static final int THANKS           = 139;
    public static final int SORRY            = 140;
    public static final int PLEASE           = 141;
    public static final int COMMAND          = 142;
    public static final int REQUEST          = 143;

    // ═══════════════════════════════════════════════════════════════
    //  144 – 159  Trade / Economy
    // ═══════════════════════════════════════════════════════════════
    public static final int TRADE            = 144;
    public static final int BARTER           = 145;
    public static final int GOLD             = 146;
    public static final int CURRENCY         = 147;
    public static final int PRICE            = 148;
    public static final int COST             = 149;
    public static final int VALUE            = 150;
    public static final int PROFIT           = 151;
    public static final int LOSS             = 152;
    public static final int DEBT             = 153;
    public static final int OWNERSHIP        = 154;
    public static final int THEFT            = 155;
    public static final int GIVE             = 156;
    public static final int TAKE             = 157;
    public static final int SELL             = 158;
    public static final int BUY              = 159;

    // ═══════════════════════════════════════════════════════════════
    //  160 – 175  Tools / Craft
    // ═══════════════════════════════════════════════════════════════
    public static final int TOOL             = 160;
    public static final int WEAPON           = 161;
    public static final int ARMOR            = 162;
    public static final int INSTRUMENT       = 163;
    public static final int MACHINE          = 164;
    public static final int CONSTRUCT        = 165;
    public static final int REPAIR           = 166;
    public static final int CRAFT            = 167;
    public static final int FORGE            = 168;
    public static final int SHARP            = 169;
    public static final int BLUNT            = 170;
    public static final int FAST             = 171;
    public static final int SLOW             = 172;
    public static final int CAREFUL          = 173;
    public static final int RECKLESS         = 174;
    public static final int SECRET           = 175;

    // ═══════════════════════════════════════════════════════════════
    //  176 – 191  Material / Resource
    // ═══════════════════════════════════════════════════════════════
    public static final int MATERIAL         = 176;
    public static final int WOOD             = 177;
    public static final int STONE            = 178;
    public static final int METAL            = 179;
    public static final int ORE              = 180;
    public static final int WATER            = 181;
    public static final int FIRE             = 182;
    public static final int EARTH            = 183;
    public static final int AIR              = 184;
    public static final int CLAY             = 185;
    public static final int SAND             = 186;
    public static final int GLASS            = 187;
    public static final int COAL             = 188;
    public static final int OIL              = 189;
    public static final int DIAMOND          = 190;
    public static final int CROP             = 191;

    // ═══════════════════════════════════════════════════════════════
    //  192 – 207  Biome / Environment
    // ═══════════════════════════════════════════════════════════════
    public static final int ENVIRONMENT      = 192;
    public static final int BIOME            = 193;
    public static final int FOREST           = 194;
    public static final int CAVE             = 195;
    public static final int MOUNTAIN         = 196;
    public static final int RIVER            = 197;
    public static final int OCEAN            = 198;
    public static final int DESERT           = 199;
    public static final int SWAMP            = 200;
    public static final int PLAINS           = 201;
    public static final int TUNDRA           = 202;
    public static final int JUNGLE           = 203;
    public static final int VOLCANO          = 204;
    public static final int DUNGEON          = 205;
    public static final int SKY              = 206;
    public static final int VOID             = 207;

    // ═══════════════════════════════════════════════════════════════
    //  208 – 223  Threat / Combat
    // ═══════════════════════════════════════════════════════════════
    public static final int THREAT           = 208;
    public static final int COMBAT           = 209;
    public static final int HARM             = 210;
    public static final int DAMAGE           = 211;
    public static final int BLEED            = 212;
    public static final int POISON           = 213;
    public static final int DROWN            = 214;
    public static final int BURN             = 215;
    public static final int FREEZE           = 216;
    public static final int CRUSH            = 217;
    public static final int STAB             = 218;
    public static final int SHOOT            = 219;
    public static final int TRAP             = 220;
    public static final int AMBUSH           = 221;
    public static final int DEFEND           = 222;
    public static final int FLEE             = 223;

    // ═══════════════════════════════════════════════════════════════
    //  224 – 239  Mystery / Unknown
    // ═══════════════════════════════════════════════════════════════
    public static final int MYSTERY          = 224;
    public static final int UNKNOWN          = 225;
    public static final int HIDDEN           = 226;
    public static final int REVEALED         = 227;
    public static final int RUMOR            = 228;
    public static final int LEGEND           = 229;
    public static final int MAGIC            = 230;
    public static final int CURSE            = 231;
    public static final int RITUAL           = 232;
    public static final int PROPHECY         = 233;
    public static final int DREAM            = 234;
    public static final int NIGHTMARE        = 235;
    public static final int ILLUSION         = 236;
    public static final int REAL             = 237;
    public static final int FAKE             = 238;
    public static final int PARADOX          = 239;

    // ═══════════════════════════════════════════════════════════════
    //  240 – 255  Meta / Placeholder
    // ═══════════════════════════════════════════════════════════════
    public static final int META             = 240;
    public static final int NULL             = 241;
    public static final int SELF_REF         = 242;
    public static final int OTHER_REF        = 243;
    public static final int PREVIOUS         = 244;
    public static final int NEXT             = 245;
    public static final int ALL              = 246;
    public static final int SOME             = 247;
    public static final int NONE             = 248;
    public static final int ALWAYS           = 249;
    public static final int SOMETIMES        = 250;
    public static final int MAYBE            = 251;
    public static final int PROBABLE         = 252;
    public static final int CERTAIN          = 253;
    public static final int RESERVED_254     = 254;
    public static final int RESERVED_255     = 255;

}
