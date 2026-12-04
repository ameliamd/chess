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
        if(auth == null){
            connections.sendToSession(session, new ErrorMessage("Error: Unauthorized"));
            return;
        }

        if(command.getGameID() == null)
        {
            connections.sendToSession(session, new ErrorMessage("Error: Invalid game ID"));
            return;
        }

        GameData gameData = gameDAO.getGame(command.getGameID());
        if(gameData == null){
            connections.sendToSession(session, new ErrorMessage("Error: Game not found"));
            return;
        }

        connections.add(command.getGameID(), session);
        connections.sendToSession(session, new LoadGameMessage(gameData.game()));

        String username = auth.username();
        String role;
        if (username.equals(gameData.whiteUsername())){
            role = "as white";
        } else if(username.equals(gameData.blackUsername())){
            role = "as black";
        } else{
            role = "as an observer";
        }

        String note = username + " joined the game " + role;
        connections.broadcast(command.getGameID(), session, new NotificationMessage(note));
    }

    private void makeMove(Session session, MakeMoveCommand command) {

    }

    private void leave(Session session, UserGameCommand command) {

    }

    private void resign(Session session, UserGameCommand command) {

    }

}
