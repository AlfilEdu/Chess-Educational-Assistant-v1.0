package dev.alfil;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Owns one UCI process. Only the latest request may deliver UI events. */
final class Engine implements AutoCloseable {
    static final String NETWORK = "nn-1a298aa575a0.nnue";
    private static final String SHA =
            "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2";
    static final int MATE = 31000;

    static final class Line {
        int depth, rank, score;
        long nodes, nps, millis;
        int[] pv;

        int move() {
            return pv == null || pv.length == 0 ? 0 : pv[0];
        }

        int mate() {
            return Math.abs(score) > 30000 ? Integer.signum(score) * (MATE - Math.abs(score)) : 0;
        }

        String label() {
            return format(score);
        }
    }

    static String format(int score) {
        if (Math.abs(score) == MATE) return score > 0 ? "1–0" : "0–1";
        if (Math.abs(score) > 30000) return (score < 0 ? "−" : "") + "M" + (MATE - Math.abs(score));
        if (score == 0) return "0.00";
        return (score < 0 ? "−" : "+") + String.format(Locale.US, "%.2f", Math.abs(score) / 100.0);
    }

    static double whiteChance(int score) {
        return 1.0 / (1.0 + Math.exp(-score / 255.0));
    }

    static final class Analysis {
        final Line[] lines;
        final boolean done;
        final int best;
        final String error;

        Analysis(Line[] lines, boolean done, int best, String error) {
            this.lines = lines;
            this.done = done;
            this.best = best;
            this.error = error;
        }

        Line top() {
            return lines.length == 0 ? null : lines[0];
        }
    }

    interface Listener {
        void update(Analysis result);
    }

    static final class Params {
        int depth = 12, lines = 3, threads = 1, hash = 32, skill = 20, millis;

        Params() {}

        Params(Settings p) {
            depth = p.depth;
            lines = p.lines;
            threads = p.threads;
            hash = p.hash;
        }
    }

    private final ExecutorService worker =
            Executors.newSingleThreadExecutor(r -> new Thread(r, "Alfil-UCI"));
    private final AtomicInteger version = new AtomicInteger();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context app;
    private final Object lock = new Object();
    private volatile boolean closed = false;
    private volatile Process process;
    private BufferedReader reader;
    private PrintWriter writer;
    private final Map<String, Integer> current = new HashMap<>();
    private boolean busy;

    Engine(Context context) {
        app = context.getApplicationContext();
    }

