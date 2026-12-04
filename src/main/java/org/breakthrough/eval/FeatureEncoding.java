package org.breakthrough.eval;

import java.util.Arrays;
import org.breakthrough.core.GameState;
import static org.breakthrough.eval.FeatureSpec.*;

public final class FeatureEncoding
  {
    private static final int[] STOCK_LIMIT = {GameState._STOCK_COMMANDER, GameState._STOCK_GENERAL, GameState._STOCK_MAJOR};
    private static final int[][] NEIGHBORS = buildNeighbors();

    private FeatureEncoding() {}

    private static int[][] buildNeighbors()
      {
        int[][] result = new int[AREA][];

        for(int i = 0; i < AREA; i++)
          {
            int[] temp = new int[8];
            int n = 0;
            for(int dr = -1; dr <= 1; dr++)
              {
                for(int dc = -1; dc <= 1; dc++)
                  {
                    int r = i / 8 + dr, c = i % 8 + dc;
                    if((dr != 0 || dc != 0) && r >= 0 && r < 8 && c >= 0 && c < 8)
                      temp[n++] = 8 * r + c;
                  }
              }
            result[i] = Arrays.copyOf(temp, n);
          }

        return result;
      }

    /* Default perspective is side to move. Explicit perspective is useful for TDLeaf. */
    public static void encode(GameState gs, float[] out, FeatureScratch scratch)
      {
        if(gs == null)
          throw new IllegalArgumentException("GameState cannot be null");

        encode(gs, gs.isRedToMove(), out, scratch);
      }

    /* Friendly always advances towards row 7. Blue is reflected in rank only.
       Both armies' play features are counterfactual: as if that army were on move.
       Terminal results are handled by search, not the learned evaluator. */
    public static void encode(GameState gs, boolean friendlyRed, float[] out, FeatureScratch s)
      {
        if(gs == null || s == null || out == null || out.length != FEATURE_COUNT)
          throw new IllegalArgumentException("Cushing requires a state, scratch and exactly " + FEATURE_COUNT + " floats");

        Arrays.fill(out, 0.0f);
        Arrays.fill(s.material, 0);
        Arrays.fill(s.advancement, 0);
        Arrays.fill(s.maxAdvancement, 0);
        Arrays.fill(s.teamQuiet, 0);
        Arrays.fill(s.teamCapture, 0);
        Arrays.fill(s.quiet, 0);
        Arrays.fill(s.capture, 0);
        Arrays.fill(s.quietGoal, 0);
        Arrays.fill(s.captureGoal, 0);
        Arrays.fill(s.threats, 0L);
        Arrays.fill(s.quietTargets, 0L);

        boolean play = gs.isPlayPhase();
        if(play)
          Arrays.fill(out, PLAY_PHASE * AREA, (PLAY_PHASE + 1) * AREA, 1.0f);

        if(gs.isRedToMove() == friendlyRed)
          Arrays.fill(out, FRIENDLY_TO_MOVE * AREA, (FRIENDLY_TO_MOVE + 1) * AREA, 1.0f);
                                                                    //  Read once into perspective-relative coordinates.
        for(int i = 0; i < AREA; i++)
          {
            int p = gs.pieceAt(friendlyRed ? i : i ^ 56);
            if(p == GameState._EMPTY)
              {
                s.side[i] = -1;
                s.rank[i] = -1;
                continue;
              }
            int side = ((p <= GameState._RED_MAJOR) == friendlyRed) ? 0 : 1;
            int rank = (p - 1) % 3;
            s.side[i] = side;
            s.rank[i] = rank;

            int k = 3 * side + rank;
            s.material[k]++;
            out[k * AREA + i] = 1.0f;

            int advance = side == 0 ? i / 8 : 7 - i / 8;
            s.advancement[side] += advance;
            s.maxAdvancement[side] = Math.max(s.maxAdvancement[side], advance);
          }

        for(int side = 0; side < 2; side++)
          {
            int total = 0;
            for(int rank = 0; rank < 3; rank++)
              {
                int k = side * 3 + rank;
                int count = s.material[k];

                total += count;
                out[SPATIAL_COUNT + MATERIAL + k] = count / (float)STOCK_LIMIT[rank];
                if(!play)
                  out[SPATIAL_COUNT + STOCK + k] = (STOCK_LIMIT[rank] - count) / (float)STOCK_LIMIT[rank];
              }
            if(total > 0)
              {
                global(out, MAX_ADVANCE, side, s.maxAdvancement[side] / 7.0f);
                global(out, MEAN_ADVANCE, side, s.advancement[side] / (7.0f * total));
              }
          }

        if(!play)
          return;
                                                                    //  Structural moves and rank-specific threat coverage, independent of turn.
                                                                    //  Coverage means a hypothetical enemy of the vulnerable rank on that square
                                                                    //  could be captured by an adjacent attacker, not that a move is legal now.
        for(int i = 0; i < AREA; i++)
          {
            int side = s.side[i];
            if(side < 0)
              continue;

            int targetRank = (s.rank[i] + 1) % 3;
            int goal = side == 0 ? 7 : 0;
            for(int j : NEIGHBORS[i])
              {
                s.threats[3 * side + targetRank] |= 1L << j;
                if(s.side[j] < 0)
                  {
                    s.quiet[i]++;
                    s.quietTargets[side] |= 1L << j;
                    if(j / 8 == goal)
                      s.quietGoal[i]++;
                  }
                else if(s.side[j] != side && s.rank[j] == targetRank)
                  {
                    s.capture[i]++;
                    mark(out, VULNERABLE, 1 - side, j);
                    if(j / 8 == goal)
                      s.captureGoal[i]++;
                  }
              }
            s.teamQuiet[side] += s.quiet[i];
            s.teamCapture[side] += s.capture[i];
          }

        for(int side = 0; side < 2; side++)
          {
            boolean forced = s.teamCapture[side] > 0;
            int structural = s.teamQuiet[side] + s.teamCapture[side];
            int legal = forced ? s.teamCapture[side] : s.teamQuiet[side];

            global(out, CAPTURE_COUNT, side, s.teamCapture[side] / 128.0f);
            global(out, LEGAL_QUIET_COUNT, side, (forced ? 0 : s.teamQuiet[side]) / 128.0f);
            global(out, STRUCTURAL_QUIET_COUNT, side, s.teamQuiet[side] / 128.0f);
            global(out, LEVERAGE, side, structural == 0 ? 0.0f : (structural - legal) / (float)structural);

            if(!forced)
              writeBits(out, LEGAL_QUIET_TARGET + side, s.quietTargets[side]);

            for(int rank = 0; rank < 3; rank++)
              writeBits(out, THREAT + 3 * side + rank, s.threats[3 * side + rank]);
          }

        for(int i = 0; i < AREA; i++)
          {
            int side = s.side[i];
            if(side < 0)
              continue;

            boolean forced = s.teamCapture[side] > 0;
            if(s.capture[i] > 0)
              mark(out, CAPTURE_SOURCE, side, i);

            if(s.capture[i] + s.quiet[i] > 0)
              {
                mark(out, STRUCTURAL_SOURCE, side, i);
                increment(out, STRUCTURAL_MOBILE_COUNT, side);
              }

            if((forced ? s.capture[i] : s.quiet[i]) > 0)
              {
                mark(out, LEGAL_SOURCE, side, i);
                increment(out, LEGAL_MOBILE_COUNT, side);
              }

            if((forced ? s.captureGoal[i] : s.quietGoal[i]) > 0)
              mark(out, LEGAL_GOAL_SOURCE, side, i);

            if(forced && s.quietGoal[i] > 0)
              {
                mark(out, SUPPRESSED_GOAL_SOURCE, side, i);
                increment(out, SUPPRESSED_GOAL_COUNT, side);
              }

            if(s.material[3 * (1 - side) + (s.rank[i] + 2) % 3] == 0)
              {
                mark(out, IMMUNE, side, i);
                increment(out, IMMUNE_COUNT, side);
              }
          }
                                                                    //  Two ordinary BFS traversals and at most six rank-aware traversals.
                                                                    //  Static empty-square routes only; no captures or moving blockers assumed.
                                                                    //  Threat-aware routes avoid squares covered by the enemy rank that beats us.
        for(int side = 0; side < 2; side++)
          {
            paths(out, s, side, -1, 0L, PATH, BEST_PATH);

            for(int rank = 0; rank < 3; rank++)
              {
                if(s.material[3 * side + rank] > 0)
                  paths(out, s, side, rank, s.threats[3 * (1 - side) + rank], SAFE_PATH, BEST_SAFE_PATH);
              }
          }
      }

    private static void paths(float[] out, FeatureScratch s, int side, int rank, long forbidden, int plane, int best)
      {
        Arrays.fill(s.distance, -1);
        int head = 0, tail = 0;
        int goal = side == 0 ? 56 : 0;

        for(int i = goal; i < goal + 8; i++)
          {
            if(s.side[i] < 0 && (forbidden & (1L << i)) == 0L)
              {
                s.distance[i] = 0;
                s.queue[tail++] = i;
              }
          }

        while(head < tail)
          {
            int i = s.queue[head++];
            for(int j : NEIGHBORS[i])
              if(s.distance[j] < 0 && s.side[j] < 0 && (forbidden & (1L << j)) == 0L)
                {
                  s.distance[j] = s.distance[i] + 1;
                  s.queue[tail++] = j;
                }
          }

        for(int i = 0; i < AREA; i++)
          {
            if(s.side[i] != side || (rank >= 0 && s.rank[i] != rank))
              continue;

            int d = i / 8 == goal / 8 ? 0 : AREA;
            for(int j : NEIGHBORS[i])
              {
                if(s.distance[j] >= 0)
                  d = Math.min(d, s.distance[j] + 1);
              }

            float proximity = d == AREA ? 0.0f : 1.0f / (1.0f + d);
            out[(plane + side) * AREA + i] = proximity;

            int k = SPATIAL_COUNT + best + side;
            out[k] = Math.max(out[k], proximity);
          }
      }

    private static void mark(float[] out, int plane, int side, int i)
      {
        out[(plane + side) * AREA + i] = 1.0f;
      }

    private static void writeBits(float[] out, int plane, long bits)
      {
        while(bits != 0L)
          {
            int i = Long.numberOfTrailingZeros(bits);
            out[plane * AREA + i] = 1.0f;
            bits &= bits - 1;
          }
      }

    private static void global(float[] out, int base, int side, float value)
      {
        out[SPATIAL_COUNT + base + side] = value;
      }

    private static void increment(float[] out, int base, int side)
      {
        out[SPATIAL_COUNT + base + side] += 1.0f / 16.0f;
      }
  }
