package dev.alfil;

import android.content.*;

final class Settings {
    static final String[] PIECES = {"alfil", "merida", "cburnett", "chessnut", "mpchess"};
    static final String[] PIECE_NAMES = {"Alfil", "Mérida", "Clásicas", "Chessnut", "MPChess"};
    static final String[] THEMES = {"Jade", "Océano", "Arcilla", "Lavanda", "Grafito", "Olivo"};
    static final int[][] COLORS = {
        {0xffe4edda, 0xff6b9888}, {0xffe2edf1, 0xff6990b3}, {0xffffe6c8, 0xffbd825d},
        {0xffeeebfa, 0xff978ac1}, {0xffe4e7e8, 0xff879398}, {0xfff1efcd, 0xff99a86c}
    };
    static final int[] ARROWS = {0xffb8f968, 0xff5fd3ff, 0xffffad6c, 0xffcda3ff, 0xffff7e95};
    int depth, lines, arrows, threads, hash, theme, pieces;
    boolean coords, spanish, dots, vibrate, autoAnalysis, follow;
    final SharedPreferences pref;

    Settings(Context c) {
        pref = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
        depth = pref.getInt("depth", 12);
        lines = pref.getInt("lines", 3);
        arrows = pref.getInt("arrows", 1);
        threads = pref.getInt("threads", 1);
        hash = pref.getInt("hash", 32);
        theme = pref.getInt("theme", 0);
        pieces = pref.getInt("pieces", 0);
        coords = pref.getBoolean("coords", true);
        spanish = pref.getBoolean("spanish", true);
        dots = pref.getBoolean("dots", true);
        vibrate = pref.getBoolean("vibrate", true);
        autoAnalysis = pref.getBoolean("auto", true);
        follow = pref.getBoolean("follow", false);
    }

    void save() {
        pref.edit()
                .putInt("depth", depth)
                .putInt("lines", lines)
                .putInt("arrows", arrows)
                .putInt("threads", threads)
                .putInt("hash", hash)
                .putInt("theme", theme)
                .putInt("pieces", pieces)
                .putBoolean("coords", coords)
                .putBoolean("spanish", spanish)
                .putBoolean("dots", dots)
                .putBoolean("vibrate", vibrate)
                .putBoolean("auto", autoAnalysis)
                .putBoolean("follow", follow)
                .apply();
    }
}
