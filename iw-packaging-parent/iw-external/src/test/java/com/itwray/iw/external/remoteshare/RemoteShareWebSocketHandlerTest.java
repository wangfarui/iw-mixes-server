package com.itwray.iw.external.remoteshare;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itwray.iw.external.handler.RemoteShareWebSocketHandler;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RemoteShareWebSocketHandlerTest {

    @Test
    void renewsOnlyWhenTextIsRelayedToAnOpenPeer() throws Exception {
        Instant start = Instant.parse("2026-07-28T00:00:00Z");
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(start);
        RemoteShareSessionService sessions = new RemoteShareSessionService(clock, 3600);
        RemoteShareWebSocketHandler handler = new RemoteShareWebSocketHandler(sessions, new ObjectMapper());
        RemoteShareSessionService.JoinedDevice sender = sessions.create("room", "token");
        RemoteShareSessionService.JoinedDevice receiver = sessions.join("room", "token");
        WebSocketSession senderSocket = socket(sender.capability());
        handler.afterConnectionEstablished(senderSocket);

        when(clock.instant()).thenReturn(start.plusSeconds(60));
        TextMessage text = new TextMessage("""
                {"type":"relay-text","ciphertext":"encrypted-text"}
                """);
        handler.handleMessage(senderSocket, text);
        assertEquals(sender.expiresAt(), sessions.state("room", sender.capability()).expiresAt());

        WebSocketSession receiverSocket = socket(receiver.capability());
        handler.afterConnectionEstablished(receiverSocket);
        TextMessage candidate = new TextMessage("""
                {"type":"candidate","candidate":{}}
                """);
        handler.handleMessage(senderSocket, candidate);
        assertEquals(sender.expiresAt(), sessions.state("room", receiver.capability()).expiresAt());

        handler.handleMessage(senderSocket, text);
        verify(receiverSocket).sendMessage(text);
        assertEquals(start.plusSeconds(3660), sessions.state("room", receiver.capability()).expiresAt());
    }

    private WebSocketSession socket(String capability) {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getUri()).thenReturn(URI.create("ws://localhost/wb/remote-share?room=room&capability=" + capability));
        when(socket.getAttributes()).thenReturn(new HashMap<>());
        when(socket.isOpen()).thenReturn(true);
        return socket;
    }
}
