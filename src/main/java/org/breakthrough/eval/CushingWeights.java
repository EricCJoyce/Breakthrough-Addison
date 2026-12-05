package org.breakthrough.eval;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/* Instance-owned parameters, in PyTorch weight/bias order for each layer.
   A failed load cannot modify the active checkpoint. */
public final class CushingWeights
  {
    final float[][] weight = new float[6][];
    final float[][] bias = new float[6][];

    private CushingWeights(FloatBuffer source)
      {
        if(source == null || source.remaining() != CushingSpec.PARAMETER_FLOATS)
          throw new IllegalArgumentException("Expected " + CushingSpec.PARAMETER_FLOATS + " packed floats");

        FloatBuffer input = source.duplicate();
        for(int i = 0; i < 6; i++)
          {
            weight[i] = new float[CushingSpec.WEIGHT_COUNTS[i]];
            bias[i] = new float[CushingSpec.BIAS_COUNTS[i]];
            input.get(weight[i]);
            input.get(bias[i]);
            requireFinite(weight[i]);
            requireFinite(bias[i]);
          }
      }

    public static CushingWeights loadPacked(FloatBuffer source)
      {
        return new CushingWeights(source);
      }

    public static CushingWeights loadBytes(byte[] source)
      {
        if(source == null || source.length != CushingSpec.PARAMETER_BYTES)
          throw new IllegalArgumentException("Incorrect Cushing weight byte count");

        return loadPacked(ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer());
      }

    private static void requireFinite(float[] values)
      {
        for(float value : values)
          {
            if(!Float.isFinite(value))
              throw new IllegalArgumentException("Non-finite Cushing parameter");
          }
      }
  }
