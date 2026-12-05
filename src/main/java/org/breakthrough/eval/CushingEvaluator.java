package org.breakthrough.eval;

import org.breakthrough.core.GameState;

/* Evaluation from a designated friendly perspective, defaulting to side to move.
   Threefold repetition is adjudicated by the caller's history, not this class. */
public final class CushingEvaluator
  {
    private final float[] features = new float[FeatureSpec.FEATURE_COUNT];
    private final FeatureScratch scratch = new FeatureScratch();
    private final CushingNetwork network;

    public CushingEvaluator(CushingWeights weights)
      {
        network = new CushingNetwork(weights);
      }

    public float evaluate(GameState gs)
      {
        return evaluate(gs, gs.isRedToMove());
      }

    public float evaluate(GameState gs, boolean friendlyRed)
      {
        int result = gs.isWin();
        if(result != GameState.GAME_ONGOING)
          return (result == GameState.GAME_OVER_RED_WINS) == friendlyRed ? 1.0f : -1.0f;

        FeatureEncoding.encode(gs, friendlyRed, features, scratch);
        return network.forward(features);
      }
  }
