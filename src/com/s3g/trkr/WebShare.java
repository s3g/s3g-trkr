package com.s3g.trkr;

import android.content.res.AssetManager;
import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Local browser file transfer with a pairing code. */
final class WebShare implements AutoCloseable {
    static final int PORT = 37354;
    static final long WAV_LIMIT = 14L * 1024 * 1024;
    private static final long ARCHIVE_LIMIT = 64L * 1024 * 1024, INBOX_LIMIT = 256L * 1024 * 1024;
    private static final int INBOX_FILES = 64;
    private static final SecureRandom RANDOM = new SecureRandom();

    interface Download {
        void write(String name, OutputStream output) throws IOException;
    }

    interface Recordings {
        List<Recording> list(SharedFolder folder) throws IOException;
    }

    interface OpenRecording {
        InputStream open() throws IOException;
    }

    static final class Recording {
        final String name;
        final long bytes;
        final OpenRecording source;

        Recording(String name, long bytes, OpenRecording source) {
            this.name = name;
            this.bytes = bytes;
            this.source = source;
        }
    }

    private static final class RecordingTicket {
        final Recording recording;
        final long expires;

        RecordingTicket(Recording recording, long expires) {
            this.recording = recording;
            this.expires = expires;
        }
    }

    static final class Received {
        final File file;
        final String name, folder, uploadId;
        final long bytes;

        Received(File file, String name, String folder, String uploadId, long bytes) {
            this.file = file;
            this.name = name;
            this.folder = folder;
            this.uploadId = uploadId;
            this.bytes = bytes;
        }

        boolean wav() { return name.toLowerCase(Locale.ROOT).endsWith(".wav"); }
        boolean workbook() { return name.toLowerCase(Locale.ROOT).endsWith(".xlsx"); }
        String label() { return folder.isEmpty() ? name : name + "  ·  " + folder; }
    }

