package dev.alfil;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;

import java.util.*;

final class Archive extends SQLiteOpenHelper {
    Archive(Context c) {
        super(c, "alfil.sqlite", null, 1);
    }

    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE games(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,stamp"
                    + " INTEGER,pgn TEXT,cursor TEXT,flip INTEGER,fen TEXT,count INTEGER,score"
                    + " TEXT)");
    }

    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    static class Entry {
        long id, stamp;
        String name, fen, result;
        int count;
        boolean flip;
    }

    List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        try (Cursor c =
                getReadableDatabase()
                        .rawQuery(
                                "SELECT id,name,stamp,fen,count,score,flip FROM games ORDER BY"
                                    + " stamp DESC",
                                null)) {
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.id = c.getLong(0);
                e.name = c.getString(1);
                e.stamp = c.getLong(2);
                e.fen = c.getString(3);
                e.count = c.getInt(4);
                e.result = c.getString(5);
                e.flip = c.getInt(6) != 0;
                out.add(e);
            }
        }
        return out;
    }

    String title(long id) {
        try (Cursor c =
                getReadableDatabase()
                        .rawQuery("SELECT name FROM games WHERE id=?", new String[] {"" + id})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return "";
    }

    long save(long id, String name, Game g, boolean flip) {
        ContentValues row = new ContentValues();
        if (id > 0) row.put("id", id);
        row.put("name", name);
        row.put("stamp", System.currentTimeMillis());
        row.put("pgn", g.export());
        row.put("cursor", g.cursor());
        row.put("flip", flip ? 1 : 0);
        row.put("fen", g.now.pos.fen());
        row.put("count", g.root.end().ply);
        row.put("score", g.result);
        return getWritableDatabase()
                .insertWithOnConflict("games", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }

    Game open(long id) {
        try (Cursor r =
                getReadableDatabase()
                        .rawQuery(
                                "SELECT pgn,cursor FROM games WHERE id=?",
                                new String[] {"" + id})) {
            if (!r.moveToFirst()) throw Position.problem("La partida ya no está guardada.");
            Game g = Game.parse(r.getString(0));
            g.restore(r.getString(1));
            g.savedId = id;
            return g;
        }
    }

    void remove(long id) {
        getWritableDatabase().delete("games", "id=?", new String[] {"" + id});
    }
}
