package org.breakthrough.eval;

/* One instance per evaluator/worker. No allocations inside FeatureEncoding.encode(). */
public final class FeatureScratch
  {
    final int[] side = new int[64];
    final int[] rank = new int[64];
    final int[] material = new int[6];
    final int[] quiet = new int[64];
    final int[] capture = new int[64];
    final int[] quietGoal = new int[64];
    final int[] captureGoal = new int[64];
    final int[] teamQuiet = new int[2];
    final int[] teamCapture = new int[2];
    final int[] advancement = new int[2];
    final int[] maxAdvancement = new int[2];
    final int[] distance = new int[64];
    final int[] queue = new int[64];
    final long[] threats = new long[6];
    final long[] quietTargets = new long[2];
  }
