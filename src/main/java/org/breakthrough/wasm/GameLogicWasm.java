package org.breakthrough.wasm;

import java.nio.Buffer;
import java.nio.ByteBuffer;

import org.breakthrough.core.GameEncoding;
import org.breakthrough.core.GameLogic;
import org.breakthrough.core.GameState;
import org.breakthrough.core.Move;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSBuffer;
import org.teavm.jso.JSBufferType;
import org.teavm.jso.JSExport;

public final class GameLogicWasm
  {
    private static boolean repetitionBarrier;
    private static final GameState CURRENT_STATE = new GameState(); //  Java object used by game logic.
                                                                    //  33-byte linear-memory encoding visible to JavaScript.
    private static final ByteBuffer CURRENT_STATE_BUFFER = ByteBuffer.allocateDirect(GameState._GAMESTATE_BYTE_SIZE);

    private static final ByteBuffer MOVES_BUFFER = ByteBuffer.allocateDirect(GameState._MAX_NUM_TARGETS);
    private static final byte[] STATE_SCRATCH = new byte[GameState._GAMESTATE_BYTE_SIZE];
    private static final Move[] INDEX_MOVE_SCRATCH = new Move[GameState._MAX_NUM_TARGETS];
    private static final Move[] LEGAL_MOVE_SCRATCH = new Move[GameState._MAX_MOVES];

    @JSBody(params = { "currentState", "movesBuffer" }, script = "globalThis.breakthroughInstallBuffers(currentState, movesBuffer);")
    private static native void installBuffers(@JSBuffer(JSBufferType.UINT8)Buffer currentState,
                                              @JSBuffer(JSBufferType.UINT8)Buffer movesBuffer);

    private GameLogicWasm()
      {
      }

    public static void main(String[] args)
      {
      }

    @JSExport
    public static byte[] startpos_client()
      {
        GameState state = GameLogic.createStartingPosition();
        return GameEncoding.encodeState(state);
      }

    @JSExport
    public static byte[] legalMoves(byte[] encodedState)
      {
        GameState state = GameEncoding.decodeState(encodedState);
        int count = GameLogic.legalMoves(state, LEGAL_MOVE_SCRATCH);
        return GameEncoding.encodeMoves(LEGAL_MOVE_SCRATCH, count);
      }

    @JSExport
    public static void bindBuffers_client()
      {
        writeCurrentStateBuffer();
        installBuffers(CURRENT_STATE_BUFFER, MOVES_BUFFER);
        return;
      }

    @JSExport
    public static void loadCurrentState_client()
      {
        CURRENT_STATE_BUFFER.position(0);
        CURRENT_STATE_BUFFER.get(STATE_SCRATCH, 0, GameState._GAMESTATE_BYTE_SIZE);
        CURRENT_STATE_BUFFER.position(0);
        GameEncoding.decodeState(STATE_SCRATCH, CURRENT_STATE);
        repetitionBarrier = false;
        return;
      }

    @JSExport
    public static int sideToMove_client()
      {
        return CURRENT_STATE.isRedToMove() ? GameState._RED_TO_MOVE : GameState._BLUE_TO_MOVE;
      }

    @JSExport
    public static int playPhase_client()
      {
        return CURRENT_STATE.isPlayPhase() ? 1 : 0;
      }

    @JSExport
    public static int commanderStock_client(int side)
      {
        return GameState._STOCK_COMMANDER - CURRENT_STATE.countDeployedCommanders((byte) side);
      }

    @JSExport
    public static int generalStock_client(int side)
      {
        return GameState._STOCK_GENERAL - CURRENT_STATE.countDeployedGenerals((byte) side);
      }

    @JSExport
    public static int majorStock_client(int side)
      {
        return GameState._STOCK_MAJOR - CURRENT_STATE.countDeployedMajors((byte) side);
      }

    @JSExport
    public static boolean isRed_client(int index)
      {
        return CURRENT_STATE.isRed(index);
      }

    @JSExport
    public static boolean isBlue_client(int index)
      {
        return CURRENT_STATE.isBlue(index);
      }

    @JSExport
    public static boolean isEmpty_client(int index)
      {
        return CURRENT_STATE.isEmpty(index);
      }

    @JSExport
    public static boolean isCommander_client(int index)
      {
        return CURRENT_STATE.isCommander(index);
      }

    @JSExport
    public static boolean isGeneral_client(int index)
      {
        return CURRENT_STATE.isGeneral(index);
      }

    @JSExport
    public static boolean isMajor_client(int index)
      {
        return CURRENT_STATE.isMajor(index);
      }

    @JSExport
    public static int row_client(int index)
      {
        return GameState.row(index);
      }

    @JSExport
    public static int getMovesIndex_client(int index)
      {
        int i;
        int moveCount, targetCount, target;

        moveCount = GameLogic.legalMovesFrom(CURRENT_STATE, index, INDEX_MOVE_SCRATCH);
        targetCount = 0;

        for(i = 0; i < moveCount; i++)
          {
            target = INDEX_MOVE_SCRATCH[i].to;
            MOVES_BUFFER.put(targetCount, (byte)target);
            targetCount++;
          }

        return targetCount;
      }

    @JSExport
    public static void makeMove_client(int from, int to)
      {
        Move requested = new Move(from, to);
        boolean irreversible = !CURRENT_STATE.isPlayPhase() || CURRENT_STATE.isCapture(requested);
        boolean applied = GameLogic.applyLegalMove(CURRENT_STATE, requested, LEGAL_MOVE_SCRATCH);

        if(!applied)
          throw new IllegalArgumentException("Illegal Breakthrough move: "+ from + " -> " + to);

        repetitionBarrier = irreversible;
        writeCurrentStateBuffer();
      }

    @JSExport
    public static boolean repetitionBarrier_client()
      {
        return repetitionBarrier;
      }

    private static void writeCurrentStateBuffer()
      {
        GameEncoding.encodeState(CURRENT_STATE, STATE_SCRATCH);
        CURRENT_STATE_BUFFER.position(0);
        CURRENT_STATE_BUFFER.put(STATE_SCRATCH, 0, GameState._GAMESTATE_BYTE_SIZE);
        CURRENT_STATE_BUFFER.position(0);
        return;
      }

    @JSExport
    public static boolean isTerminal_client()
      {
        return CURRENT_STATE.terminal();
      }

    @JSExport
    public static int isWin_client()
      {
        return CURRENT_STATE.isWin();
      }

    @JSExport
    public static void draw()
      {
        int i;

        for(i = 56; i < 64; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 48; i < 56; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 40; i < 48; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 32; i < 40; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 24; i < 32; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 16; i < 24; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 8; i < 16; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        for(i = 0; i < 8; i++)
          System.out.print(CURRENT_STATE.symbol(i) + " ");
        System.out.print("\n");

        if(CURRENT_STATE.isRedToMove())
          System.out.println("Red to move");
        else
          System.out.println("Blue to move");

        if(CURRENT_STATE.isPlayPhase())
          System.out.println("Play phase");
        else
          System.out.println("Placement phase");

        return;
      }
  }