    private static synchronized File prepare(Context app) throws Exception {
        File directory = app.getNoBackupFilesDir();
        File f = new File(directory, NETWORK);
        if (f.isFile() && f.length() == 98511183L) return directory;
        File tmp = new File(directory, NETWORK + ".part");
        MessageDigest sum = MessageDigest.getInstance("SHA-256");
        try (InputStream in =
                        app.getAssets()
                                .open(NETWORK, android.content.res.AssetManager.ACCESS_STREAMING);
                OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp))) {
            byte[] bytes = new byte[65536];
            int n;
            while ((n = in.read(bytes)) != -1) {
                out.write(bytes, 0, n);
                sum.update(bytes, 0, n);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sum.digest()) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (!hex.toString().equals(SHA) || !tmp.renameTo(f)) {
            tmp.delete();
            throw new IOException("No se pudo preparar la red NNUE.");
        }
        return directory;
    }

    private void init() throws Exception {
        if (process != null && process.isAlive()) return;
        File directory = prepare(app);
        if (closed) return;
        File exe = new File(app.getApplicationInfo().nativeLibraryDir, "libstockfish.so");
        Process p =
                new ProcessBuilder(exe.getAbsolutePath())
                        .directory(directory)
                        .redirectErrorStream(true)
                        .start();
        synchronized (lock) {
            if (closed) {
                p.destroy();
                return;
            }
            process = p;
            reader =
                    new BufferedReader(
                            new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            writer =
                    new PrintWriter(
                            new BufferedWriter(
                                    new OutputStreamWriter(
                                            p.getOutputStream(), StandardCharsets.UTF_8)),
                            true);
            current.clear();
            writer.println("uci");
        }
        boolean engine = false;
        while (true) {
            String line = read();
            if (line.startsWith("id name Stockfish 19")) engine = true;
            if (line.equals("uciok")) break;
        }
        if (!engine) throw new IOException("No se identificó Stockfish 19.");
    }

    private String read() throws IOException {
        String line = reader.readLine();
        if (line == null) throw new EOFException("Stockfish se cerró.");
        if (line.contains("ERROR:")) throw new IOException(line);
        return line;
    }

    private void option(String key, int val) {
        Integer old = current.get(key);
        if (old == null || old != val) {
            writer.println("setoption name " + key + " value " + val);
            current.put(key, val);
        }
    }

    private void post(int v, Listener cb, Analysis analysis) {
        if (version.get() == v && !closed)
            main.post(
                    () -> {
                        if (!closed && version.get() == v) cb.update(analysis);
                    });
    }

    void cancel() {
        version.incrementAndGet();
        synchronized (lock) {
            if (busy && writer != null) writer.println("stop");
        }
    }

    void analyze(Game.Node node, Params params, Listener listener) {
        if (closed) return;
        cancel();
        int v = version.get();
        String position = node.enginePosition();
        int side = node.pos.side;
        worker.execute(
                () -> {
                    if (v != version.get() || closed) return;
                    try {
                        init();
                        if (v != version.get() || closed) return;
                        option("Threads", params.threads);
                        option("Hash", params.hash);
                        option("MultiPV", params.lines);
                        option("Skill Level", params.skill);
                        writer.println("isready");
                        while (!read().equals("readyok")) {}
                        synchronized (lock) {
                            if (v != version.get() || closed) return;
                            writer.println(position);
                            writer.println(
                                    "go depth "
                                            + params.depth
                                            + (params.millis > 0
                                                    ? " movetime " + params.millis
                                                    : ""));
                            busy = true;
                        }
                        Line[] lines = new Line[params.lines];
                        long last = 0;
                        while (true) {
                            String data = read();
                            if (data.startsWith("bestmove ")) {
                                synchronized (lock) {
                                    busy = false;
                                }
                                int best = Position.code(data.split(" ")[1]);
                                post(v, listener, new Analysis(lines.clone(), true, best, null));
                                break;
                            }
                            if (v != version.get()
                                    || !data.startsWith("info depth ")
                                    || !data.contains(" pv ")) continue;
                            Line l = parseLine(data, side);
                            if (l == null || l.rank < 1 || l.rank > lines.length || l.move() == 0)
                                continue;
                            lines[l.rank - 1] = l;
                            long ms = android.os.SystemClock.uptimeMillis();
                            if (lines[0] != null
                                    && (ms - last >= 115
                                            || l.depth == params.depth && l.rank == params.lines)) {
                                last = ms;
                                post(
                                        v,
                                        listener,
                                        new Analysis(lines.clone(), false, lines[0].move(), null));
                            }
                        }
                    } catch (Exception e) {
                        synchronized (lock) {
                            if (process != null) process.destroy();
                            process = null;
                            busy = false;
                        }
                        if (!closed) Log.w("Alfil", "Error del motor", e);
                        post(
                                v,
                                listener,
                                new Analysis(
                                        new Line[0],
                                        true,
                                        0,
                                        "No arrancó Stockfish. Revisa el espacio libre y vuelve a"
                                            + " intentarlo."));
                    }
                });
    }

    static Line parseLine(String text, int side) {
        String[] parts = text.split(" +");
        Line line = new Line();
        line.rank = 1;
        try {
            for (int i = 1; i < parts.length; i++) {
                switch (parts[i]) {
                    case "depth":
                        line.depth = Integer.parseInt(parts[++i]);
                        break;
                    case "multipv":
                        line.rank = Integer.parseInt(parts[++i]);
                        break;
                    case "nodes":
                        line.nodes = Long.parseLong(parts[++i]);
                        break;
                    case "time":
                        line.millis = Long.parseLong(parts[++i]);
                        break;
                    case "nps":
                        line.nps = Long.parseLong(parts[++i]);
                        break;
                    case "score":
                        boolean isMate = parts[++i].equals("mate");
                        int v = Integer.parseInt(parts[++i]);
                        line.score = side * (isMate ? Integer.signum(v) * (MATE - Math.abs(v)) : v);
                        break;
                    case "pv":
                        int size = Math.min(24, parts.length - i - 1);
                        line.pv = new int[size];
                        for (int j = 0; j < size; j++) line.pv[j] = Position.code(parts[++i]);
                        return line;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    @Override
    public void close() {
        closed = true;
        cancel();
        synchronized (lock) {
            if (writer != null) writer.println("quit");
            if (process != null) process.destroy();
        }
        worker.shutdownNow();
    }
}
