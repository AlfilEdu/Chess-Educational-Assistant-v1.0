package dev.alfil;

import static dev.alfil.Position.*;

import android.content.*;
import android.graphics.*;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Recognizes a static 2D board. All features stay in memory on this device. */
final class Vision {
    static {
        System.loadLibrary("vision");
    }

    private static native float[] scanNative(
            int[] pixels, int w, int h, ByteBuffer weights, int x, int y, int side);

    private static ByteBuffer model;
    static final int STRIDE = 272;

    private static synchronized ByteBuffer weights(Context app) throws IOException {
        if (model == null) {
            try (InputStream input = app.getAssets().open("vision.bin")) {
                ByteBuffer bytes = ByteBuffer.allocateDirect(201172).order(ByteOrder.nativeOrder());
                byte[] chunk = new byte[32768];
                int n;
                while ((n = input.read(chunk)) > 0) bytes.put(chunk, 0, n);
                if (bytes.position() != bytes.capacity())
                    throw new IOException("Modelo incompleto");
                bytes.rewind();
                model = bytes;
            }
        }
        return model;
    }

    static final class Result {
        Position pos;
        int x, y, side, width, height;
        boolean flipped, initial, calibrated;
        int[] uncertain;
        int suggestedTurn;

        boolean valid() {
            try {
                pos.validate();
                return true;
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        String text(int move, boolean spanish) {
            String san = pos.san(move);
            return (spanish ? es(san) : san) + "   " + sq(a(move)) + " → " + sq(b(move));
        }
    }

    static final class Calibration {
        float[][] refs;
        byte[] pieces;

        void learn(float[] data, boolean flip) {
            refs = new float[32][];
            pieces = new byte[32];
            Position start = Position.start();
            for (int k = 0; k < 32; k++) {
                int tile = k < 16 ? k : k + 32;
                int offset = 4 + tile * STRIDE + 16;
                refs[k] = Arrays.copyOfRange(data, offset, offset + 256);
                pieces[k] = start.cells[map(tile, flip)];
            }
        }

        int guess(float[] data, int tile) {
            if (refs == null) return 0;
            int at = 4 + tile * STRIDE + 16;
            int winner = 0;
            float best = Float.MAX_VALUE, second = best;
            for (int i = 0; i < 32; i++) {
                float sum = 0;
                for (int k = 0; k < 256; k++) {
                    float z = refs[i][k] - data[at + k];
                    sum += z * z;
                }
                if (sum < best) {
                    if (winner != pieces[i]) second = best;
                    best = sum;
                    winner = pieces[i];
                } else if (winner != pieces[i]) second = Math.min(second, sum);
            }
            return best < 9f && best < second * .62f ? winner : 0;
        }
    }

    static int map(int tile, boolean flip) {
        return tile ^ (flip ? 7 : 56);
    }

    static Result analyze(
            Context context,
            Bitmap image,
            Rect region,
            int orientation,
            int turn,
            Position previous,
            Calibration learn)
            throws IOException {
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = new int[w * h];
        image.getPixels(pixels, 0, w, 0, 0, w, h);
        float[] data =
                scanNative(
                        pixels,
                        w,
                        h,
                        weights(context),
                        region == null ? 0 : region.left,
                        region == null ? 0 : region.top,
                        region == null ? 0 : region.width());
        Arrays.fill(pixels, 0);
        if (data == null) return null;
        Result res = new Result();
        res.width = w;
        res.height = h;
        res.x = (int) data[0];
        res.y = (int) data[1];
        res.side = (int) data[2];
        int orientationScore = 0, bad = 0, pieces = 0;
        byte[] recognized = new byte[64];
        boolean[] weak = new boolean[64];
        for (int i = 0; i < 64; i++) {
            int offset = 4 + i * STRIDE;
            float first = -Float.MAX_VALUE, second = first;
            int label = 0;
            for (int k = 0; k < 13; k++) {
                float v = data[offset + k];
                if (v > first) {
                    second = first;
                    first = v;
                    label = k;
                } else if (v > second) second = v;
            }
            int piece = label > 6 ? 6 - label : label;
            float ink = data[offset + 14];
            if (ink < 36) piece = 0;
            boolean unsure = (first - second < 1.65 && ink >= 36) || (piece == 0 && ink > 88);
            if (learn != null && learn.refs != null && ink >= 48) {
                int match = learn.guess(data, i);
                if (match != 0) {
                    piece = match;
                    unsure = false;
                    res.calibrated = true;
                }
            }
            recognized[i] = (byte) piece;
            weak[i] = unsure;
            if (piece != 0) {
                orientationScore +=
                        Integer.signum(piece) * (2 * (i / 8) - 7) * (Math.abs(piece) == P ? 2 : 1);
                pieces++;
            }
        }
        // Prefer the most distinctive king when a similar silhouette produced a duplicate.
        // Never insert a missing king. Flag all substitutions for the review screen.
        for (int sign : new int[] {1, -1}) {
            int king = sign * K, label = sign == 1 ? 6 : 12;
            int strongest = -1;
            float margin = -Float.MAX_VALUE;
            for (int i = 0; i < 64; i++)
                if (recognized[i] == king) {
                    int offset = 4 + i * STRIDE;
                    float other = -Float.MAX_VALUE;
                    for (int k = 0; k < 13; k++)
                        if (k != label) other = Math.max(other, data[offset + k]);
                    float score = data[offset + label] - other;
                    if (score > margin) {
                        strongest = i;
                        margin = score;
                    }
                }
            if (strongest < 0 || margin < 3) continue;
            for (int i = 0; i < 64; i++)
                if (recognized[i] == king && i != strongest) {
                    int offset = 4 + i * STRIDE, runner = label - 5;
                    for (int k = label - 4; k < label; k++)
                        if (data[offset + k] > data[offset + runner]) runner = k;
                    if (Math.abs(data[offset + label] - data[offset + runner]) < 3.5f) {
                        recognized[i] = (byte) (runner > 6 ? 6 - runner : runner);
                        weak[i] = true;
                    }
                }
        }
        boolean flip = orientation == 0 ? orientationScore < 0 : orientation < 0;
        if (orientation == 0 && previous != null) {
            // Keep the more plausible orientation for endgames. Do not lock it if a new
            // diagram has the opposite orientation or the user flips the source board.
            int whiteDiff = 0, blackDiff = 0;
            for (int i = 0; i < 64; i++) {
                if (recognized[i] != previous.cells[map(i, false)]) whiteDiff++;
                if (recognized[i] != previous.cells[map(i, true)]) blackDiff++;
            }
            if (Math.min(whiteDiff, blackDiff) <= 4 && whiteDiff != blackDiff)
                flip = whiteDiff > blackDiff;
        }
        res.flipped = flip;
        Position pos = new Position(), start = Position.start();
        ArrayList<Integer> doubtful = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            int s = map(i, flip);
            pos.cells[s] = recognized[i];
            if (weak[i]) doubtful.add(s);
            if (pos.cells[s] != start.cells[s]) bad++;
        }
        if (pieces == 32 && bad <= 8) {
            boolean proper = true;
            for (int j = 0; j < 64; j++)
                if ((pos.cells[j] != 0) != (start.cells[j] != 0)) proper = false;
            if (proper) {
                res.initial = true;
                pos = start;
                doubtful.clear();
                if (learn != null) {
                    learn.learn(data, flip);
                    res.calibrated = true;
                }
            }
        }
        if (!res.initial) {
            pos.castle = pos.possibleCastling();
            int detected = lastTurn(data, recognized);
            res.suggestedTurn = detected;
            pos.side = detected != 0 ? detected : flip ? -1 : 1;
            if (pos.inCheck(1)) pos.side = 1;
            else if (pos.inCheck(-1)) pos.side = -1;
            if (previous != null) {
                Position next = matchHistory(previous, pos);
                if (next != null) {
                    pos = next;
                    doubtful.clear();
                }
            }
        }
        if (turn != 0 && turn != pos.side) {
            pos.side = turn;
            pos.ep = -1;
        }
        res.uncertain = new int[doubtful.size()];
        for (int i = 0; i < res.uncertain.length; i++) res.uncertain[i] = doubtful.get(i);
        res.pos = pos;
        Arrays.fill(data, 0);
        return res;
    }

