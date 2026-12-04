package client.websocket;


import chess.ChessMove;
import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;

public class WebsocketCommunicator extends Endpoint {
    private final Session session;
    private final Gson gson = new Gson();

    public WebsocketCommunicator(String serverUrl, ServerMessageObserver observer) throws Exception {
        String wsUrl = serverUrl.replace("http", "ws") + "/ws";
        URI uri = new URI(wsUrl);

        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        this.session = container.connectToServer(this, uri);
        this.session.addMessageHandler(new MessageHandler.Whole<String>() {
            @Override
            public void onMessage(String message) {
                ServerMessage base = gson.fromJson(message, ServerMessage.class);
                ServerMessage fullMessage = switch (base.getServerMessageType()) {
                    case LOAD_GAME -> gson.fromJson(message, LoadGameMessage.class);
                    case ERROR -> gson.fromJson(message, ErrorMessage.class);
                    case NOTIFICATION -> gson.fromJson(message, NotificationMessage.class);
                };
                observer.notify(fullMessage);
            }
        });
    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig){

    }

    public void connect(String authToken, int gameID) throws IOException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID));
    }

    public void makeMove(String authToken, int gameID, ChessMove move) throws IOException{
        sendCommand(new MakeMoveCommand(authToken, gameID, move));
    }

    public void leave(String authToken, int gameID) throws IOException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID));
    }

    public void resign(String authToken, int gameID) throws IOException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, gameID));
    }

    public void close() throws IOException{
        if(session != null && session.isOpen()) {
            session.close();
        }
    }

    private void sendCommand(UserGameCommand command) throws IOException{
        this.session.getBasicRemote().sendText(gson.toJson(command));
    }
}
