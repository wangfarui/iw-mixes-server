package com.itwray.iw.external.remoteshare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class RemoteShareBinaryStoreTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void deliversCompletedCiphertextOnlyToTheOtherDeviceAndDeletesItAfterClaim() throws Exception {
        Instant start = Instant.now();
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(start);
        RemoteShareSessionService sessions = new RemoteShareSessionService(clock, 3600);
        RemoteShareSessionService.JoinedDevice sender = sessions.create("binary-room", "token");
        RemoteShareSessionService.JoinedDevice receiver = sessions.join("binary-room", "token");
        RemoteShareBinaryStore store = spy(new RemoteShareBinaryStore(temporaryDirectory, sessions, 10 * 1024 * 1024L, 30 * 1024 * 1024L, 1024L * 1024 * 1024));
        doNothing().when(store).checkFreeSpace();

        store.begin("binary-room", sender.capability(), "item-1", 6, 2, "encrypted-manifest");
        store.appendChunk("binary-room", sender.capability(), "item-1", 0, new ByteArrayInputStream(new byte[]{1, 2, 3}), 3);
        when(clock.instant()).thenReturn(start.plusSeconds(30));
        assertThrows(RemoteShareBinaryStore.NotReadyException.class,
                () -> store.complete("binary-room", sender.capability(), "item-1"));
        assertEquals(receiver.expiresAt(), sessions.state("binary-room", sender.capability()).expiresAt());

        store.appendChunk("binary-room", sender.capability(), "item-1", 1, new ByteArrayInputStream(new byte[]{4, 5, 6}), 3);
        store.complete("binary-room", sender.capability(), "item-1");
        assertEquals(start.plusSeconds(3630), sessions.state("binary-room", receiver.capability()).expiresAt());

        when(clock.instant()).thenReturn(start.plusSeconds(60));
        store.complete("binary-room", sender.capability(), "item-1");
        assertEquals(start.plusSeconds(3630), sessions.state("binary-room", receiver.capability()).expiresAt());

        assertEquals(List.of("item-1"), store.pendingFor("binary-room", receiver.capability()).stream().map(RemoteShareBinaryStore.PendingBinary::itemId).toList());
        assertEquals(List.of(), store.pendingFor("binary-room", sender.capability()));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(store.receiverChunk("binary-room", receiver.capability(), "item-1", 0)));
        store.receipt("binary-room", receiver.capability(), "item-1");
        assertEquals(start.plusSeconds(3660), sessions.state("binary-room", sender.capability()).expiresAt());
        assertEquals(0, store.pendingFor("binary-room", receiver.capability()).size());
    }

    @Test
    void rejectsItemsBeyondPerFileLimitBeforeWriting() {
        RemoteShareSessionService sessions = new RemoteShareSessionService(Clock.systemUTC(), 1800);
        RemoteShareSessionService.JoinedDevice sender = sessions.create("limit-room", "token");
        RemoteShareBinaryStore store = new RemoteShareBinaryStore(temporaryDirectory, sessions, 10, 30, 100);

        assertThrows(RemoteShareBinaryStore.ItemLimitExceededException.class,
                () -> store.begin("limit-room", sender.capability(), "too-large", 39, 1, "manifest"));
    }
}
