package server.websocket;

import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import org.eclipse.jetty.websocket.api.Session;
import org.jetbrains.annotations.NotNull;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import dataaccess.DataAccessException;
import model.AuthData;
import model.GameData;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import chess.InvalidMoveException;

import javax.xml.crypto.Data;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {
    private final ConnectionManager connections = new ConnectionManager();
    private final Gson gson = new Gson();
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    @Override
    public void handleConnect(@NotNull WsConnectContext ctx) {
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(@NotNull WsMessageContext ctx) {
        Session session = ctx.session;
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
            if (command == null || command.getCommandType() == null) {
                connections.sendToSession(session, new ErrorMessage("Error: Invalid command"));
                return;
            }
            switch (command.getCommandType()) {
                case CONNECT -> connect(session, command);
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
                    makeMove(session, moveCommand);
                }

                case LEAVE -> leave(session, command);
                case RESIGN -> resign(session, command);
            }
        } catch (Exception ex) {
            connections.sendToSession(session, new ErrorMessage("Error: " + ex.getMessage()));
        }
    }

    @Override
    public void handleClose(@NotNull WsCloseContext ctx) {

    }

    private void connect(Session session, UserGameCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Unauthorized"));
            return;
        }

        if (command.getGameID() == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid game ID"));
            return;
        }

        GameData gameData = gameDAO.getGame(command.getGameID());
        if (gameData == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Game not found"));
            return;
        }

        connections.add(command.getGameID(), session);
        connections.sendToSession(session, new LoadGameMessage(gameData.game()));

        String username = auth.username();
        String role;
        if (username.equals(gameData.whiteUsername())) {
            role = "as white";
        } else if (username.equals(gameData.blackUsername())) {
            role = "as black";
        } else {
            role = "as an observer";
        }

        String note = username + " joined the game " + role;
        connections.broadcast(command.getGameID(), session, new NotificationMessage(note));
    }

    private void makeMove(Session session, MakeMoveCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Unauthorized"));
            return;
        }

        if (command.getGameID() == null || command.getMove() == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid move command"));
            return;
        }

        GameData gameData = gameDAO.getGame(command.getGameID());
        if (gameData == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Game not found"));
            return;
        }

        ChessGame game = gameData.game();
        if (game.isGameOver()) {
            connections.sendToSession(session, new ErrorMessage("Error: Game is already over"));
            return;
        }

        String username = auth.username();
        ChessGame.TeamColor playerColor;
        if (username.equals(gameData.whiteUsername())) {
            playerColor = ChessGame.TeamColor.WHITE;
        } else if (username.equals(gameData.blackUsername())) {
            playerColor = ChessGame.TeamColor.BLACK;
        } else {
            connections.sendToSession(session, new ErrorMessage("Error: Observers cannot make moves"));
            return;
        }

        if (game.getTeamTurn() != playerColor) {
            connections.sendToSession(session, new ErrorMessage("Error: It is not your turn"));
            return;
        }

        try {
            game.makeMove(command.getMove());
        } catch (InvalidMoveException ex) {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid move"));
            return;
        }

        ChessGame.TeamColor opponentColor = (playerColor == ChessGame.TeamColor.WHITE)
                ? ChessGame.TeamColor.BLACK
                : ChessGame.TeamColor.WHITE;
        String opponentUsername = (opponentColor == ChessGame.TeamColor.WHITE)
                ? gameData.whiteUsername()
                : gameData.blackUsername();

        String statusNotification = null;
        if (game.isInCheckmate(opponentColor)) {
            game.setGameOver(true);
            statusNotification = opponentUsername + " is in checkmate";
        } else if (game.isInStalemate(opponentColor)) {
            game.setGameOver(true);
            statusNotification = opponentUsername + " is in stalemate";
        } else if (game.isInCheck(opponentColor)) {
            statusNotification = opponentUsername + " is in check";
        }

        gameDAO.updateGame(gameData);

        connections.broadcast(command.getGameID(), new LoadGameMessage(game));
        String moveNote = username + " moved " + formatMove(command.getMove());
        connections.broadcast(command.getGameID(), session, new NotificationMessage(moveNote));

        if (statusNotification != null) {
            connections.broadcast(command.getGameID(), new NotificationMessage(statusNotification));
        }

    }

    private String formatMove(ChessMove move) {
        return formatPosition(move.getStartPosition()) + " to " + formatPosition(move.getEndPosition());
    }

    private String formatPosition(ChessPosition pos) {
        char col = (char) ('a' + pos.getColumn() - 1);
        return "" + col + pos.getRow();
    }

    private void leave(Session session, UserGameCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Unauthorized"));
            return;
        }

        if (command.getGameID() == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid game ID"));
            return;
        }

        GameData gameData = gameDAO.getGame(command.getGameID());
        if (gameData == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Game not found"));
            return;
        }

        String username = auth.username();
        if (username.equals(gameData.whiteUsername())) {
            GameData updated = new GameData(
                    gameData.gameID(),
                    null,
                    gameData.blackUsername(),
                    gameData.gameName(),
                    gameData.game()
            );
            gameDAO.updateGame(updated);
        } else if (username.equals(gameData.blackUsername())) {
            GameData updated = new GameData(
                    gameData.gameID(),
                    gameData.whiteUsername(),
                    null,
                    gameData.gameName(),
                    gameData.game()
            );
            gameDAO.updateGame(updated);
        }

        connections.remove(command.getGameID(), session);
        String note = username + " left the game";
        connections.broadcast(command.getGameID(), session, new NotificationMessage(note));

    }

    private void resign(Session session, UserGameCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Unauthorized"));
            return;
        }

        if (command.getGameID() == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid game ID"));
            return;
        }

        GameData gameData = gameDAO.getGame(command.getGameID());
        if (gameData == null) {
            connections.sendToSession(session, new ErrorMessage("Error: Game not found"));
            return;
        }

        String username = auth.username();
        if (!username.equals(gameData.whiteUsername()) && !username.equals(gameData.blackUsername())) {
            connections.sendToSession(session, new ErrorMessage("Error: Observers cannot resign"));
            return;
        }

        ChessGame game = gameData.game();
        if (game.isGameOver()) {
            connections.sendToSession(session, new ErrorMessage("Error: Game is already over"));
            return;
        }

        game.setGameOver(true);
        gameDAO.updateGame(gameData);

        String note = username + " resigned from the game";
        connections.broadcast(command.getGameID(), new NotificationMessage(note));

    }

}
