package com.lsb.hrms.checkin.zk;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the attendance log of a ZKTeco terminal over TCP (port 4370), read-only: it connects, asks for
 * the record count and the attendance records, and disconnects. It never clears, changes or disables
 * anything on the terminal.
 *
 * <p>Protocol (as in the open-source pyzk library): every TCP packet is "PP\x82}" + 4-byte length, then
 * command (2), checksum (2), session (2), reply number (2) and data, all little endian.
 */
public final class ZkClient implements Closeable {

    /** One punch read from the terminal: the enrolment ID typed on it and the time it shows. */
    public record Punch(String userId, LocalDateTime time, int punch) {
    }

    private static final int CMD_CONNECT = 1000;
    private static final int CMD_EXIT = 1001;
    private static final int CMD_AUTH = 1102;
    private static final int CMD_GET_FREE_SIZES = 50;
    private static final int CMD_ATTLOG_RRQ = 13;
    private static final int CMD_PREPARE_DATA = 1500;
    private static final int CMD_DATA = 1501;
    private static final int CMD_FREE_DATA = 1502;
    private static final int CMD_PREPARE_BUFFER = 1503;
    private static final int CMD_READ_BUFFER = 1504;
    private static final int CMD_ACK_OK = 2000;
    private static final int CMD_ACK_UNAUTH = 2005;
    private static final int MAX_CHUNK = 0xFFC0;
    private static final int USHRT_MAX = 65535;
    /** No terminal log is this big; a larger length means the stream is not what we expect. */
    private static final int MAX_PACKET = 16 * 1024 * 1024;

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private int session;
    private int reply = USHRT_MAX - 1;

    /** Response of the last command. */
    private int respCmd;
    private byte[] respData = new byte[0];

