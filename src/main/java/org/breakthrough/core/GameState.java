package org.breakthrough.core;

public final class GameState
  {
    public static final int _NONE                 =   64;
    public static final byte _SETUP_PHASE         = 0x00;
    public static final byte _PLAY_PHASE          = 0x01;

    public static final byte _EMPTY               = 0x00;
    public static final byte _RED_COMMANDER       = 0x01;
    public static final byte _RED_GENERAL         = 0x02;
    public static final byte _RED_MAJOR           = 0x03;

    public static final byte _BLUE_COMMANDER      = 0x04;
    public static final byte _BLUE_GENERAL        = 0x05;
    public static final byte _BLUE_MAJOR          = 0x06;

    public static final byte _RED_TO_MOVE         = 0x00;
    public static final byte _BLUE_TO_MOVE        = 0x01;

    public static final int _DEPLOY_COMMANDER     =  100;           //  (_DEPLOY_COMMANDER, index).
    public static final int _DEPLOY_GENERAL       =  101;           //  (_DEPLOY_GENERAL, index).
    public static final int _DEPLOY_MAJOR         =  102;           //  (_DEPLOY_MAJOR, index).

    public static final int _STOCK_COMMANDER      =    6;
    public static final int _STOCK_GENERAL        =    5;
    public static final int _STOCK_MAJOR          =    5;

    public static final byte GAME_ONGOING         = 0x00;
    public static final byte GAME_OVER_RED_WINS   = 0x01;
    public static final byte GAME_OVER_BLUE_WINS  = 0x02;

    public static final int _GAMESTATE_BYTE_SIZE  =   33;           //  Number of bytes needed to store a GameState structure.
    public static final int _MOVE_BYTE_SIZE       =    2;           //  Number of bytes needed to store a Move structure.
    public static final int _MAX_NUM_TARGETS      =   16;           //  A (tight) upper bound on how many distinct destinations (not distinct moves)
                                                                    //  may be available to a player FROM A SINGLE INDEX--AND THIS HAS TO CONSIDER
                                                                    //  THAT WE ARE TREATING DEPLOYMENT AS A MOVE PER RANK... So the very first moves Red
                                                                    //  can make from "index" = _DEPLOY_COMMANDER are, e.g., (_DEPLOY_COMMANDER, 0),
                                                                    //                                                       (_DEPLOY_COMMANDER, 1),
                                                                    //                                                                 ...,
                                                                    //                                                       (_DEPLOY_COMMANDER, 15).
    public static final int _MAX_MOVES            =  128;           //  A (safe) upper bound on how many moves are available TO A TEAM in a single turn.

    private final byte[] board = new byte[_NONE];                   //  64 characters for 64 squares.
    private boolean redToMove;                                      //  Whether red is to move.
    private boolean playPhase;                                      //  Whether the game is in its play (versus setup) phase.

    /*****************************************************************
      Constructor  */

    public GameState()                                              //  Default board is empty & setup.
      {
        int i;

        for(i = 0; i < _NONE; i++)
          board[i] = _EMPTY;

        playPhase = false;
        redToMove = true;
      }

    /*****************************************************************
      Copy  */

    public void copyFrom(GameState src)
      {
        System.arraycopy(src.board, 0, board, 0, _NONE);
        playPhase = src.playPhase;
        redToMove = src.redToMove;
        return;
      }

    /*****************************************************************
      Moves  */

    /* Handles both PLAY phase and PLACEMENT phase. Requires a generated legal move. */
    public void makeMove(Move move)
      {
        if(playPhase)
          {
            if(!oob(move.from) && !isEmpty(move.from) && !oob(move.to))
              {
                board[move.to] = board[move.from];
                board[move.from] = _EMPTY;
                redToMove = !redToMove;                             //  Flip flag.
              }
          }
        else
          {
            if(move.from == _DEPLOY_COMMANDER)
              {
                if(redToMove && (row(move.to) == 0 || row(move.to) == 1) && isEmpty(move.to))
                  {
                    board[move.to] = _RED_COMMANDER;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
                else if(!redToMove && (row(move.to) == 6 || row(move.to) == 7) && isEmpty(move.to))
                  {
                    board[move.to] = _BLUE_COMMANDER;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
              }
            else if(move.from == _DEPLOY_GENERAL)
              {
                if(redToMove && (row(move.to) == 0 || row(move.to) == 1) && isEmpty(move.to))
                  {
                    board[move.to] = _RED_GENERAL;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
                else if(!redToMove && (row(move.to) == 6 || row(move.to) == 7) && isEmpty(move.to))
                  {
                    board[move.to] = _BLUE_GENERAL;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
              }
            else if(move.from == _DEPLOY_MAJOR)
              {
                if(redToMove && (row(move.to) == 0 || row(move.to) == 1) && isEmpty(move.to))
                  {
                    board[move.to] = _RED_MAJOR;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
                else if(!redToMove && (row(move.to) == 6 || row(move.to) == 7) && isEmpty(move.to))
                  {
                    board[move.to] = _BLUE_MAJOR;
                    redToMove = !redToMove;                         //  Flip flag.
                  }
              }

            if(totalDeployedPieces() == 32)                         //  Has placement ended?
              playPhase = true;
          }
        return;
      }

    /* Search-only null move; not a legal game move. */
    public void makeNullMove()
      {
        redToMove = !redToMove;                                     //  Flip flag.
        return;
      }

    /* Does the given move describe a capture on the current board? */
    public boolean isCapture(int from, int to)
      {
        return playPhase && captures(from, to) &&
               Math.abs(row(from) - row(to)) <= 1 && Math.abs(col(from) - col(to)) <= 1;
      }

    public boolean isCapture(Move move)
      {
        return isCapture(move.from, move.to);
      }

    /* Get all moves for the side to move. */
    public int getMoves(Move[] buffer)
      {
        int movesCtr = 0;
        Move[] localmoves = new Move[_MAX_NUM_TARGETS];
        int localmovesCtr;
        int index, i;
        boolean capturesOnly;

        if(terminal())
          return 0;

        if(!playPhase)
          {
            for(index = _DEPLOY_COMMANDER; index <= _DEPLOY_MAJOR; index++)
              {
                localmovesCtr = getMovesIndex(index, false, localmoves);

                for(i = 0; i < localmovesCtr; i++)
                  buffer[movesCtr++] = localmoves[i];
              }

            return movesCtr;
          }

        capturesOnly = hasCapturesTeam();

        for(index = 0; index < _NONE; index++)
          {
            if((redToMove && isRed(index)) || (!redToMove && isBlue(index)))
              {
                localmovesCtr = getMovesIndex(index, capturesOnly, localmoves);

                for(i = 0; i < localmovesCtr; i++)
                  buffer[movesCtr + i] = localmoves[i];

                movesCtr += localmovesCtr;
              }
          }

        return movesCtr;
      }

    /* If the game is in its PLAY phase, this function gets all moves available for the piece at "index".
       In BREAKTHROUGH, movement means first determining whether there are any captures to be made across the team.

       If the game is in its PLACEMENT phase, then "index" is expected to be in {_DEPLOY_COMMANDER, _DEPLOY_GENERAL, _DEPLOY_MAJOR}. */
    public int getMovesIndex(int index, Move[] buffer)
      {
        if(terminal() || (playPhase && !isFriendly(index)))
          return 0;

        return getMovesIndex(index, playPhase && hasCapturesTeam(), buffer);
      }

    private boolean isFriendly(int index)
      {
        return redToMove ? isRed(index) : isBlue(index);
      }

    private int getMovesIndex(int index, boolean capturesOnly, Move[] buffer)
      {
        int i, movesCtr = 0;
        boolean nonzero = false;

        if(playPhase)                                               //  PLAY phase.
          {
            if(isFriendly(index))
              {
                if(capturesOnly)                                    //  If the team has captures, then there are no moves.
                  {
                    if(captures(index, u(index)))
                      {
                        buffer[movesCtr] = new Move(index, u(index));
                        movesCtr++;
                      }
                    if(captures(index, ur(index)))
                      {
                        buffer[movesCtr] = new Move(index, ur(index));
                        movesCtr++;
                      }
                    if(captures(index, r(index)))
                      {
                        buffer[movesCtr] = new Move(index, r(index));
                        movesCtr++;
                      }
                    if(captures(index, dr(index)))
                      {
                        buffer[movesCtr] = new Move(index, dr(index));
                        movesCtr++;
                      }
                    if(captures(index, d(index)))
                      {
                        buffer[movesCtr] = new Move(index, d(index));
                        movesCtr++;
                      }
                    if(captures(index, dl(index)))
                      {
                        buffer[movesCtr] = new Move(index, dl(index));
                        movesCtr++;
                      }
                    if(captures(index, l(index)))
                      {
                        buffer[movesCtr] = new Move(index, l(index));
                        movesCtr++;
                      }
                    if(captures(index, ul(index)))
                      {
                        buffer[movesCtr] = new Move(index, ul(index));
                        movesCtr++;
                      }
                  }
                else                                                //  If there are moves, it is because there are no captures.
                  {
                    if(!oob(u(index)) && isEmpty(u(index)))
                      {
                        buffer[movesCtr] = new Move(index, u(index));
                        movesCtr++;
                      }
                    if(!oob(ur(index)) && isEmpty(ur(index)))
                      {
                        buffer[movesCtr] = new Move(index, ur(index));
                        movesCtr++;
                      }
                    if(!oob(r(index)) && isEmpty(r(index)))
                      {
                        buffer[movesCtr] = new Move(index, r(index));
                        movesCtr++;
                      }
                    if(!oob(dr(index)) && isEmpty(dr(index)))
                      {
                        buffer[movesCtr] = new Move(index, dr(index));
                        movesCtr++;
                      }
                    if(!oob(d(index)) && isEmpty(d(index)))
                      {
                        buffer[movesCtr] = new Move(index, d(index));
                        movesCtr++;
                      }
                    if(!oob(dl(index)) && isEmpty(dl(index)))
                      {
                        buffer[movesCtr] = new Move(index, dl(index));
                        movesCtr++;
                      }
                    if(!oob(l(index)) && isEmpty(l(index)))
                      {
                        buffer[movesCtr] = new Move(index, l(index));
                        movesCtr++;
                      }
                    if(!oob(ul(index)) && isEmpty(ul(index)))
                      {
                        buffer[movesCtr] = new Move(index, ul(index));
                        movesCtr++;
                      }
                  }
              }
          }
        else                                                        //  SETUP phase.
          {
            if(index == _DEPLOY_COMMANDER)
              nonzero = (countDeployedCommanders() < _STOCK_COMMANDER);
            else if(index == _DEPLOY_GENERAL)
              nonzero = (countDeployedGenerals() < _STOCK_GENERAL);
            else if(index == _DEPLOY_MAJOR)
              nonzero = (countDeployedMajors() < _STOCK_MAJOR);

            if(nonzero)
              {
                if(redToMove)
                  {
                    for(i = 0; i < 16; i++)
                      {
                                                                    //  Red is to move in placement phase;
                        if(isEmpty(i))                              //  if there are pieces left in stock, all empty spaces in the two home rows are eligible.
                          {
                            buffer[movesCtr] = new Move(index, i);
                            movesCtr++;
                          }
                      }
                  }
                else
                  {
                    for(i = 48; i < _NONE; i++)
                      {
                                                                    //  Blue is to move in placement phase;
                        if(isEmpty(i))                              //  if there are pieces left in stock, all empty spaces in the two home rows are eligible.
                          {
                            buffer[movesCtr] = new Move(index, i);
                            movesCtr++;
                          }
                      }
                  }
              }

          }

        return movesCtr;
      }

    /* Does any member of the side to move have a capture? */
    public boolean hasCapturesTeam()
      {
        int i = 0;

        if(!playPhase)
          return false;

        while(i < _NONE)
          {
            if( ((redToMove && isRed(i)) || (!redToMove && isBlue(i))) && hasCapturesIndex(i))
              break;
            i++;
          }

        return i < _NONE;
      }

    /* Does the piece at the given index have any structural captures, regardless of side to move? */
    public boolean hasCapturesIndex(int index)
      {
        if(!oob(u(index)) && captures(index, u(index)))
          return true;
        if(!oob(ur(index)) && captures(index, ur(index)))
          return true;
        if(!oob(r(index)) && captures(index, r(index)))
          return true;
        if(!oob(dr(index)) && captures(index, dr(index)))
          return true;
        if(!oob(d(index)) && captures(index, d(index)))
          return true;
        if(!oob(dl(index)) && captures(index, dl(index)))
          return true;
        if(!oob(l(index)) && captures(index, l(index)))
          return true;
        if(!oob(ul(index)) && captures(index, ul(index)))
          return true;

        return false;
      }

    /* Does the side to move have at least one available move?
       Used exclusively during the PLAY phase.
       Independent of terminal adjudication. */
    private boolean hasLegalMove()
      {
        int i;

        for(i = 0; i < _NONE; i++)
          {
            if(isFriendly(i))
              {
                if( isEmpty(u(i))  || isEmpty(ur(i)) || isEmpty(r(i))  || isEmpty(dr(i)) ||
                    isEmpty(d(i))  || isEmpty(dl(i)) || isEmpty(l(i))  || isEmpty(ul(i)) )
                  return true;

                if(hasCapturesIndex(i))
                  return true;
              }
          }

        return false;
      }

    /* If the game is in its PLACEMENT phase, return the number of commanders already deployed across the home rows of the side to move.
       If the game is in its PLAY phase, return _STOCK_COMMANDER. */
    public int countDeployedCommanders(byte side)
      {
        int i, ctr = 0;

        if(!playPhase)
          {
            if(side == _RED_TO_MOVE)
              {
                for(i = 0; i < 16; i++)
                  {
                    if(isCommander(i))
                      ctr++;
                  }
              }
            else
              {
                for(i = 48; i < _NONE; i++)
                  {
                    if(isCommander(i))
                      ctr++;
                  }
              }

            return ctr;
          }

        return _STOCK_COMMANDER;
      }

    /* Respond for side to move. */
    public int countDeployedCommanders()
      {
        return countDeployedCommanders(redToMove ? _RED_TO_MOVE : _BLUE_TO_MOVE);
      }

    /* If the game is in its PLACEMENT phase, return the number of generals already deployed across the home rows of the side to move.
       If the game is in its PLAY phase, return _STOCK_GENERAL. */
    public int countDeployedGenerals(byte side)
      {
        int i, ctr = 0;

        if(!playPhase)
          {
            if(side == _RED_TO_MOVE)
              {
                for(i = 0; i < 16; i++)
                  {
                    if(isGeneral(i))
                      ctr++;
                  }
              }
            else
              {
                for(i = 48; i < _NONE; i++)
                  {
                    if(isGeneral(i))
                      ctr++;
                  }
              }

            return ctr;
          }

        return _STOCK_GENERAL;
      }

    /* Respond for side to move. */
    public int countDeployedGenerals()
      {
        return countDeployedGenerals(redToMove ? _RED_TO_MOVE : _BLUE_TO_MOVE);
      }

    /* If the game is in its PLACEMENT phase, return the number of majors already deployed across the home rows of the side to move.
       If the game is in its PLAY phase, return _STOCK_MAJOR. */
    public int countDeployedMajors(byte side)
      {
        int i, ctr = 0;

        if(!playPhase)
          {
            if(side == _RED_TO_MOVE)
              {
                for(i = 0; i < 16; i++)
                  {
                    if(isMajor(i))
                      ctr++;
                  }
              }
            else
              {
                for(i = 48; i < _NONE; i++)
                  {
                    if(isMajor(i))
                      ctr++;
                  }
              }

            return ctr;
          }

        return _STOCK_MAJOR;
      }

    /* Respond for side to move. */
    public int countDeployedMajors()
      {
        return countDeployedMajors(redToMove ? _RED_TO_MOVE : _BLUE_TO_MOVE);
      }

    public int totalDeployedPieces()
      {
        int i, ctr = 0;

        if(!playPhase)
          {
            for(i = 0; i < 16; i++)                                 //  Count up deployed red.
              {
                if(!isEmpty(i))
                  ctr++;
              }

            for(i = 48; i < _NONE; i++)                             //  Count up deployed blue.
              {
                if(!isEmpty(i))
                  ctr++;
              }

            return ctr;
          }

        return 32;
      }

    /*****************************************************************
      Terminal testing  */

    public int isWin()
      {
        int i;

        if(playPhase)
          {
            i = 56;
            while(i < _NONE && !isRed(i))
              i++;
            if(i < _NONE)                                           //  Red wins by goal.
              return GAME_OVER_RED_WINS;

            i = 0;
            while(i < 8 && !isBlue(i))
              i++;
            if(i < 8)                                               //  Blue wins by goal.
              return GAME_OVER_BLUE_WINS;

            if(!hasLegalMove())
              {
                if(redToMove)
                  return GAME_OVER_BLUE_WINS;                       //  Blue wins by attrition or immobilization.
                else
                  return GAME_OVER_RED_WINS;                        //  Red wins by attrition or immobilization.
              }
          }

        return GAME_ONGOING;
      }

    public boolean terminal()
      {
        int win;
        win = isWin();
        return (win != GAME_ONGOING);
      }

    /*****************************************************************
      Getters  */

    public boolean isRedToMove()
      {
        return redToMove;
      }

    public boolean isPlayPhase()
      {
        return playPhase;
      }

    public byte pieceAt(int index)
      {
        if(index >= 0 && index < _NONE)
          return board[index];
        return _EMPTY;
      }

    /*****************************************************************
      Setters  */

    /* Blank the board before decoding a byte array. */
    public void clearForDecoding()
      {
        int i;
        for(i = 0; i < board.length; i++)
          board[i] = _EMPTY;
        return;
      }

    public void setPieceFromEncoding(int index, byte piece)
      {
        if(index >= 0 && index < _NONE)
          board[index] = piece;
        return;
      }

    public void setMetadataFromEncoding(boolean redToMove, boolean playPhase)
      {
        this.redToMove = redToMove;
        this.playPhase = playPhase;
        return;
      }

    /*****************************************************************
      Identity testing  */

    /*  Is the given index i vacant? */
    public boolean isEmpty(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] == 0x00);
        return false;
      }

    /*  Is the given index i occupied by a Red piece? */
    public boolean isRed(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] >= _RED_COMMANDER && board[i] <= _RED_MAJOR);
        return false;
      }

    /*  Is the given index i occupied by a Blue piece? */
    public boolean isBlue(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] >= _BLUE_COMMANDER && board[i] <= _BLUE_MAJOR);
        return false;
      }

    /*  Is index i the same as index j in terms of both being Red or both being Blue? */
    public boolean sameSide(int i, int j)
      {
        return ((isRed(i) && isRed(j)) || (isBlue(i) && isBlue(j)));
      }

    /*  More specific than same(), this function asks, "Are i and j on opposite teams?" */
    public boolean opposed(int i, int j)
      {
        return ((isRed(i) && isBlue(j)) || (isBlue(i) && isRed(j)));
      }

    /*  Is the given index i occupied by a Commander? */
    public boolean isCommander(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] == _RED_COMMANDER || board[i] == _BLUE_COMMANDER);
        return false;
      }

    /*  Is the given index i occupied by a General? */
    public boolean isGeneral(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] == _RED_GENERAL || board[i] == _BLUE_GENERAL);
        return false;
      }

    /*  Is the given index i occupied by a Major? */
    public boolean isMajor(int i)
      {
        if(i >= 0 && i < _NONE)
          return (board[i] == _RED_MAJOR || board[i] == _BLUE_MAJOR);
        return false;
      }

    /* Does the piece at index i capture the piece at index j? */
    public boolean captures(int i, int j)
      {
        return (opposed(i, j) && ( (isCommander(i) &&   isGeneral(j)) ||
                                   (  isGeneral(i) &&     isMajor(j)) ||
                                   (    isMajor(i) && isCommander(j)) ));
      }

    /*****************************************************************
      Board logic  */

    /*  Return the index UP from the given i. */
    public int u(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i + 8) == row(i) + 1)
              return i + 8;
          }
        return _NONE;
      }

    /*  Return the index DOWN from the given i. */
    public int d(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i - 8) == row(i) - 1 && row(i) != _NONE)
              return i - 8;
          }
        return _NONE;
      }

    /*  Return the index LEFT from the given i. */
    public int l(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i - 1) == row(i))
              return i - 1;
          }
        return _NONE;
      }

    /*  Return the index RIGHT from the given i. */
    public int r(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i + 1) == row(i))
              return i + 1;
          }
        return _NONE;
      }

    /*  Return the index UP-LEFT from the given i. */
    public int ul(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i + 7) == row(i) + 1)
              return i + 7;
          }
        return _NONE;
      }

    /*  Return the index UP-RIGHT from the given i. */
    public int ur(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i + 9) == row(i) + 1)
              return i + 9;
          }
        return _NONE;
      }

    /*  Return the index DOWN-LEFT from the given i. */
    public int dl(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i - 9) == row(i) - 1 && row(i) != _NONE)
              return i - 9;
          }
        return _NONE;
      }

    /*  Return the index DOWN-RIGHT from the given i. */
    public int dr(int i)
      {
        if(i >= 0 && i < _NONE)
          {
            if(row(i - 7) == row(i) - 1 && row(i) != _NONE)
              return i - 7;
          }
        return _NONE;
      }

    /*  Compute the COLUMN in which given index is included. */
    public static int col(int i)
      {
        if(i >= 0 && i < _NONE)
          return i & 7;                                             //  i & 7 == i % 8 because 8 is a power of 2
        return _NONE;
      }

    /*  Compute the ROW in which given index is included. */
    public static int row(int i)
      {
        if(i >= 0 && i < _NONE)
          return (i - (i & 7)) / 8;                                 //  i & 7 == i % 8 because 8 is a power of 2
        return _NONE;
      }

    /* Is the given index out of bounds? */
    public static boolean oob(int i)
      {
        return (i < 0 || i >= _NONE);
      }

    /* Return a single-character string according to the piece at index "i". */
    public String symbol(int i)
      {
        if(!oob(i))
          {
            switch(board[i])
              {
                case _EMPTY:           return ".";
                case _RED_COMMANDER:   return "C";
                case _RED_GENERAL:     return "G";
                case _RED_MAJOR:       return "M";
                case _BLUE_COMMANDER:  return "c";
                case _BLUE_GENERAL:    return "g";
                case _BLUE_MAJOR:      return "m";
              }
          }
        return " ";
      }
  }