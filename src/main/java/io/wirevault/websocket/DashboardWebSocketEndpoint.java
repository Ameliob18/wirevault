package io.wirevault.websocket;

import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.inject.Inject;

@WebSocket(path = "/v1/dashboard/feed")
public class DashboardWebSocketEndpoint {

    @Inject
    DashboardBroadcaster broadcaster;

    @OnOpen
    public String onOpen(WebSocketConnection connection) {
        broadcaster.registerConnection(connection);
        return "{\"status\":\"connected\",\"message\":\"WireVault live feed active\"}";
    }

    @OnClose
    public void onClose(WebSocketConnection connection) {
        broadcaster.unregisterConnection(connection);
    }
}
