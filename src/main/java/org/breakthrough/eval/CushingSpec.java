package org.breakthrough.eval;

/* Canonical Cushing v1 architecture. Spatial tensors are CHW; weights are OIHW. */
public final class CushingSpec
  {
    public static final String VERSION = "cushing-value-network-v1";
    public static final int INPUT_FLOATS = FeatureSpec.FEATURE_COUNT;
    public static final int CONV1_CHANNELS = 32, CONV2_CHANNELS = 32, CONV3_CHANNELS = 16;
    public static final int DENSE1_INPUTS = CONV3_CHANNELS * FeatureSpec.AREA + FeatureSpec.GLOBAL_COUNT;
    public static final int DENSE1_UNITS = 64, DENSE2_UNITS = 32;
    public static final int[] WEIGHT_COUNTS = { CONV1_CHANNELS * FeatureSpec.PLANES * 9,
                                                CONV2_CHANNELS * CONV1_CHANNELS * 9,
                                                CONV3_CHANNELS * CONV2_CHANNELS * 9,
                                                DENSE1_UNITS * DENSE1_INPUTS,
                                                DENSE2_UNITS * DENSE1_UNITS, DENSE2_UNITS };
    public static final int[] BIAS_COUNTS = { CONV1_CHANNELS, CONV2_CHANNELS, CONV3_CHANNELS, DENSE1_UNITS, DENSE2_UNITS, 1 };
    public static final int PARAMETER_FLOATS = 93713;
    public static final int PARAMETER_BYTES = PARAMETER_FLOATS * Float.BYTES;

    private CushingSpec() {}
  }
