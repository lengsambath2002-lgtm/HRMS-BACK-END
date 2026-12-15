package com.lsb.hrms.checkin.zk;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ZkClientTest {

    @Test
    void connectPacketChecksumMatchesWhatTerminalsAccept() {
        // CMD_CONNECT (1000), checksum placeholder, session 0, reply 0: a real F09/ID answered 0xFC17 only
        byte[] p = {(byte) 0xE8, 0x03, 0, 0, 0, 0, 0, 0};
        assertEquals(0xFC17, ZkClient.checksum(p));
    }

    @Test
    void decodesTerminalTime() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 14, 8, 22, 27);
        long raw = ((((long) (t.getYear() - 2000) * 12 + (t.getMonthValue() - 1)) * 31 + (t.getDayOfMonth() - 1)) * 24
                + t.getHour()) * 60 * 60 + t.getMinute() * 60L + t.getSecond();
        assertEquals(t, ZkClient.decodeTime((int) raw));
    }

    @Test
    void impossibleDateIsDropped() {
        // 31 February 2026
        long raw = (((26L * 12 + 1) * 31 + 30) * 24) * 3600;
        assertNull(ZkClient.decodeTime((int) raw));
    }
}
