package org.breakthrough.cli;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.breakthrough.eval.CushingEvaluator;
import org.breakthrough.eval.CushingWeights;
import org.breakthrough.eval.CushingSpec;
import java.util.LinkedHashMap;
import java.util.Map;

import org.breakthrough.core.GameEncoding;
import org.breakthrough.core.GameLogic;
import org.breakthrough.core.GameState;
import org.breakthrough.core.Move;
import org.breakthrough.eval.FeatureEncoding;
import org.breakthrough.eval.FeatureScratch;
import org.breakthrough.eval.FeatureSpec;

/* Persistent JSONL command-line interface for Breakthrough.

   Protocol rules:
     - Read one JSON object per line from standard input.
     - Write exactly one JSON object per request to standard output.
     - Flush standard output after every response.
     - Write diagnostics only to standard error.

   Requests are deliberately flat JSON objects whose values are strings. */
public final class GameLogicCli
  {
    private static final String VERSION = "1.0";
    private static final GameState STATE = new GameState();
    private static final Move[] MOVE_BUFFER = new Move[GameState._MAX_MOVES];
    private static final Move[] LEGALITY_BUFFER = new Move[GameState._MAX_MOVES];

    private static final float[] FEATURE_BUFFER = new float[FeatureSpec.FEATURE_COUNT];
    private static final FeatureScratch FEATURE_SCRATCH = new FeatureScratch();

    private static CushingEvaluator evaluator;

    private GameLogicCli()
      {
      }

    public static void main(String[] args) throws IOException
      {
        if(args.length > 1)
          throw new IllegalArgumentException("Usage: GameLogicCli [weights.bin]");
        if(args.length == 1)
          evaluator = new CushingEvaluator(CushingWeights.loadBytes(Files.readAllBytes(Paths.get(args[0]))));
        try( BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
             BufferedWriter output = new BufferedWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8)) )
          {
            String line;

            while((line = input.readLine()) != null)
              {
                line = line.trim();

                if(line.isEmpty())
                  continue;

                boolean shouldQuit = false;
                String response;

                try
                  {
                    Map<String, String> request = FlatStringJson.parseObject(line);
                    String command = require(request, "cmd");
                    response = dispatch(command, request);
                    shouldQuit = "quit".equals(command);
                  }
                catch(RuntimeException ex)
                  {
                    response = errorResponse(ex);
                  }

                output.write(response);
                output.newLine();
                output.flush();

                if(shouldQuit)
                  break;
              }
          }
      }

    private static String dispatch(String command, Map<String, String> request)
      {
        switch(command)
          {
            case "ping":
              return "{\"ok\":true,\"cmd\":\"ping\"," + "\"version\":" + jsonString(VERSION) + "}";

            case "startpos":
              return startposResponse();

            case "side_to_move":
              return sideToMoveResponse(request);

            case "play_phase":
              return playPhaseResponse(request);

            case "legal_moves":
              return legalMovesResponse(request);

            case "apply_move":
              return applyMoveResponse(request);

            case "terminal":
              return terminalResponse(request);

            case "draw":
              return drawResponse(request);

            case "print_move":
              return printMoveResponse(request);

            case "interpret":
            case "features":
              return interpretResponse(request, command);

            case "evaluate":
              return evaluateResponse(request);

            case "load_weights":
              return loadWeightsResponse(request);

            case "quit":
              return "{\"ok\":true,\"cmd\":\"quit\"}";

            default:
              throw new IllegalArgumentException("Unknown command: " + command);
          }
      }

    private static String startposResponse()
      {
        GameState start = GameLogic.createStartingPosition();
        String stateHex = bytesToHex(GameEncoding.encodeState(start));
        return "{\"ok\":true,\"cmd\":\"startpos\"," + "\"state\":" + jsonString(stateHex) + "}";
      }

    private static String sideToMoveResponse(Map<String, String> request)
      {
        decodeStateIntoWorkingState(require(request, "state"));
        String side = STATE.isRedToMove() ? "red" : "blue";
        return "{\"ok\":true,\"cmd\":\"side_to_move\"," + "\"side\":" + jsonString(side) + "}";
      }

    private static String playPhaseResponse(Map<String, String> request)
      {
        decodeStateIntoWorkingState(require(request, "state"));
        String phase = STATE.isPlayPhase() ? "play" : "placement";
        return "{\"ok\":true,\"cmd\":\"play_phase\"," + "\"phase\":" + jsonString(phase) + "}";
      }

    private static String legalMovesResponse(Map<String, String> request)
      {
        decodeStateIntoWorkingState(require(request, "state"));

        int count = GameLogic.legalMoves(STATE, MOVE_BUFFER);
        StringBuilder response = new StringBuilder(64 + count * 10);

        response.append("{\"ok\":true,\"cmd\":\"legal_moves\",");
        response.append("\"count\":").append(count).append(',');
        response.append("\"moves\":[");

        for(int i = 0; i < count; i++)
          {
            if(i > 0)
              response.append(',');

            response.append('"');
            appendMoveHex(response, MOVE_BUFFER[i]);
            response.append('"');
          }

        response.append("]}");
        return response.toString();
      }

    private static String applyMoveResponse(Map<String, String> request)
      {
        String stateHex = require(request, "state");
        decodeStateIntoWorkingState(stateHex);

        Move requestedMove = decodeMoveHex(require(request, "move"));

        boolean legal = GameLogic.applyLegalMove(STATE, requestedMove, LEGALITY_BUFFER);

        String resultState = legal ? bytesToHex(GameEncoding.encodeState(STATE)) : normalizeHex(stateHex);

        return "{\"ok\":true,\"cmd\":\"apply_move\"," + "\"legal\":" + legal + ',' + "\"state\":" + jsonString(resultState) + "}";
      }

    private static String terminalResponse(Map<String, String> request)
      {
        decodeStateIntoWorkingState(require(request, "state"));

        int result = GameLogic.terminalStatus(STATE);
        boolean terminal = result != GameState.GAME_ONGOING;

        return "{\"ok\":true,\"cmd\":\"terminal\"," +
               "\"terminal\":" + terminal + ',' +
               "\"result\":" + result + ',' + "\"result_name\":" + jsonString(resultName(result)) + "}";
      }

    private static String drawResponse(Map<String, String> request)
      {
        decodeStateIntoWorkingState(require(request, "state"));

        StringBuilder response = new StringBuilder(256);
        response.append("{\"ok\":true,\"cmd\":\"draw\",");
        response.append("\"side\":");
        response.append(jsonString(STATE.isRedToMove() ? "red" : "blue"));
        response.append(",\"rows\":[");

        for(int row = 7; row >= 0; row--)
          {
            if(row < 7)
              response.append(',');

            StringBuilder boardRow = new StringBuilder(8);

            for(int col = 0; col < 8; col++)
              {
                int index = row * 8 + col;
                boardRow.append(pieceCharacter(index));
              }

            response.append(jsonString(boardRow.toString()));
          }

        response.append("]}");
        return response.toString();
      }

    private static String printMoveResponse(Map<String, String> request)
      {
        Move move = decodeMoveHex(require(request, "move"));
        String notation = moveNotation(move);

        return "{\"ok\":true,\"cmd\":\"print_move\"," +
               "\"from\":" + move.from + ',' +
               "\"to\":" + move.to + ',' +
               "\"notation\":" + jsonString(notation) + "}";
      }

    private static String interpretResponse(Map<String, String> request, String command)
      {
        decodeStateIntoWorkingState(require(request, "state"));
        String friendly = request.get("friendly");
        if(friendly == null) friendly = STATE.isRedToMove() ? "red" : "blue";
        if(!"red".equals(friendly) && !"blue".equals(friendly))
          throw new IllegalArgumentException("friendly must be red or blue");
        FeatureEncoding.encode(STATE, "red".equals(friendly), FEATURE_BUFFER, FEATURE_SCRATCH);

        StringBuilder response = new StringBuilder(256 + FeatureSpec.FEATURE_COUNT * 5);
        response.append("{\"ok\":true,\"cmd\":").append(jsonString(command));
        response.append(",\"feature_version\":").append(jsonString(FeatureSpec.VERSION));
        response.append(",\"layout_version\":1,\"layout\":\"plane_row_column_then_globals\"");
        response.append(",\"friendly\":").append(jsonString(friendly));
        response.append(",\"shape\":[").append(FeatureSpec.PLANES).append(',').append(FeatureSpec.HEIGHT).append(',').append(FeatureSpec.WIDTH).append(']');
        response.append(",\"spatial_count\":").append(FeatureSpec.SPATIAL_COUNT);
        response.append(",\"global_count\":").append(FeatureSpec.GLOBAL_COUNT);
        response.append(",\"feature_count\":").append(FeatureSpec.FEATURE_COUNT);
        response.append(",\"features\":[");
        for(int i = 0; i < FeatureSpec.FEATURE_COUNT; i++)
          {
            if(i > 0)
              response.append(',');

            if(!Float.isFinite(FEATURE_BUFFER[i]))
              throw new IllegalStateException("Non-finite Cushing feature");

            response.append(Float.toString(FEATURE_BUFFER[i]));
          }
        response.append("]}");
        return response.toString();
      }

    private static String loadWeightsResponse(Map<String, String> request)
      {
        try
          {
            evaluator = new CushingEvaluator(CushingWeights.loadBytes(Files.readAllBytes(Paths.get(require(request, "path")))));
          }
        catch(IOException ex)
          {
            throw new IllegalArgumentException("Cannot load weights: " + ex.getMessage(), ex);
          }
        return "{\"ok\":true,\"cmd\":\"load_weights\",\"parameter_count\":" + CushingSpec.PARAMETER_FLOATS + "}";
      }

    private static String evaluateResponse(Map<String, String> request)
      {
        if(evaluator == null)
          throw new IllegalStateException("Cushing weights not loaded");

        decodeStateIntoWorkingState(require(request, "state"));
        String friendly = request.get("friendly");
        if(friendly == null)
          friendly = STATE.isRedToMove() ? "red" : "blue";

        if(!"red".equals(friendly) && !"blue".equals(friendly))
          throw new IllegalArgumentException("friendly must be red or blue");

        float value = evaluator.evaluate(STATE, "red".equals(friendly));
        if(!Float.isFinite(value))
          throw new IllegalStateException("Non-finite Cushing evaluation");

        return "{\"ok\":true,\"cmd\":\"evaluate\",\"network_version\":" + jsonString(CushingSpec.VERSION) +
               ",\"friendly\":" + jsonString(friendly) + ",\"value\":" + value + "}";
      }

    private static void decodeStateIntoWorkingState(String stateHex)
      {
        byte[] encoded = hexToBytesExact(stateHex, GameState._GAMESTATE_BYTE_SIZE, "state");

        GameEncoding.decodeState(encoded, STATE);
      }

    private static Move decodeMoveHex(String moveHex)
      {
        byte[] encoded = hexToBytesExact(moveHex, GameState._MOVE_BYTE_SIZE, "move");
        return GameEncoding.decodeMove(encoded);
      }

    private static String resultName(int result)
      {
        switch(result)
          {
            case GameState.GAME_ONGOING:
              return "ongoing";
            case GameState.GAME_OVER_RED_WINS:
              return "red_wins";
            case GameState.GAME_OVER_BLUE_WINS:
              return "blue_wins";
            default:
              return "unknown";
          }
      }

    private static char pieceCharacter(int index)
      {
        if(STATE.isEmpty(index))
          return '.';

        char piece;

        if(STATE.isCommander(index))
          piece = 'C';
        else if(STATE.isGeneral(index))
          piece = 'G';
        else if(STATE.isMajor(index))
          piece = 'M';
        else
          piece = '?';

        return STATE.isRed(index) ? piece : Character.toLowerCase(piece);
      }

    private static String moveNotation(Move move)
      {
        if(move.from == GameState._DEPLOY_COMMANDER)
          return "C@" + squareName(move.to);
        if(move.from == GameState._DEPLOY_GENERAL)
          return "G@" + squareName(move.to);
        if(move.from == GameState._DEPLOY_MAJOR)
          return "M@" + squareName(move.to);

        StringBuilder notation = new StringBuilder(12);
        notation.append(squareName(move.from));
        notation.append('-');
        notation.append(squareName(move.to));

        return notation.toString();
      }

    private static String squareName(int index)
      {
        int row = index / 8;
        int col = index % 8;

        if(row >= 0 && row <= 7 && col >= 0 && col <= 7)
          {
            char file = (char) ('A' + col);
            return Character.toString(file) + (row + 1);
          }

        return "@" + index;                                         //  Should never happen.
      }

    private static String require(Map<String, String> request, String key)
      {
        String value = request.get(key);

        if(value == null)
          throw new IllegalArgumentException("Missing required string field: " + key);

        return value;
      }

    private static String normalizeHex(String value)
      {
        return value.trim().toLowerCase();
      }

    private static byte[] hexToBytesExact(String value, int expectedBytes, String fieldName)
      {
        String hex = normalizeHex(value);
        int expectedCharacters = expectedBytes * 2;

        if(hex.length() != expectedCharacters)
          throw new IllegalArgumentException(fieldName + " must contain exactly " + expectedCharacters + " hexadecimal characters");

        byte[] result = new byte[expectedBytes];

        for(int i = 0; i < expectedBytes; i++)
          {
            int high = Character.digit(hex.charAt(i * 2), 16);
            int low = Character.digit(hex.charAt(i * 2 + 1), 16);

            if(high < 0 || low < 0)
              throw new IllegalArgumentException(fieldName + " contains a non-hexadecimal character");

            result[i] = (byte) ((high << 4) | low);
          }

        return result;
      }

    private static String bytesToHex(byte[] bytes)
      {
        StringBuilder result = new StringBuilder(bytes.length * 2);

        for(byte value : bytes)
          appendHexByte(result, value & 0xFF);

        return result.toString();
      }

    private static void appendMoveHex(StringBuilder output, Move move)
      {
        if(move == null)
          throw new IllegalStateException("Game logic returned a null move");

        appendHexByte(output, move.from);
        appendHexByte(output, move.to);
        return;
      }

    private static void appendHexByte(StringBuilder output, int value)
      {
        if(value < 0 || value > 0xFF)
          throw new IllegalArgumentException("Value does not fit in one byte: " + value);

        final char[] digits = "0123456789abcdef".toCharArray();
        output.append(digits[(value >>> 4) & 0x0F]);
        output.append(digits[value & 0x0F]);
        return;
      }

    private static String errorResponse(RuntimeException ex)
      {
        String type = ex.getClass().getSimpleName();
        String message = ex.getMessage();

        if(message == null || message.isEmpty())
          message = type;

        return "{\"ok\":false,\"error_type\":" + jsonString(type) + ",\"error\":" + jsonString(message) + "}";
      }

    private static String jsonString(String value)
      {
        StringBuilder output = new StringBuilder(value.length() + 2);
        output.append('"');

        for(int i = 0; i < value.length(); i++)
          {
            char ch = value.charAt(i);

            switch(ch)
              {
                case '"':
                  output.append("\\\"");
                  break;
                case '\\':
                  output.append("\\\\");
                  break;
                case '\b':
                  output.append("\\b");
                  break;
                case '\f':
                  output.append("\\f");
                  break;
                case '\n':
                  output.append("\\n");
                  break;
                case '\r':
                  output.append("\\r");
                  break;
                case '\t':
                  output.append("\\t");
                  break;
                default:
                  if(ch < 0x20)
                    output.append(String.format("\\u%04x", (int) ch));
                  else
                    output.append(ch);
                  break;
              }
          }

        output.append('"');
        return output.toString();
      }

    /* Minimal parser for a flat JSON object whose values are strings.
     * This is sufficient for the CLI protocol and avoids adding a JSON dependency to the executable JAR. */
    private static final class FlatStringJson
      {
        private final String source;
        private int position;

        private FlatStringJson(String source)
          {
            this.source = source;
          }

        static Map<String, String> parseObject(String source)
          {
            FlatStringJson parser = new FlatStringJson(source);
            Map<String, String> result = parser.readObject();
            parser.skipWhitespace();

            if(!parser.atEnd())
              throw parser.error("Unexpected trailing characters");

            return result;
          }

        private Map<String, String> readObject()
          {
            LinkedHashMap<String, String> result = new LinkedHashMap<String, String>();

            skipWhitespace();
            expect('{');
            skipWhitespace();

            if(peek('}'))
              {
                position++;
                return result;
              }

            while(true)
              {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                String value = readString();

                if(result.put(key, value) != null)
                  throw error("Duplicate key: " + key);

                skipWhitespace();

                if(peek(','))
                  {
                    position++;
                    continue;
                  }

                expect('}');
                return result;
              }
          }

        private String readString()
          {
            expect('"');
            StringBuilder result = new StringBuilder();

            while(!atEnd())
              {
                char ch = source.charAt(position++);

                if(ch == '"')
                  return result.toString();

                if(ch != '\\')
                  {
                    if(ch < 0x20)
                      throw error("Control character in JSON string");

                    result.append(ch);
                    continue;
                  }

                if(atEnd())
                  throw error("Incomplete JSON escape");

                char escaped = source.charAt(position++);

                switch(escaped)
                  {
                    case '"':
                    case '\\':
                    case '/':
                      result.append(escaped);
                      break;
                    case 'b':
                      result.append('\b');
                      break;
                    case 'f':
                      result.append('\f');
                      break;
                    case 'n':
                      result.append('\n');
                      break;
                    case 'r':
                      result.append('\r');
                      break;
                    case 't':
                      result.append('\t');
                      break;
                    case 'u':
                      result.append(readUnicodeEscape());
                      break;
                    default:
                      throw error("Unsupported JSON escape: \\" + escaped);
                  }
              }

            throw error("Unterminated JSON string");
          }

        private char readUnicodeEscape()
          {
            if(position + 4 > source.length())
              throw error("Incomplete Unicode escape");

            int value = 0;

            for(int i = 0; i < 4; i++)
              {
                int digit = Character.digit(source.charAt(position++), 16);

                if(digit < 0)
                  throw error("Invalid Unicode escape");

                value = (value << 4) | digit;
              }

            return (char) value;
          }

        private void skipWhitespace()
          {
            while(!atEnd() && Character.isWhitespace(source.charAt(position)))
              position++;
            return;
          }

        private void expect(char expected)
          {
            if(atEnd() || source.charAt(position) != expected)
              throw error("Expected '" + expected + "'");

            position++;
            return;
          }

        private boolean peek(char expected)
          {
            return !atEnd() && source.charAt(position) == expected;
          }

        private boolean atEnd()
          {
            return position >= source.length();
          }

        private IllegalArgumentException error(String message)
          {
            return new IllegalArgumentException(message + " at character " + position);
          }
      }
  }
