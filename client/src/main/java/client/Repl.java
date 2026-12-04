package client;

import model.AuthData;
import model.GameData;
import ui.DrawBoard;

import java.util.Arrays;
import java.util.Scanner;

import chess.ChessGame;
import client.websocket.ServerMessageObserver;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;

public class Repl implements ServerMessageObserver {
    public enum State {
        SIGNEDOUT,
        SIGNEDIN,
        INGAME,
        QUIT
    }

    private State state = State.SIGNEDOUT;
    private final Scanner scanner = new Scanner(System.in);
    private final ServerFacade facade;
    private String authToken = null;
    private GameData[] gamesList = null;

    private Integer currentGameID = null;
    private String playerColor = "WHITE";
    private ChessGame currentGame = null;

    public Repl(String serverUrl) {
        this.facade = new ServerFacade(serverUrl, this);
    }

    public void run() {
        System.out.println("Welcome to Chess. Type Help to get started.");
        while (!state.equals(State.QUIT)) {
            printPrompt();
            String input = scanner.nextLine();

            try {
                if (state == State.SIGNEDOUT) {
                    handlePreLogin(input);
                } else if (state == State.SIGNEDIN) {
                    handlePostLogin(input);
                } else if (state == State.INGAME) {
                    handleGameplay(input);
                }
            } catch (Exception e) {
                System.out.println(formatErrorMessage(e));
            }
        }
        System.out.println("Thanks for playing!!!!");

    }

    private String formatErrorMessage(Exception e) {
        String raw = (e.getMessage() == null) ? "" : e.getMessage();
        String lower = raw.toLowerCase();
        if (lower.contains("400") || lower.contains("bad request")) {
            return "Invalid request. Please check your input and try again.";
        }
        if (lower.contains("401") || lower.contains("unauthorized")) {
            return "Invalid username or password.";
        }

        if (lower.contains("403") || lower.contains("already taken")) {
            return "That username or game spot is already taken.";
        }

        if (lower.contains("404") || lower.contains("not found")) {
            return "Requested resource was not found.";
        }
        if (lower.contains("500") || lower.contains("internal server error")) {
            return "Server error. Please try again later.";
        }

        if (raw.contains("{") || raw.contains("}")) {
            return "Request failed. Please try again.";
        }

        if (raw.isBlank()) {
            return "Something went wrong. Please try again.";
        }
        return raw;


    }


    private void handlePreLogin(String input) throws Exception {
        var tokens = input.trim().toLowerCase().split(" ");
        var cmd = (tokens.length > 0) ? tokens[0] : "help";
        var params = Arrays.copyOfRange(tokens, 1, tokens.length);

        switch (cmd) {
            case "register":
                if (params.length == 3) {
                    AuthData auth = facade.register(params[0], params[1], params[2]);
                    this.authToken = auth.authToken();
                    System.out.println("Registered and logged in successfully!");
                    state = State.SIGNEDIN;
                } else {
                    System.out.println("Expected: <USERNAME> <PASSWORD> <EMAIL>");
                }
                break;

            case "login":
                if (params.length == 2) {
                    AuthData auth = facade.login(params[0], params[1]);
                    this.authToken = auth.authToken();
                    System.out.println("Logged in successfully!");
                    state = State.SIGNEDIN;
                } else {
                    System.out.println("Expected: <USERNAME> <PASSWORD>");
                }
                break;

            case "quit":
                state = State.QUIT;
                break;
            case "help":
            default:
                System.out.println("register <USERNAME> <PASSWORD> <EMAIL> - to create an account");
                System.out.println("login <USERNAME> <PASSWORD> - to play chess");
                System.out.println("quit - playing chess");
                System.out.println("help - with possible commands");
                break;

        }

    }