    private ZkClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = socket.getOutputStream();
    }

    /**
     * Connects and signs in (comm key 0 unless the terminal has one set).
     *
     * @param timeoutMs connect timeout and the longest wait for any answer
     */
    public static ZkClient connect(String host, int port, int commKey, int timeoutMs) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            ZkClient c = new ZkClient(s);
            c.command(CMD_CONNECT, new byte[0]);
            c.session = c.lastSession;
            if (c.respCmd == CMD_ACK_UNAUTH) {
                c.command(CMD_AUTH, commKey(commKey, c.session));
            }
            if (c.respCmd != CMD_ACK_OK) throw new IOException("The terminal refused the connection (code " + c.respCmd + ").");
            return c;
        } catch (IOException e) {
            s.close();
            throw e;
        }
    }

    /** All attendance records on the terminal, oldest first as the terminal stores them. */
    public List<Punch> attendance() throws IOException {
        int records = recordCount();
        List<Punch> out = new ArrayList<>();
        if (records == 0) return out;
        byte[] data = readWithBuffer(CMD_ATTLOG_RRQ);
        if (data.length < 4) return out;
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int total = b.getInt();
        int size = total / records;
        if (size != 8 && size != 16 && size != 40) {
            throw new IOException("Unexpected record size " + size + " (" + total + " bytes for " + records + " records).");
        }
        while (b.remaining() >= size) {
            byte[] r = new byte[size];
            b.get(r);
            ByteBuffer rb = ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN);
            String user;
            LocalDateTime time;
            int punch;
            if (size == 8) {
                user = String.valueOf(rb.getShort(0) & 0xFFFF);
                time = decodeTime(rb.getInt(3));
                punch = r[7] & 0xFF;
            } else if (size == 16) {
                user = String.valueOf(rb.getInt(0) & 0xFFFFFFFFL);
                time = decodeTime(rb.getInt(4));
                punch = r[9] & 0xFF;
            } else {
                user = cString(r, 2, 24);
                time = decodeTime(rb.getInt(27));
                punch = r[31] & 0xFF;
            }
            if (time != null && !user.isEmpty()) out.add(new Punch(user, time, punch));
        }
        return out;
    }

    @Override
    public void close() {
        try {
            command(CMD_EXIT, new byte[0]);
        } catch (IOException ignored) {
            // the terminal may already have dropped the connection
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // nothing more to do
        }
    }

    // ------------------------------------------------------------------ protocol

    private int recordCount() throws IOException {
        command(CMD_GET_FREE_SIZES, new byte[0]);
        if (respCmd != CMD_ACK_OK || respData.length < 80) throw new IOException("The terminal did not report its record count.");
        return ByteBuffer.wrap(respData).order(ByteOrder.LITTLE_ENDIAN).getInt(32); // fields[8]
    }

    private byte[] readWithBuffer(int command) throws IOException {
        ByteBuffer req = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN);
        req.put((byte) 1).putShort((short) command).putInt(0).putInt(0);
        command(CMD_PREPARE_BUFFER, req.array());
        if (respCmd == CMD_DATA) return respData; // small: the data came with the answer
        if (respCmd != CMD_ACK_OK || respData.length < 5) throw new IOException("The terminal did not prepare its records (code " + respCmd + ").");
        int size = ByteBuffer.wrap(respData, 1, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (size < 0 || size > MAX_PACKET) throw new IOException("The terminal reported an impossible size.");
        ByteArrayOutputStream all = new ByteArrayOutputStream(size);
        for (int start = 0; start < size; start += MAX_CHUNK) {
            all.write(readChunk(start, Math.min(MAX_CHUNK, size - start)));
        }
        command(CMD_FREE_DATA, new byte[0]);
        return all.toByteArray();
    }

    private byte[] readChunk(int start, int size) throws IOException {
        ByteBuffer req = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(start).putInt(size);
        command(CMD_READ_BUFFER, req.array());
        if (respCmd == CMD_DATA) return respData;
        if (respCmd != CMD_PREPARE_DATA) throw new IOException("The terminal did not send records (code " + respCmd + ").");
        int total = ByteBuffer.wrap(respData, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        ByteArrayOutputStream chunk = new ByteArrayOutputStream(Math.max(total, 0));
        // data packets until we have it all, then an ACK_OK
        while (chunk.size() < total) {
            receive();
            if (respCmd != CMD_DATA) throw new IOException("The terminal stopped sending records (code " + respCmd + ").");
            chunk.write(respData);
        }
        receive();
        return chunk.toByteArray();
    }

    private int lastSession;

    /** Sends a command and reads its answer into respCmd / respData. */
    private void command(int cmd, byte[] data) throws IOException {
        reply = (reply + 1) % USHRT_MAX;
        ByteBuffer body = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        body.putShort((short) cmd).putShort((short) 0).putShort((short) session).putShort((short) reply).put(data);
        byte[] packet = body.array();
        int sum = checksum(packet);
        packet[2] = (byte) sum;
        packet[3] = (byte) (sum >> 8);
        ByteBuffer top = ByteBuffer.allocate(8 + packet.length).order(ByteOrder.LITTLE_ENDIAN);
        top.put(new byte[]{0x50, 0x50, (byte) 0x82, 0x7D}).putInt(packet.length).put(packet);
        out.write(top.array());
        out.flush();
        receive();
    }

    /** Reads one framed packet. */
    private void receive() throws IOException {
        byte[] head = new byte[8];
        in.readFully(head);
        if (head[0] != 0x50 || head[1] != 0x50 || head[2] != (byte) 0x82 || head[3] != 0x7D) {
            throw new IOException("This does not look like a ZKTeco terminal.");
        }
        int len = ByteBuffer.wrap(head, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (len < 8 || len > MAX_PACKET) throw new IOException("The terminal sent a broken packet.");
        byte[] p = new byte[len];
        in.readFully(p);
        ByteBuffer b = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);
        respCmd = b.getShort(0) & 0xFFFF;
        lastSession = b.getShort(4) & 0xFFFF;
        respData = java.util.Arrays.copyOfRange(p, 8, len);
    }

    static int checksum(byte[] p) {
        long sum = 0;
        int i = 0;
        for (; i + 1 < p.length; i += 2) {
            sum += (p[i] & 0xFF) | ((p[i + 1] & 0xFF) << 8);
            if (sum > USHRT_MAX) sum -= USHRT_MAX;
        }
        if (i < p.length) sum += p[p.length - 1] & 0xFF;
        while (sum > USHRT_MAX) sum -= USHRT_MAX;
        // 16-bit one's complement (checked against a real F09/ID terminal)
        return (int) (~sum & 0xFFFF);
    }

    /** The scrambled comm key a terminal with a password asks for (pyzk make_commkey, ticks 50). */
    static byte[] commKey(int key, int session) {
        long k = 0;
        for (int i = 0; i < 32; i++) {
            k = (key & (1L << i)) != 0 ? (k << 1 | 1) : k << 1;
        }
        k = (k + session) & 0xFFFFFFFFL;
        byte[] b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) k).array();
        b[0] ^= 'Z';
        b[1] ^= 'K';
        b[2] ^= 'S';
        b[3] ^= 'O';
        // swap the two 16-bit halves
        byte[] s = {b[2], b[3], b[0], b[1]};
        byte t = 50;
        return new byte[]{(byte) (s[0] ^ t), (byte) (s[1] ^ t), t, (byte) (s[3] ^ t)};
    }

    /** The terminal packs date and time into one number of seconds-like units. */
    static LocalDateTime decodeTime(int raw) {
        long t = raw & 0xFFFFFFFFL;
        int second = (int) (t % 60);
        t /= 60;
        int minute = (int) (t % 60);
        t /= 60;
        int hour = (int) (t % 24);
        t /= 24;
        int day = (int) (t % 31) + 1;
        t /= 31;
        int month = (int) (t % 12) + 1;
        t /= 12;
        int year = (int) t + 2000;
        try {
            return LocalDateTime.of(year, month, day, hour, minute, second);
        } catch (Exception e) {
            return null; // e.g. 31 February on a terminal with a broken clock
        }
    }

    private static String cString(byte[] r, int from, int len) {
        int end = from;
        while (end < from + len && r[end] != 0) end++;
        return new String(r, from, end - from, StandardCharsets.US_ASCII).trim();
    }
}