    final String code = String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100_000_000));
    private final String token = UUID.randomUUID().toString();
    private final File cache;
    private final Download download;
    private final Recordings recordings;
    private final Map<String, RecordingTicket> recordingTickets = new HashMap<>();
    private final Map<String, byte[]> assets = new HashMap<>();
    private final List<Received> inbox = new ArrayList<>();
    // Accessed under the upload semaphore, including when moving a staged inbox.
    private final Set<String> savedUploads = new HashSet<>();
    private volatile SharedFolder folder;
    private final Semaphore uploading = new Semaphore(1), downloading = new Semaphore(1);
    private final ServerSocket server;
    final boolean wifi;
    private final String authority;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor clients = new ThreadPoolExecutor(3, 3, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(4), task -> new Thread(task, "TRKR share client"));
    private volatile boolean closed;
    private long pairAfter, inboxBytes;

    WebShare(AssetManager source, File cache, InetAddress address, Download download,
             Recordings recordings, SharedFolder folder) throws IOException {
        this.folder = folder;
        this.cache = cache;
        this.download = download;
        this.recordings = recordings;
        wifi = !address.isLoopbackAddress();
        authority = address.getHostAddress() + ":" + PORT;
        assets.put("/", asset(source, "index.html"));
        assets.put("/style.css", asset(source, "style.css"));
        assets.put("/share.js", asset(source, "share.js"));
        server = new ServerSocket();
        try {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(address, PORT), 4);
        } catch (IOException failure) {
            server.close();
            throw failure;
        }
        new Thread(this::listen, "TRKR share listener").start();
    }

    String url() { return "http://" + authority + "/"; }

    synchronized List<Received> received() {
        return new ArrayList<>(inbox);
    }

    synchronized void discard(Received entry) {
        if (inbox.remove(entry)) {
            entry.file.delete();
            inboxBytes -= entry.bytes;
        }
    }

    synchronized void clearInbox() {
        for (Received entry : inbox) entry.file.delete();
        inbox.clear();
        inboxBytes = 0;
    }

    void useFolder(SharedFolder destination) {
        uploading.acquireUninterruptibly();
        try {
            folder = destination;
            for (Received entry : received()) {
                if (closed) return;
                try {
                    folder.save(entry.file, entry.name, entry.folder);
                    rememberSaved(entry.uploadId);
                    discard(entry);
                } catch (IOException | RuntimeException unavailable) {
                    Log.w("TRKR", "Could not move a received file to the TRKR folder", unavailable);
                }
            }
        } finally {
            uploading.release();
        }
    }

    private void rememberSaved(String uploadId) {
        if (!uploadId.isEmpty()) savedUploads.add(uploadId);
    }

    private void listen() {
        while (!closed) {
            try {
                Socket socket = server.accept();
                synchronized (this) {
                    if (closed) {
                        closeSocket(socket);
                        return;
                    }
                    sockets.add(socket);
                    try {
                        clients.execute(() -> {
                            try { serve(socket); }
                            finally { sockets.remove(socket); }
                        });
                    } catch (RejectedExecutionException busy) {
                        sockets.remove(socket);
                        closeSocket(socket);
                    }
                }
            } catch (IOException stopped) { break; }
        }
    }

    private void serve(Socket socket) {
        try (Socket client = socket; InputStream in = new BufferedInputStream(client.getInputStream());
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(client.getOutputStream()))) {
            client.setSoTimeout(2500);
            String[] request = line(in).split(" ");
            if (request.length != 3 || !request[2].equals("HTTP/1.1")) return;
            Map<String, String> headers = new HashMap<>();
            for (int i = 0; ; ++i) {
                String header = line(in);
                if (header.isEmpty()) break;
                int separator = header.indexOf(':');
                if (i == 32 || separator < 1) return;
                String key = header.substring(0, separator).toLowerCase(Locale.ROOT);
                if (headers.putIfAbsent(key, header.substring(separator + 1).trim()) != null) return;
            }
            String host = headers.getOrDefault("host", "");
            String origin = headers.get("origin");
            boolean allowedHost = wifi ? authority.equals(host) : host.matches("(127\\.0\\.0\\.1|localhost)(:[0-9]{1,5})?");
            if (!allowedHost || (origin != null && !origin.equals("http://" + host))) {
                respond(out, "403 Forbidden", "Open the web sharing address shown on the Thor.");
                return;
            }

            String method = request[0], path = request[1];
            if (method.equals("GET") && assets.containsKey(path)) {
                String type = path.equals("/") ? "text/html" : path.endsWith(".css") ? "text/css" : "text/javascript";
                byte[] body = assets.get(path);
                headers(out, "200 OK", type + "; charset=utf-8", body.length, null);
                out.write(body);
                out.flush();
            } else if (method.equals("POST") && path.equals("/pair") && origin != null) {
                if (pair(headers.get("x-trkr-code"))) respond(out, "200 OK", token);
                else respond(out, "403 Forbidden", "Enter the pairing code shown on the Thor.");
            } else if (method.equals("GET") && path.startsWith("/recording/")) {
                sendRecording(out, path.substring("/recording/".length()));
            } else if (path.equals("/session") || path.equals("/upload") || path.equals("/recordings")
                    || path.startsWith("/download/")) {
                if (closed || !equal(token, headers.get("x-trkr-token"))) {
                    respond(out, "401 Unauthorized", "Pair with TRKR to transfer files.");
                } else if (method.equals("GET") && path.equals("/session")) {
                    respond(out, "200 OK", "");
                } else if (method.equals("GET") && path.startsWith("/download/")) {
                    sendFile(out, path.substring("/download/".length()));
                } else if (path.equals("/recordings") && (method.equals("GET") || method.equals("POST") && origin != null)) {
                    listRecordings(out, method.equals("POST"), headers.get("x-trkr-recording"));
                } else if (method.equals("POST") && path.equals("/upload") && origin != null) {
                    receiveFile(client, in, out, headers);
                } else respond(out, "404 Not Found", "");
            } else respond(out, "404 Not Found", "");
        } catch (IOException disconnected) {
            // Closing sharing or losing the connection interrupts open transfers.
        }
    }

    private void listRecordings(DataOutputStream out, boolean selecting, String requested) throws IOException {
        String name = null;
        if (selecting) {
            try {
                if (requested != null) name = URLDecoder.decode(requested, "UTF-8");
            } catch (IllegalArgumentException invalid) {
                respond(out, "400 Bad Request", "Invalid recording name.");
                return;
            }
        }
        List<Recording> available;
        try { available = recordings.list(folder); }
        catch (IOException | SecurityException failure) {
            respond(out, "500 Internal Server Error", "Could not read Recordings. Check the TRKR folder.");
            return;
        }
        List<String> names = new ArrayList<>();
        for (Recording recording : available) {
            if (recording.name.chars().anyMatch(Character::isISOControl)) continue;
            if (!selecting) names.add(recording.name);
            else if (recording.name.equals(name)) {
                String ticket = grantRecording(recording);
                if (ticket == null) respond(out, "409 Conflict", "Could not prepare another recording download. Try again.");
                else respond(out, "200 OK", "/recording/" + ticket);
                return;
            }
        }
        if (selecting) respond(out, "404 Not Found", "Recording unavailable. Refresh the list and try again.");
        else respond(out, "200 OK", String.join("\n", names));
    }

    private synchronized String grantRecording(Recording recording) {
        long now = SystemClock.elapsedRealtime();
        recordingTickets.values().removeIf(ticket -> ticket.expires <= now);
        if (closed || recordingTickets.size() >= 16) return null;
        String key = UUID.randomUUID().toString();
        recordingTickets.put(key, new RecordingTicket(recording, now + 30_000));
        return key;
    }

    private void sendRecording(DataOutputStream out, String key) throws IOException {
        RecordingTicket ticket;
        synchronized (this) { ticket = recordingTickets.remove(key); }
        if (closed || ticket == null || ticket.expires <= SystemClock.elapsedRealtime()) {
            respond(out, "404 Not Found", "This recording link is unavailable. Start a new download from TRKR.");
            return;
        }
        Recording recording = ticket.recording;
        InputStream source;
        try { source = recording.source.open(); }
        catch (IOException | SecurityException missing) { source = null; }
        if (source == null) {
            respond(out, "404 Not Found", "Recording unavailable. Refresh the list and try again.");
            return;
        }
        try (InputStream file = source) {
            String type = recording.name.toLowerCase(Locale.ROOT).endsWith(".wav") ? "audio/wav" : "video/mp4";
            headers(out, "200 OK", type, recording.bytes, recording.name);
            byte[] buffer = new byte[32768];
            for (int read; (read = file.read(buffer)) != -1;) out.write(buffer, 0, read);
            out.flush();
        }
    }

    private void sendFile(DataOutputStream out, String name) throws IOException {
        if (!name.equals("Song.trkr") && !name.equals("Patterns.trkrpack") && !name.equals(TableWorkbook.NAME)
                && !name.matches("[ABXY]\\.wav")) {
            respond(out, "404 Not Found", "File unavailable.");
            return;
        }
        if (!downloading.tryAcquire()) {
            respond(out, "409 Conflict", "A download is already running.");
            return;
        }
        File temp = null;
        try {
            try {
                temp = File.createTempFile("trkr-usb-out-", ".tmp", cache);
                try (OutputStream destination = new FileOutputStream(temp)) {
                    download.write(name, destination);
                }
            } catch (FileNotFoundException missing) {
                respond(out, "404 Not Found", missing.getMessage());
                return;
            } catch (IOException | SecurityException failure) {
                respond(out, "500 Internal Server Error", "Download failed. " + failure.getMessage());
                return;
            }
            if (closed) return;
            try (InputStream file = new FileInputStream(temp)) {
                String type = name.equals(TableWorkbook.NAME) ? TableWorkbook.MIME
                    : name.endsWith(".wav") ? "audio/wav" : "application/octet-stream";
                headers(out, "200 OK", type, temp.length(), name);
                byte[] buffer = new byte[32768];
                for (int read; (read = file.read(buffer)) != -1;) out.write(buffer, 0, read);
                out.flush();
            }
        } finally {
            if (temp != null) temp.delete();
            downloading.release();
        }
    }

    private void receiveFile(Socket client, InputStream in, DataOutputStream out, Map<String, String> headers)
            throws IOException {
        long length;
        try {
            length = Long.parseLong(headers.getOrDefault("content-length", ""));
        } catch (NumberFormatException invalid) {
            respond(out, "411 Length Required", "Choose a file to send.");
            return;
        }
        String name, folder;
        try {
            name = URLDecoder.decode(headers.getOrDefault("x-trkr-name", ""), "UTF-8").trim();
            folder = URLDecoder.decode(headers.getOrDefault("x-trkr-folder", ""), "UTF-8");
        } catch (IllegalArgumentException invalid) {
            respond(out, "400 Bad Request", "Invalid filename or folder.");
            return;
        }
        String uploadId = headers.getOrDefault("x-trkr-upload-id", "");
        String extension = name.toLowerCase(Locale.ROOT);
        boolean wav = extension.endsWith(".wav");
        if (headers.containsKey("transfer-encoding") || length < 12 || name.getBytes(StandardCharsets.UTF_8).length > 255
                || name.startsWith(".") || name.contains("/") || name.contains("\\")
                || name.chars().anyMatch(Character::isISOControl)
                || !(wav || extension.endsWith(".trkr") || extension.endsWith(".trkrpack") || extension.endsWith(".xlsx"))) {
            respond(out, "400 Bad Request", "Choose a .trkr, .trkrpack, .xlsx, or .wav file with a valid filename.");
            return;
        }
        if (!validFolder(folder) || (!uploadId.isEmpty() && !uploadId.matches("[0-9a-f-]{36}"))) {
            respond(out, "400 Bad Request", "Invalid folder or upload ID.");
            return;
        }
        if (length > (wav ? WAV_LIMIT : ARCHIVE_LIMIT)) {
            respond(out, "413 Content Too Large", "File exceeds TRKR's transfer size limit.");
            return;
        }
        if (!uploading.tryAcquire()) {
            respond(out, "409 Conflict", "An upload is already running.");
            return;
        }
        File temp = null;
        String destination = "inbox";
        try {
            client.setSoTimeout(15_000);
            boolean saved = savedUploads.contains(uploadId);
            if (saved || alreadyReceived(uploadId)) {
                if (saved) destination = "folder";
                // Drain a retried payload before acknowledging the original staging.
                for (long remaining = length; remaining > 0;) {
                    long skipped = in.skip(remaining);
                    if (skipped == 0) {
                        if (in.read() < 0) throw new EOFException("Upload ended early.");
                        skipped = 1;
                    }
                    remaining -= skipped;
                }
            } else {
                if (this.folder == null && !hasSpace(length)) {
                    respond(out, "507 Insufficient Storage", "The inbox is full. Clear space in Received files on the Thor.");
                    return;
                }
                temp = File.createTempFile("trkr-usb-in-", ".tmp", cache);
                try (OutputStream file = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[32768];
                    for (long remaining = length; remaining > 0;) {
                        int count = in.read(buffer, 0, (int) Math.min(remaining, buffer.length));
                        if (count < 0) throw new EOFException("Upload ended early.");
                        file.write(buffer, 0, count);
                        remaining -= count;
                    }
                }
                if (closed) return;
                if (this.folder == null) {
                    if (!addReceived(new Received(temp, name, folder, uploadId, length))) return;
                    temp = null;
                } else {
                    try {
                        this.folder.save(temp, name, folder);
                        rememberSaved(uploadId);
                        destination = "folder";
                    } catch (IOException | RuntimeException failure) {
                        respond(out, "500 Internal Server Error",
                            "Could not save to the TRKR folder. Check the folder on the Thor and retry.");
                        return;
                    }
                }
            }
        } finally {
            if (temp != null) temp.delete();
            uploading.release();
        }
        respond(out, "201 Created", destination);
    }

    private static boolean validFolder(String folder) {
        if (folder.isEmpty()) return true;
        if (folder.getBytes(StandardCharsets.UTF_8).length > 1024 || folder.contains("\\")
                || folder.chars().anyMatch(Character::isISOControl)) return false;
        for (String part : folder.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    private synchronized boolean alreadyReceived(String uploadId) {
        if (uploadId.isEmpty()) return false;
        for (Received file : inbox) if (file.uploadId.equals(uploadId)) return true;
        return false;
    }

    private synchronized boolean hasSpace(long bytes) {
        return inbox.size() < INBOX_FILES && inboxBytes + bytes <= INBOX_LIMIT;
    }

    private synchronized boolean addReceived(Received entry) {
        if (closed) return false;
        inbox.add(entry);
        inboxBytes += entry.bytes;
        return true;
    }

    private synchronized boolean pair(String supplied) {
        long now = SystemClock.elapsedRealtime();
        if (closed || now < pairAfter) return false;
        if (equal(code, supplied)) return true;
        pairAfter = now + 750;
        return false;
    }

    private static boolean equal(String expected, String supplied) {
        return supplied != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
            supplied.getBytes(StandardCharsets.US_ASCII));
    }

    private static void headers(DataOutputStream out, String status, String type, long length, String name)
            throws IOException {
        out.writeBytes("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\n");
        if (length >= 0) out.writeBytes("Content-Length: " + length + "\r\n");
        if (name != null) {
            String ascii = name.replaceAll("[^a-zA-Z0-9_.() -]", "_");
            String encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20").replace("*", "%2A");
            out.writeBytes("Content-Disposition: attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded + "\r\n");
        }
        out.writeBytes("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n"
            + "Content-Security-Policy: default-src 'self'; frame-ancestors 'none'; base-uri 'none'\r\n"
            + "Connection: close\r\n\r\n");
    }

    private static void respond(DataOutputStream out, String status, String message) throws IOException {
        byte[] body = (message == null ? "" : message).getBytes(StandardCharsets.UTF_8);
        headers(out, status, "text/plain; charset=utf-8", body.length, null);
        out.write(body);
        out.flush();
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        while (text.length() < 4096) {
            int c = in.read();
            if (c < 0) throw new EOFException("Incomplete HTTP request");
            if (c == '\n') return text.toString();
            if (c != '\r') text.append((char) c);
        }
        throw new IOException("HTTP header too long");
    }

    private static byte[] asset(AssetManager assets, String name) throws IOException {
        try (InputStream in = assets.open("share/" + name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }

    @Override public synchronized void close() {
        closed = true;
        recordingTickets.clear();
        try { server.close(); } catch (IOException ignored) { }
        clients.shutdownNow();
        for (Socket socket : sockets) closeSocket(socket);
        sockets.clear();
    }

    private static void closeSocket(Socket socket) {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
