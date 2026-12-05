package org.breakthrough.eval;

/* Allocation-free, single-position inference. One instance per evaluation worker.
   Cross-correlation (PyTorch Conv2d), stride 1, zero padding 1, CHW. */
public final class CushingNetwork
  {
    private final CushingWeights weights;
    private final float[] conv1 = new float[CushingSpec.CONV1_CHANNELS * FeatureSpec.AREA];
    private final float[] conv2 = new float[CushingSpec.CONV2_CHANNELS * FeatureSpec.AREA];
    private final float[] joined = new float[CushingSpec.DENSE1_INPUTS];
    private final float[] hidden1 = new float[CushingSpec.DENSE1_UNITS];
    private final float[] hidden2 = new float[CushingSpec.DENSE2_UNITS];

    public CushingNetwork(CushingWeights weights)
      {
        if(weights == null)
          throw new IllegalArgumentException("Cushing weights required");

        this.weights = weights;
      }

    public float forwardLogit(float[] input)
      {
        if(input == null || input.length != CushingSpec.INPUT_FLOATS)
          throw new IllegalArgumentException("Incorrect Cushing input length");

        convolve(input, FeatureSpec.PLANES, conv1, CushingSpec.CONV1_CHANNELS, weights.weight[0], weights.bias[0]);
        convolve(conv1, CushingSpec.CONV1_CHANNELS, conv2, CushingSpec.CONV2_CHANNELS, weights.weight[1], weights.bias[1]);
        convolve(conv2, CushingSpec.CONV2_CHANNELS, joined, CushingSpec.CONV3_CHANNELS, weights.weight[2], weights.bias[2]);
        System.arraycopy(input, FeatureSpec.SPATIAL_COUNT, joined, CushingSpec.CONV3_CHANNELS * FeatureSpec.AREA, FeatureSpec.GLOBAL_COUNT);
        dense(joined, hidden1, weights.weight[3], weights.bias[3]);
        dense(hidden1, hidden2, weights.weight[4], weights.bias[4]);

        float sum = weights.bias[5][0];
        for(int i = 0; i < hidden2.length; i++)
          sum += hidden2[i] * weights.weight[5][i];
        return sum;
      }

    public float forward(float[] input)
      {
        return (float)Math.tanh(forwardLogit(input));
      }

    /* Accumulate contiguous rows, avoiding padded samples and per-sample boundary checks. */
    private static void convolve(float[] input, int inChannels, float[] output, int outChannels, float[] weight, float[] bias)
      {
        int oc, ic, kr, kc, row, col, outBase, inBase, wBase, dst, src;
        float w;

        for(oc = 0; oc < outChannels; oc++)
          {
            outBase = oc * 64;
            for(int sq = 0; sq < 64; sq++)
              output[outBase + sq] = bias[oc];

            for(ic = 0; ic < inChannels; ic++)
              {
                inBase = ic * 64;
                wBase = (oc * inChannels + ic) * 9;
                for(kr = 0; kr < 3; kr++)
                  {
                    for(kc = 0; kc < 3; kc++)
                      {
                        w = weight[wBase + kr * 3 + kc];
                        for(row = kr == 0 ? 1 : 0; row < (kr == 2 ? 7 : 8); row++)
                          {
                            dst = outBase + row * 8;
                            src = inBase + (row + kr - 1) * 8 + kc - 1;
                            for(col = kc == 0 ? 1 : 0; col < (kc == 2 ? 7 : 8); col++)
                              output[dst + col] += input[src + col] * w;
                          }
                      }
                  }
              }

            for(int sq = 0; sq < 64; sq++)
              output[outBase + sq] = relu(output[outBase + sq]);
          }
      }

    private static void dense(float[] input, float[] output, float[] weight, float[] bias)
      {
        for(int o = 0; o < output.length; o++)
          {
            float sum = bias[o];
            int base = o * input.length;
            for(int i = 0; i < input.length; i++)
              sum += input[i] * weight[base + i];

            output[o] = relu(sum);
          }
      }

    private static float relu(float value)
      {
        return Math.max(0.0f, value);
      }
  }