    private static int lastTurn(float[] data, byte[] pieces) {
        int[] colors = new int[64];
        for (int i = 0; i < 64; i++) colors[i] = (int) data[4 + i * STRIDE + 13];
        int count = 0, color = 0, occupied = 0;
        for (int i = 0; i < 64; i++) {
            int alike = 0;
            for (int k = 0; k < 64; k++)
                if (((i + i / 8) & 1) == ((k + k / 8) & 1)) {
                    int v = colors[i], w = colors[k];
                    if (Math.abs(Color.red(v) - Color.red(w))
                                    + Math.abs(Color.green(v) - Color.green(w))
                                    + Math.abs(Color.blue(v) - Color.blue(w))
                            < 42) alike++;
                }
            if (alike < 7) {
                count++;
                if (pieces[i] != 0) {
                    occupied++;
                    color = Integer.signum(pieces[i]);
                }
            }
        }
        return count == 2 && occupied == 1 ? -color : 0;
    }

    static Position matchHistory(Position previous, Position scan) {
        int changed = 0;
        for (int k = 0; k < 64; k++) if (scan.cells[k] != previous.cells[k]) changed++;
        if (changed == 0) return new Position(previous);
        if (changed < 2 || changed > 8) return null;
        for (int m : previous.legal()) {
            if (previous.cells[a(m)] == scan.cells[a(m)]) continue;
            Position one = previous.after(m);
            if (Arrays.equals(one.cells, scan.cells)) return one;
            if (changed > 2)
                for (int reply : one.legal()) {
                    if (one.cells[a(reply)] == scan.cells[a(reply)]) continue;
                    Position two = one.after(reply);
                    if (Arrays.equals(two.cells, scan.cells)) return two;
                }
        }
        return null;
    }

    static Bitmap decode(Context context, android.net.Uri uri) throws IOException {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, opts);
        }
        if (opts.outWidth < 96 || opts.outHeight < 96)
            throw problem("La imagen es muy pequeña o no se puede leer.");
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = 1;
        while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 3000
                || ((long) opts.outWidth * opts.outHeight) / (opts.inSampleSize * opts.inSampleSize)
                        > 3800000) opts.inSampleSize *= 2;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            Bitmap b = BitmapFactory.decodeStream(in, null, opts);
            if (b == null) throw problem("No se pudo abrir la captura.");
            return b;
        }
    }
}
