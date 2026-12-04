package org.breakthrough.core;

/* Byte [       0] = Side to move and phase data: [7][6][5][4][3][2][1][0]
                                                   ^  ^  ^  ^  ^  ^  ^  ^
                                                   |  |  |  |  |  |  |  +--- reserved.
                                                   |  |  |  |  |  |  +------ reserved.
                                                   |  |  |  |  |  +--------- reserved.
                                                   |  |  |  |  +------------ reserved.
                                                   |  |  |  +--------------- reserved.
                                                   |  |  +------------------ reserved.
                                                   |  +--------------------- ON: play phase; OFF: placement phase.
                                                   +------------------------ ON: red to move; OFF: blue to move.
   Bytes[  1,   6] = Indices of Red Commanders.
   Bytes[  7,  11] = Indices of Red Generals.
   Bytes[ 12,  16] = Indices of Red Majors.
   Bytes[ 17,  22] = Indices of Blue Commanders.
   Bytes[ 23,  27] = Indices of Blue Generals.
   Bytes[ 28,  32] = Indices of Blue Majors.       */
public final class GameEncoding
  {
    private static final int FLAGS_INDEX                 =  0;
    private static final int RED_COMMANDERS_START_INDEX  =  1;
    private static final int RED_GENERALS_START_INDEX    =  7;
    private static final int RED_MAJORS_START_INDEX      = 12;
    private static final int BLUE_COMMANDERS_START_INDEX = 17;
    private static final int BLUE_GENERALS_START_INDEX   = 23;
    private static final int BLUE_MAJORS_START_INDEX     = 28;

    private static final int RED_TO_MOVE_MASK            = 0x80;
    private static final int PLAY_PHASE_MASK             = 0x40;

    /* Static utility class. */
    private GameEncoding()
      {
      }

    /* Encode a GameState into a newly allocated 33-byte array. */
    public static byte[] encodeState(GameState gs)
      {
        byte[] encoded = new byte[GameState._GAMESTATE_BYTE_SIZE];
        encodeState(gs, encoded);
        return encoded;
      }

    /* Encode a GameState into a caller-owned buffer. */
    public static void encodeState(GameState gs, byte[] encoded)
      {
        int flags = 0;
        int redCommandersOffset = RED_COMMANDERS_START_INDEX, redGeneralsOffset = RED_GENERALS_START_INDEX, redMajorsOffset = RED_MAJORS_START_INDEX;
        int blueCommandersOffset = BLUE_COMMANDERS_START_INDEX, blueGeneralsOffset = BLUE_GENERALS_START_INDEX, blueMajorsOffset = BLUE_MAJORS_START_INDEX;
        int i;

        requireState(gs);
        requireStateBuffer(encoded);

        if(gs.isRedToMove())
          flags |= RED_TO_MOVE_MASK;

        if(gs.isPlayPhase())
          flags |= PLAY_PHASE_MASK;
                                                                    //  Only the two high flag bits are used.
                                                                    //  Values above 127 appear negative as Java bytes,
                                                                    //  but the stored bit pattern remains correct.
        encoded[FLAGS_INDEX] = (byte)flags;

        for(i = 1; i < GameState._GAMESTATE_BYTE_SIZE; i++)         //  Blank out everything: all pieces are OFF the board.
          encoded[i] = (byte)GameState._NONE;

        for(i = 0; i < GameState._NONE; i++)
          {
            if(gs.isRed(i) && gs.isCommander(i))                    //  This index contains a Red Commander.
              encoded[redCommandersOffset++] = (byte)i;

            if(gs.isRed(i) && gs.isGeneral(i))                      //  This index contains as Red General.
              encoded[redGeneralsOffset++] = (byte)i;

            if(gs.isRed(i) && gs.isMajor(i))                        //  This index contains as Red Major.
              encoded[redMajorsOffset++] = (byte)i;

            if(gs.isBlue(i) && gs.isCommander(i))                   //  This index contains as Blue Commander.
              encoded[blueCommandersOffset++] = (byte)i;

            if(gs.isBlue(i) && gs.isGeneral(i))                     //  This index contains as Blue General.
              encoded[blueGeneralsOffset++] = (byte)i;

            if(gs.isBlue(i) && gs.isMajor(i))                       //  This index contains as Blue Major.
              encoded[blueMajorsOffset++] = (byte)i;
          }

        return;
      }

    /* Decode a 33-byte game state into a newly allocated GameState. */
    public static GameState decodeState(byte[] encoded)
      {
        GameState gs = new GameState();
        decodeState(encoded, gs);
        return gs;
      }

    /* Decode a 33-byte game state into an existing GameState. */
    public static void decodeState(byte[] encoded, GameState gs)
      {
        int flags;
        int i;

        requireStateBuffer(encoded);
        requireState(gs);

        flags = encoded[FLAGS_INDEX] & 0xFF;                        //  Convert the signed Java byte into an unsigned integer before applying masks.

        boolean redToMove = (flags & RED_TO_MOVE_MASK) != 0;
        boolean playPhase = (flags & PLAY_PHASE_MASK) != 0;

        if((flags & ~(RED_TO_MOVE_MASK | PLAY_PHASE_MASK)) != 0)
          throw new IllegalArgumentException("Reserved state flag bits must be zero");
                                                                    // Validate the entire encoding before changing the destination state.
        long occupied = 0L;
        int redCount = 0, blueCount = 0;
        for(i = RED_COMMANDERS_START_INDEX; i < GameState._GAMESTATE_BYTE_SIZE; i++)
          {
            int index = encoded[i] & 0xFF;
            if(index == GameState._NONE)
              continue;
            if(index > GameState._NONE)
              throw new IllegalArgumentException("Invalid encoded piece index: " + index);
            long bit = 1L << index;
            if((occupied & bit) != 0L)
              throw new IllegalArgumentException("Duplicate encoded square: " + index);
            occupied |= bit;

            boolean red = i < BLUE_COMMANDERS_START_INDEX;
            if(red)
              redCount++;
            else
              blueCount++;
            if(!playPhase && (red ? index >= 16 : index < 48))
              throw new IllegalArgumentException("Piece outside its deployment territory: " + index);
          }

        if(!playPhase && (redCount != blueCount + (redToMove ? 0 : 1) || redCount + blueCount == 32))
          throw new IllegalArgumentException("Invalid deployment counts or side to move");

        gs.clearForDecoding();
        for(i = RED_COMMANDERS_START_INDEX; i < GameState._GAMESTATE_BYTE_SIZE; i++)
          {
            int index = encoded[i] & 0xFF;
            if(index == GameState._NONE)
              continue;
            if(i < RED_GENERALS_START_INDEX)
              gs.setPieceFromEncoding(index, GameState._RED_COMMANDER);
            else if(i < RED_MAJORS_START_INDEX)
              gs.setPieceFromEncoding(index, GameState._RED_GENERAL);
            else if(i < BLUE_COMMANDERS_START_INDEX)
              gs.setPieceFromEncoding(index, GameState._RED_MAJOR);
            else if(i < BLUE_GENERALS_START_INDEX)
              gs.setPieceFromEncoding(index, GameState._BLUE_COMMANDER);
            else if(i < BLUE_MAJORS_START_INDEX)
              gs.setPieceFromEncoding(index, GameState._BLUE_GENERAL);
            else
              gs.setPieceFromEncoding(index, GameState._BLUE_MAJOR);
          }

        gs.setMetadataFromEncoding(redToMove, playPhase);
        return;
      }

    /* Encode one move into two bytes:
         byte 0: source square
         byte 1: destination square */
    public static byte[] encodeMove(Move move)
      {
        if(move == null)
          throw new IllegalArgumentException("Move cannot be null");

        if(!( (move.from >= 0 && move.from < GameState._NONE) || (move.from == GameState._DEPLOY_COMMANDER)
                                                              || (move.from == GameState._DEPLOY_GENERAL  )
                                                              || (move.from == GameState._DEPLOY_MAJOR    )) )
          throw new IllegalArgumentException("Invalid move source: " + move.from);

        if(move.to < 0 || move.to >= GameState._NONE)
          throw new IllegalArgumentException("Invalid move destination: " + move.to);

        byte[] encoded = new byte[GameState._MOVE_BYTE_SIZE];
        encoded[0] = (byte)move.from;
        encoded[1] = (byte)move.to;

        return encoded;
      }

    public static Move decodeMove(byte[] encoded)
      {
        if(encoded == null || encoded.length != GameState._MOVE_BYTE_SIZE)
          throw new IllegalArgumentException("An encoded move must contain exactly " + GameState._MOVE_BYTE_SIZE + " bytes");

        int from = encoded[0] & 0xFF;
        int to = encoded[1] & 0xFF;

        if(from >= GameState._NONE && from != GameState._DEPLOY_COMMANDER && from != GameState._DEPLOY_GENERAL && from != GameState._DEPLOY_MAJOR)
          throw new IllegalArgumentException("Invalid encoded move source: " + from);

        if(to >= GameState._NONE)
          throw new IllegalArgumentException("Invalid encoded move destination: " + to);

        return new Move(from, to);
      }

    public static byte[] encodeMoves(Move[] moves, int count)
      {
        int i, output = 0;

        if(moves == null)
          throw new IllegalArgumentException("Move array cannot be null");

        if(count < 0 || count > moves.length)
          throw new IllegalArgumentException("Invalid move count: " + count);

        byte[] encoded = new byte[count * GameState._MOVE_BYTE_SIZE];

        for(i = 0; i < count; i++)
          {
            Move move = moves[i];

            if(move == null)
              throw new IllegalArgumentException("Move " + i + " is null");

            if(move.from < 0 || (move.from >= GameState._NONE             &&
                                 move.from != GameState._DEPLOY_COMMANDER &&
                                 move.from != GameState._DEPLOY_GENERAL   &&
                                 move.from != GameState._DEPLOY_MAJOR     ))
              throw new IllegalArgumentException("Invalid source square in move " + i + ": " + move.from);

            if(move.to < 0 || move.to >= GameState._NONE)
              throw new IllegalArgumentException("Invalid destination square in move "+ i + ": " + move.to);

            encoded[output++] = (byte)move.from;
            encoded[output++] = (byte)move.to;
          }

        return encoded;
      }

    public static int decodeMoves(byte[] encoded, Move[] moves)
      {
        int input = 0, count, i;
        int from, to;

        if(encoded == null)
          throw new IllegalArgumentException("Encoded move array cannot be null");

        if(moves == null)
          throw new IllegalArgumentException("Move output array cannot be null");

        if(encoded.length % GameState._MOVE_BYTE_SIZE != 0)
          throw new IllegalArgumentException("Encoded move array length must be divisible by " + GameState._MOVE_BYTE_SIZE);

        count = encoded.length / GameState._MOVE_BYTE_SIZE;

        if(count > moves.length)
          throw new IllegalArgumentException("Move output buffer is too small");

        for(i = 0; i < count; i++)
          {
            from = encoded[input++] & 0xFF;
            to = encoded[input++] & 0xFF;

            if((from >= GameState._NONE && from != GameState._DEPLOY_COMMANDER
                                        && from != GameState._DEPLOY_GENERAL
                                        && from != GameState._DEPLOY_MAJOR) || to >= GameState._NONE)
              throw new IllegalArgumentException("Invalid encoded move at index " + i);

            moves[i] = new Move(from, to);
          }

        return count;
      }

    private static void requireState(GameState gs)
      {
        if(gs == null)
          throw new IllegalArgumentException("GameState cannot be null");
      }

    private static void requireStateBuffer(byte[] encoded)
      {
        if(encoded == null || encoded.length != GameState._GAMESTATE_BYTE_SIZE)
          throw new IllegalArgumentException("An encoded GameState must contain exactly " + GameState._GAMESTATE_BYTE_SIZE + " bytes");
      }
  }