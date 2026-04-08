package io.wirevault.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.wirevault.domain.WebhookLedgerEntry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class DashboardBroadcaster {

    private static final Logger LOG = Logger.getLogger(DashboardBroadcaster.class);

    private final Set<WebSocketConnection> connections = ConcurrentHashMap.newKeySet();

    @Inject
    ObjectMapper objectMapper;

    public void registerConnection(WebSocketConnection connection) {
        connections.add(connection);
    }

    public void unregisterConnection(WebSocketConnection connection) {
        connections.remove(connection);
    }

    public void broadcast(WebhookLedgerEntry entry) {
        if (connections.isEmpty()) return;

        try {
            String message = objectMapper.writeValueAsString(entry);
            connections.forEach(conn -> {
                if (conn.isOpen()) {
                    conn.sendTextAndAwait(message);
                }
            });
        } catch (Exception e) {
            LOG.warnf("Failed to broadcast webhook event: %s", e.getMessage());
        }
    }
}
