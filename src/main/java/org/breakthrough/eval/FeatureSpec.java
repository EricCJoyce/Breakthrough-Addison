package org.breakthrough.eval;

/* Cushing v1: channel-first spatial features, followed by global scalars.
   All indices are part of the training/inference ABI. */
public final class FeatureSpec
  {
    public static final String VERSION = "cushing-v1";
    public static final int WIDTH = 8, HEIGHT = 8, AREA = 64;
    public static final int PLANES = 34, GLOBAL_COUNT = 36;
    public static final int SPATIAL_COUNT = PLANES * AREA;
    public static final int FEATURE_COUNT = SPATIAL_COUNT + GLOBAL_COUNT;

    public static final int FRIENDLY_COMMANDER = 0, FRIENDLY_GENERAL = 1, FRIENDLY_MAJOR = 2;
    public static final int OPPONENT_COMMANDER = 3, OPPONENT_GENERAL = 4, OPPONENT_MAJOR = 5;
    public static final int CAPTURE_SOURCE = 6, VULNERABLE = 8, LEGAL_QUIET_TARGET = 10;
    public static final int LEGAL_GOAL_SOURCE = 12, PLAY_PHASE = 14, FRIENDLY_TO_MOVE = 15;
    public static final int STRUCTURAL_SOURCE = 16, LEGAL_SOURCE = 18, IMMUNE = 20;
                                                                    //  22..24: friendly coverage against enemy C, G, M;
                                                                    //  25..27: opposing coverage against friendly C, G, M.
    public static final int THREAT = 22;
    public static final int PATH = 28, SAFE_PATH = 30, SUPPRESSED_GOAL_SOURCE = 32;
                                                                    //  In paired families, friendly = base, opposing = base+1.
                                                                    //  In rank triples, C, G, M.
    public static final int MATERIAL = 0, STOCK = 6, CAPTURE_COUNT = 12, LEGAL_QUIET_COUNT = 14;
    public static final int MAX_ADVANCE = 16, MEAN_ADVANCE = 18, STRUCTURAL_QUIET_COUNT = 20;
    public static final int STRUCTURAL_MOBILE_COUNT = 22, LEGAL_MOBILE_COUNT = 24, LEVERAGE = 26;
    public static final int IMMUNE_COUNT = 28, BEST_PATH = 30, BEST_SAFE_PATH = 32, SUPPRESSED_GOAL_COUNT = 34;

    private FeatureSpec() {}
  }