    private void handlePostLogin(String input) throws Exception {
        var tokens = input.trim().toLowerCase().split(" ");
        var cmd = (tokens.length > 0) ? tokens[0] : "help";
        var params = Arrays.copyOfRange(tokens, 1, tokens.length);

        switch (cmd) {
            case "create":
                if (params.length == 1) {
                    int gameID = facade.createGame(authToken, params[0]);
                    System.out.println("Created game '" + params[0] + "' with ID: " + gameID);
                } else {
                    System.out.println("Expected: <NAME>");
                }
                break;
            case "list":
                gamesList = facade.listGames(authToken);
                if (gamesList.length == 0) {
                    System.out.println("No active games.");
                } else {
                    System.out.println("Active Games:");
                    for (int i = 0; i < gamesList.length; i++) {
                        GameData game = gamesList[i];
                        System.out.printf("%d. %s (White: %s, Black: %s) \n",
                                i + 1,
                                game.gameName(),
                                game.whiteUsername() == null ? "None" : game.whiteUsername(),
                                game.blackUsername() == null ? "None" : game.blackUsername());
                    }
                }
                break;
            case "play":
                if (params.length == 2) {
                    try {
                        if (gamesList == null) {
                            gamesList = facade.listGames(authToken);
                        }
                        int index = Integer.parseInt(params[0]) - 1;
                        int gameID = gamesList[index].gameID();
                        String color = params[1].toUpperCase();

                        facade.joinGame(authToken, color, gameID);
                        this.currentGameID = gameID;
                        this.playerColor = color;
                        this.state = State.INGAME;
                        facade.connectToGame(authToken, gameID);
                        System.out.println("Joined game successfully!!");
                    } catch (Exception e) {
                        System.out.println("Error joining game. Did you type a valid number and color?");
                    }
                } else {
                    System.out.println("Expected: <ID> [WHITE|BLACK]");
                }
                break;
            case "observe":
                if (params.length == 1) {
                    try {
                        if (gamesList == null) {
                            gamesList = facade.listGames(authToken);
                        }
                        int index = Integer.parseInt(params[0]) - 1;
                        if (gamesList == null || index < 0 || index >= gamesList.length) {
                            System.out.println("Invalid game number. Run 'List' to see available games.");
                            break;
                        }
                        this.currentGameID = gamesList[index].gameID();
                        this.playerColor = "WHITE";
                        this.state = State.INGAME;
                        facade.connectToGame(authToken, currentGameID);
                        System.out.println("Observing game...");
                    } catch (NumberFormatException e) {
                        System.out.println("Expected a valid game number: <ID>");
                    }
                } else {
                    System.out.println("Expected: <ID>");
                }
                break;
            case "logout":
                facade.logout(authToken);
                this.authToken = null;
                this.gamesList = null;
                System.out.println("Logged out successfully!");
                state = State.SIGNEDOUT;
                break;
            case "help":
            default:
                System.out.println("create <name> - make a new game");
                System.out.println("list - see all active games");
                System.out.println("play <ID> [WHITE|BLACK] - join a game");
                System.out.println("observe <ID> - watch a game");
                System.out.println("logout - sign out");
                System.out.println("help - with possible commands");
                break;

        }
    }

    private void printPrompt() {
        if (state == State.SIGNEDOUT) {
            System.out.print("[LOGGED OUT] >>> ");
        } else if (state == State.SIGNEDIN) {
            System.out.print("[LOGGED IN] >>> ");
        } else if (state == State.INGAME) {
            System.out.print("[IN GAME] >>> ");
        }
    }

