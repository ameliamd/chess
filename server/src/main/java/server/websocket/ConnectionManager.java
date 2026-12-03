package server.websocket;

import com.google.gson.Gson;
import org.eclipse.jetty.websocket.api.Session;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionManager {
    private final Map<Integer, Set<Session>> games = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public void add(int gameID, Session session) {
        games.computeIfAbsent(gameID, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void remove(int gameID, Session session) {
        Set<Session> sessions = games.get(gameID);
        if (sessions != null) {
            sessions.remove(session);
        }
    }

    public void broadcast(int gameID, ServerMessage message) {
        broadcast(gameID, null, message);
    }

    public void broadcast(int gameID, Session excludeSession, ServerMessage message) {
        Set<Session> sessions = games.get(gameID);
        if (sessions == null) {
            return;
        }

        String msg = gson.toJson(message);
        for (Session session : sessions) {
            if (session.equals(excludeSession)) {
                continue;
            }
            if (!session.isOpen()) {
                sessions.remove(session);
                continue;
            }
            try {
                session.getRemote().sendString(msg);
            } catch (IOException ex) {
                sessions.remove(session);
            }
        }
    }

    public void sendToSession(Session session, ServerMessage message) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.getRemote().sendString(gson.toJson(message));
        } catch (IOException ignored) {
            //ignore----dead sessions are cleaned up on broadcast
        }
    }
}
