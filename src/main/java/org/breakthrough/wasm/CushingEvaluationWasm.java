package org.breakthrough.wasm;

import org.breakthrough.eval.CushingSpec;
import org.breakthrough.eval.CushingEvaluator;
import org.breakthrough.eval.CushingWeights;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.breakthrough.core.GameEncoding;
import org.breakthrough.core.GameState;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSBuffer;
import org.teavm.jso.JSBufferType;
import org.teavm.jso.JSExport;

/* Separate hypothetical search state, never the visible game state. */
public final class CushingEvaluationWasm
  {
    private static final ByteBuffer INPUT_STATE = ByteBuffer.allocateDirect(GameState._GAMESTATE_BYTE_SIZE);
    private static final ByteBuffer PACKED_WEIGHTS = ByteBuffer.allocateDirect(CushingSpec.PARAMETER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
    private static final byte[] STATE_BYTES = new byte[GameState._GAMESTATE_BYTE_SIZE];
    private static final GameState STATE = new GameState();
    private static CushingEvaluator evaluator;

    private CushingEvaluationWasm() {}
    public static void main(String[] args) {}

    @JSExport
    public static void bindBuffers()
      {
        installBuffers(INPUT_STATE, PACKED_WEIGHTS);
      }

    @JSExport
    public static void commitWeights()
      {
        PACKED_WEIGHTS.clear();
        evaluator = new CushingEvaluator(CushingWeights.loadPacked(PACKED_WEIGHTS.asFloatBuffer()));
      }

    @JSExport
    public static float evaluate()
      {
        if(evaluator == null)
          throw new IllegalStateException("Cushing weights not committed");
        INPUT_STATE.position(0);
        INPUT_STATE.get(STATE_BYTES);
        INPUT_STATE.position(0);
        GameEncoding.decodeState(STATE_BYTES, STATE);
        return evaluator.evaluate(STATE);
      }

    @JSBody(params = {"state", "weights"}, script = "globalThis.breakthroughInstallCushingBuffers(state, weights);")
    private static native void installBuffers(@JSBuffer(JSBufferType.UINT8) Buffer state,
                                              @JSBuffer(JSBufferType.UINT8) Buffer weights);
  }