    @Override
    public void notify(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                LoadGameMessage loadMsg = (LoadGameMessage) message;
                this.currentGame = loadMsg.getGame();
                System.out.println();
                DrawBoard.draw(currentGame.getBoard(), playerColor);
                printPrompt();
            }
            case NOTIFICATION -> {
                NotificationMessage notif = (NotificationMessage) message;
                System.out.println("\n" + notif.getMessage());
                printPrompt();
            }
            case ERROR -> {
                ErrorMessage err = (ErrorMessage) message;
                System.out.println("\n" + err.getErrorMessage());
                printPrompt();
            }
        }
    }

    private void handleGameplay(String input) throws Exception {
        var tokens = input.trim().toLowerCase().split("\\s+");
        var cmd = (tokens.length > 0) ? tokens[0] : "help";

        switch (cmd) {
            case "redraw" -> {
                if (currentGame != null) {
                    DrawBoard.draw(currentGame.getBoard(), playerColor);
                } else {
                    System.out.println("No game loaded yet.");
                }
            }
            case "help" -> printGameplayHelp();
            case "leave" -> {
                if (currentGameID != null) {
                    facade.leaveGame(authToken, currentGameID);
                }
                this.currentGameID = null;
                this.currentGame = null;
                this.playerColor = "WHITE";
                this.state = State.SIGNEDIN;
                System.out.println("Left the game");
            }
            case "move" -> {
                if (tokens.length < 3 || tokens.length > 4) {
                    System.out.println("Expected: move <FROM> <TO> [PROMOTION] (ex. move e2 e4 or move e7 e8 q");
                    break;
                }
                if (currentGameID == null) {
                    System.out.println("Not connected to a game.");
                    break;
                }
                ChessPosition start = parseSquare(tokens[1]);
                ChessPosition end = parseSquare(tokens[2]);
                if (start == null || end == null) {
                    System.out.println("Invalid square. Use column a-h and row 1-8 (ex. e2).");
                    break;
                }
                ChessPiece.PieceType promo = null;
                if (tokens.length == 4) {
                    promo = parsePromotion(tokens[3]);
                    if (promo == null) {
                        System.out.println("Invalid promotion piece. Use q, r, b, or n.");
                        break;
                    }
                }
                facade.makeMove(authToken, currentGameID, new ChessMove(start, end, promo));
            }
            case "resign" -> {
                if (currentGameID == null) {
                    System.out.println("Not connected to a game.");
                    break;
                }
                System.out.print("Are you sure you want to resign? (yes/no): ");
                String confirm = scanner.nextLine().trim().toLowerCase();
                if (confirm.equals("yes") || confirm.equals("y")) {
                    facade.resignGame(authToken, currentGameID);
                } else {
                    System.out.println("Resign cancelled.");
                }
            }

            case "highlight" -> {
                if (tokens.length != 2) {
                    System.out.println("Expected: highlight <SQUARE> (ex. highlight e2).");
                    break;
                }
                if (currentGame == null) {
                    System.out.println("No game loaded yet.");
                    break;
                }
                ChessPosition pos = parseSquare(tokens[1]);
                if (pos == null) {
                    System.out.println("Invalid square. Use column a-h and row 1-8 (ex. e2).");
                    break;
                }
                ChessPiece piece = currentGame.getBoard().getPiece(pos);
                if (piece == null) {
                    System.out.println("No piece on " + tokens[1] + ".");
                    break;
                }
                var legalMoves = currentGame.validMoves(pos);
                DrawBoard.draw(currentGame.getBoard(), playerColor, pos, legalMoves);
            }
            default -> {
                System.out.println("Unknown command.");
                printGameplayHelp();
            }

        }
    }

    private void printGameplayHelp() {
        System.out.println("redraw - redraw the chess board");
        System.out.println("leave - leave the current game");
        System.out.println("move <FROM> <TO> [PROMOTION] - make a move (ex move e2 e4)");
        System.out.println("resign - forfeit the game");
        System.out.println("highlight <SQUARE> - highlight legal moves (ex highlight e2)");
        System.out.println("help - show possible commands");


    }

    private ChessPosition parseSquare(String square) {
        if (square == null || square.length() != 2) {
            return null;
        }
        char colChar = square.charAt(0);
        char rowChar = square.charAt(1);
        if (colChar < 'a' || colChar > 'h' || rowChar < '1' || rowChar > '8') {
            return null;
        }
        int col = colChar - 'a' + 1;
        int row = rowChar - '1' + 1;
        return new ChessPosition(row, col);
    }

    private ChessPiece.PieceType parsePromotion(String promo) {
        return switch (promo) {
            case "q", "queen" -> ChessPiece.PieceType.QUEEN;
            case "r", "rook" -> ChessPiece.PieceType.ROOK;
            case "b", "bishop" -> ChessPiece.PieceType.BISHOP;
            case "n", "knight" -> ChessPiece.PieceType.KNIGHT;
            default -> null;
        };
    }
}
