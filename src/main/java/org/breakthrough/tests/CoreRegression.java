package org.breakthrough.tests;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.breakthrough.core.*;

public final class CoreRegression
  {
    private static void check(boolean condition, String label)
      {
        if(!condition)
          throw new AssertionError(label);
      }

    private static GameState position(boolean red, int... pieces)
      {
        GameState gs = new GameState();
        gs.setMetadataFromEncoding(red, true);
        for(int i = 0; i < pieces.length; i += 2)
          gs.setPieceFromEncoding(pieces[i], (byte)pieces[i + 1]);
        return gs;
      }

    private static long perft(GameState gs, int depth)
      {
        if(depth == 0)
          return 1;
        Move[] moves = new Move[GameState._MAX_MOVES];
        GameState child = new GameState();
        int count = gs.getMoves(moves);
        long nodes = 0;
        for(int i = 0; i < count; i++)
          {
            GameLogic.copyAndApplyUnchecked(gs, moves[i], child);
            nodes += perft(child, depth - 1);
          }
        return nodes;
      }

    /* Independent board-coordinate implementation of the rules. */
    private static Set<Integer> reference(GameState gs)
      {
        Set<Integer> quiet = new HashSet<>(), captures = new HashSet<>();
        boolean red = gs.isRedToMove();
        if(!gs.isPlayPhase())
          {
            int[] stock = {6, 5, 5};
            int start = red ? 0 : 48;
            for(int i = start; i < start + 16; i++)
              if(!gs.isEmpty(i))
                stock[(gs.pieceAt(i) - 1) % 3]--;
            for(int t = 0; t < 3; t++)
              if(stock[t] > 0)
                for(int i = start; i < start + 16; i++)
                  if(gs.isEmpty(i))
                    quiet.add((100 + t) * 64 + i);
            return quiet;
          }
        int nr = 0, nb = 0;
        for(int i = 0; i < 64; i++)
          {
            if(gs.isRed(i)) { nr++; if(i >= 56) return quiet; }
            if(gs.isBlue(i)) { nb++; if(i < 8) return quiet; }
          }
        if(nr == 0 || nb == 0) return quiet;
        for(int i = 0; i < 64; i++)
          {
            int a = gs.pieceAt(i);
            if(a == 0 || (a <= 3) != red) continue;
            for(int dr = -1; dr <= 1; dr++)
              for(int dc = -1; dc <= 1; dc++)
                {
                  int r = i / 8 + dr, c = i % 8 + dc;
                  if((dr == 0 && dc == 0) || r < 0 || r >= 8 || c < 0 || c >= 8) continue;
                  int j = 8 * r + c, b = gs.pieceAt(j);
                  if(b == 0) quiet.add(64 * i + j);
                  else if((a <= 3) != (b <= 3) && b % 3 == (a + 1) % 3)
                    captures.add(64 * i + j);
                }
          }
        return captures.isEmpty() ? quiet : captures;
      }

    private static void rejects(byte[] invalid, GameState gs)
      {
        byte[] before = GameEncoding.encodeState(gs);
        try { GameEncoding.decodeState(invalid, gs); }
        catch(IllegalArgumentException expected)
          {
            check(Arrays.equals(before, GameEncoding.encodeState(gs)), "decoder atomicity");
            return;
          }
        throw new AssertionError("invalid state accepted");
      }

    public static void main(String[] args)
      {
        Move[] moves = new Move[GameState._MAX_MOVES];
        Move[] local = new Move[GameState._MAX_NUM_TARGETS];
        GameState start = new GameState();
        for(int d = 0; d <= 3; d++)
          {
            long n = perft(start, d);
            check(n == new long[]{1,48,2304,103680}[d], "perft " + d);
            System.out.println("perft " + d + ": " + n);
          }
        for(int t = 1; t <= 3; t++)
          {
            GameState gs = position(true, 27,t,28,4 + t % 3, 16,1, 45,4);
            check(gs.getMoves(moves) == 1 && moves[0].from == 27 && moves[0].to == 28, "cyclic compulsory capture " + t);
            check(gs.getMovesIndex(16, local) == 0, "quiet suppression");
            check(gs.getMovesIndex(28, local) == 0, "enemy query");
            check(gs.getMovesIndex(-1, local) == 0 && gs.getMovesIndex(100,local) == 0, "invalid source");
            check(gs.isCapture(moves[0]), "capture classification");
            check(!gs.isCapture(27,64), "off-board capture");
          }
        GameState blocked = position(true,32,1,40,4,41,4,33,4,24,4,25,4);
        check(!blocked.terminal() && blocked.getMoves(moves) == 0, "immobilization policy pending");
        GameState won = position(false,56,1,35,4);
        check(won.terminal() && won.isWin() == GameState.GAME_OVER_RED_WINS, "red goal");
        check(won.getMoves(moves) == 0 && won.getMovesIndex(35,local) == 0, "terminal suppression");
        check(!GameLogic.applyLegalMove(won, new Move(35,36), moves), "terminal application");
        check(position(true,0,4,35,1).isWin() == GameState.GAME_OVER_BLUE_WINS, "blue goal");
        check(position(false,35,1).isWin() == GameState.GAME_OVER_RED_WINS, "red attrition");
        check(position(true,35,4).isWin() == GameState.GAME_OVER_BLUE_WINS, "blue attrition");
        byte[] initial = GameEncoding.encodeState(start);
        for(int v : new int[]{65,127,128,255})
          { byte[] bad = initial.clone(); bad[1] = (byte)v; rejects(bad,start); }
        byte[] bad = initial.clone(); bad[0] |= 1; rejects(bad,start);
        bad = initial.clone(); bad[1] = 0; bad[17] = 0; rejects(bad,start);
        bad = initial.clone(); bad[1] = 16; bad[0] = 0; rejects(bad,start);
        bad = initial.clone(); bad[1] = 0; rejects(bad,start);
        bad = initial.clone(); bad[0] = 0; rejects(bad,start);
        //  A complete setup may not still be labelled placement.
        bad = initial.clone(); for(int i=1;i<=16;i++) bad[i]=(byte)(i-1);
        for(int i=17;i<=32;i++) bad[i]=(byte)(i+31); rejects(bad,start);
        Random rng = new Random(12345);
        int redWins = 0, blueWins = 0, immobilized = 0, capped = 0, positions = 0;
        for(int game = 0; game < 200; game++)
          {
            GameState gs = new GameState();
            int ply;
            for(ply = 0; ply < 1000; ply++)
              {
                check(gs.isPlayPhase() == (ply >= 32), "phase transition");
                byte[] encoded = GameEncoding.encodeState(gs);
                check(Arrays.equals(encoded,GameEncoding.encodeState(GameEncoding.decodeState(encoded))), "round trip");
                int n = gs.getMoves(moves);
                Set<Integer> expected = reference(gs), actual = new HashSet<>();
                for(int i = 0; i < n; i++)
                  check(actual.add(64*moves[i].from+moves[i].to), "duplicate move");
                check(expected.equals(actual), "reference move generator mismatch");
                for(int from = 0; from < 103; from++)
                  {
                    int count = gs.getMovesIndex(from,local);
                    int expectedCount = 0;
                    for(int move : expected) if(move / 64 == from) expectedCount++;
                    check(count == expectedCount, "per-source count");
                    for(int i = 0; i < count; i++)
                      check(expected.contains(64*local[i].from+local[i].to), "per-source move");
                  }
                positions++;
                if(gs.terminal() || n == 0) break;
                Move move = moves[rng.nextInt(n)];
                Move decoded = GameEncoding.decodeMove(GameEncoding.encodeMove(move));
                check(GameLogic.sameMove(move,decoded), "move round trip");
                check(GameLogic.applyLegalMove(gs,decoded,moves), "generated move rejected");
              }
            if(gs.isWin() == GameState.GAME_OVER_RED_WINS) redWins++;
            else if(gs.isWin() == GameState.GAME_OVER_BLUE_WINS) blueWins++;
            else if(ply == 1000) capped++;
            else immobilized++;
          }
        System.out.printf("200 games, %d positions: red=%d blue=%d immobilized=%d capped=%d%n",positions,redWins,blueWins,immobilized,capped);
        System.out.println("ALL CORE TESTS PASSED");
      }
  }
