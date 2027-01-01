package dev.alfil;

import static dev.alfil.MainActivity.*;
import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.app.Activity;
import android.content.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

final class Library {
    static final int FILE = 301, WRITE = 302, IMAGE = 303;
    final MainActivity a;
    final Ui u;
    final SharedPreferences recent;
    final Archive db;
    String toWrite;

    Library(MainActivity owner) {
        a = owner;
        u = a.u;
        recent = a.getSharedPreferences("sesion", Context.MODE_PRIVATE);
        db = new Archive(a);
    }

    void resume() {
        try {
            String pgn = recent.getString("pgn", null);
            if (pgn != null) {
                Game g = Game.parse(pgn);
                g.restore(recent.getString("cursor", ""));
                g.savedId = recent.getLong("id", 0L);
                a.game = g;
                a.flipped = recent.getBoolean("flip", false);
                a.practice.restore(recent);
            }
        } catch (Exception e) {
            a.game = new Game(Position.start());
        }
    }

    void persist() {
        try {
            Game g = a.game;
            SharedPreferences.Editor e =
                    recent.edit()
                            .putString("pgn", g.export())
                            .putString("cursor", g.cursor())
                            .putLong("id", g.savedId)
                            .putBoolean("flip", a.flipped);
            a.practice.store(e);
            e.apply();
        } catch (RuntimeException ignored) {
        }
    }

    void beforeReplace() {
        Game g = a.game;
        if (a.practice.mode == Practice.PUZZLE || a.practice.mode == Practice.OPENING) return;
        if (g.nodes == 0 && g.root.pos.fen().equals(INITIAL) && g.root.note.isEmpty()) return;
        try {
            recent.edit()
                    .putString("old", g.export())
                    .putString("oldCursor", g.cursor())
                    .putLong("oldId", g.savedId)
                    .putBoolean("oldFlip", a.flipped)
                    .apply();
        } catch (RuntimeException ignored) {
        }
    }

    void previous() {
        Game g = Game.parse(recent.getString("old", INITIAL));
        g.restore(recent.getString("oldCursor", ""));
        g.savedId = recent.getLong("oldId", 0);
        boolean f = recent.getBoolean("oldFlip", false);
        a.open(g, f);
    }

    void render() {
        LinearLayout root = a.page(18);
        a.heading(root, "Partidas", R.drawable.ic_plus, "Importar partida", this::importMenu);
        LinearLayout quick = u.add(root, u.row(), MATCH, 48);
        u.flex(quick, u.primary("Importar", R.drawable.ic_file_input, this::importMenu), 48);
        u.space(quick, 9);
        u.flex(quick, u.second("Guardar actual", R.drawable.ic_bookmark, this::save), 48);
        u.space(root, 20);
        u.add(root, u.label("Partidas públicas"));
        u.space(root, 7);
        LinearLayout sources = u.add(root, u.panel());
        u.pad(sources, 10, 3, 10, 3);
        u.add(
                sources,
                u.item(
                        "Chess.com",
                        "Usuario y archivo mensual",
                        R.drawable.ic_chess_pawn,
                        ACCENT,
                        () -> publicDialog(false, "", null)));
        u.divider(sources);
        u.add(
                sources,
                u.item(
                        "Lichess",
                        "Usuario o enlace a una partida",
                        R.drawable.ic_chess_knight,
                        BLUE,
                        () -> publicDialog(true, "", null)));
        u.space(root, 19);
        u.add(root, u.label("En este dispositivo"));
        u.space(root, 8);
        if (recent.contains("old")) {
            u.add(
                    root,
                    u.item(
                            "Recuperar el tablero anterior",
                            "Última sesión antes de cambiar de partida",
                            R.drawable.ic_history,
                            LILAC,
                            this::previous));
        }
        List<Archive.Entry> entries = db.entries();
        if (entries.isEmpty()) {
            LinearLayout card = u.add(root, u.panel());
            card.setGravity(Gravity.CENTER);
            u.space(card, 6);
            u.add(card, u.icon(R.drawable.ic_bookmark, SUB), 31, 31);
            u.space(card, 9);
            u.add(card, u.center("Tu biblioteca", 17, INK, 800), MATCH, 27);
            TextView t =
                    u.add(
                            card,
                            u.body(
                                    "Guarda una partida para volver a sus jugadas, comentarios y"
                                        + " variantes."));
            t.setGravity(Gravity.CENTER);
            u.space(card, 7);
        } else {
            LinearLayout list = u.add(root, u.col());
            showEntries(list, entries, 0);
        }
        u.space(root, 12);
        u.add(
                root,
                u.item(
                        "Compartir o exportar",
                        "PGN o posición FEN del tablero actual",
                        R.drawable.ic_share_2,
                        SUB,
                        this::exportMenu));
    }

    void showEntries(LinearLayout list, List<Archive.Entry> entries, int offset) {
        int end = Math.min(offset + 24, entries.size());
        for (Archive.Entry e : entries.subList(offset, end)) {
            LinearLayout r = u.add(list, u.row(), MATCH, 94);
            r.setBackground(u.tap(SURFACE, 17, RIM));
            u.pad(r, 10, 9, 7, 9);
            BoardView small = new BoardView(a, a.cfg);
            small.small();
            Position p = Position.parse(e.fen);
            small.render(p, Collections.emptyList(), 0, e.flip, false);
            u.add(r, small, 70, 70);
            u.space(r, 13);
            LinearLayout meta = u.flex(r, u.col(), WRAP);
            u.add(meta, u.line(e.name, 15, INK, 800));
            u.space(meta, 5);
            String d =
                    new SimpleDateFormat("dd MMM yyyy", new Locale("es")).format(new Date(e.stamp));
            u.add(
                    meta,
                    u.line(
                            d + "   ·   " + (e.count == 0 ? "Posición" : e.count + " mov."),
                            12,
                            SUB,
                            600));
            u.add(
                    r,
                    u.action(
                            R.drawable.ic_ellipsis_vertical,
                            "Opciones de " + e.name,
                            SUB,
                            0,
                            38,
                            20,
                            () -> entryMenu(e)),
                    38,
                    38);
            r.setOnClickListener(v -> a.background(() -> db.open(e.id), g -> a.open(g, e.flip)));
            u.space(list, 9);
        }
        if (end < entries.size()) {
            LinearLayout more =
                    u.add(list, u.second("Ver más", R.drawable.ic_chevron_down, () -> {}));
            more.setOnClickListener(
                    v -> {
                        list.removeView(more);
                        showEntries(list, entries, end);
                    });
        }
    }

    void entryMenu(Archive.Entry e) {
        Ui.Sheet s = u.sheet(e.name);
        s.row(
                "Abrir en el tablero",
                null,
                R.drawable.ic_grid_2x2,
                ACCENT,
                () -> a.open(db.open(e.id), e.flip));
        s.row(
                "Compartir PGN",
                null,
                R.drawable.ic_share_2,
                BLUE,
                () -> share(db.open(e.id).export()));
        s.row(
                "Eliminar de la biblioteca",
                null,
                R.drawable.ic_trash_2,
                RED,
                () ->
                        u.confirm(
                                "Eliminar partida",
                                "Se eliminará «" + e.name + "» de la biblioteca.",
                                "Eliminar",
                                () -> {
                                    db.remove(e.id);
                                    if (a.game.savedId == e.id) a.game.savedId = 0;
                                    a.redraw();
                                    persist();
                                }));
        s.show();
    }

    void save() {
        Ui.Sheet s = u.sheet("Guardar partida");
        EditText title = u.add(s.content, u.input("Nombre de la partida", false), MATCH, 52);
        Game g = a.game;
        String old = g.savedId > 0 ? db.title(g.savedId) : "";
        String label = g.name();
        StudyData.Opening op = a.data.lookup(g.now);
        if (label.equals("Análisis") && op != null) label = op.name;
        title.setText(old.isEmpty() ? label : old);
        title.selectAll();
        u.space(s.content, 8);
        s.message("Incluye la posición actual, los comentarios y todas las variantes.");
        Consumer<Boolean> store =
                copy -> {
                    String name = title.getText().toString().trim();
                    if (name.isEmpty()) {
                        title.setError("Escribe un nombre");
                        return;
                    }
                    long id = db.save(copy ? 0 : g.savedId, name, g, a.flipped);
                    if (id < 1) {
                        u.toast("No se pudo guardar.");
                        return;
                    }
                    g.savedId = id;
                    persist();
                    s.close();
                    u.toast("Partida guardada");
                    if (a.page == LIBRARY) a.redraw();
                };
        s.actionButton(
                old.isEmpty() ? "Guardar" : "Actualizar partida",
                R.drawable.ic_bookmark_check,
                () -> store.accept(false));
        if (!old.isEmpty())
            u.add(
                    s.content,
                    u.second("Guardar otra copia", R.drawable.ic_copy, () -> store.accept(true)),
                    MATCH,
                    46);
        s.show();
    }

    void exportMenu() {
        Ui.Sheet s = u.sheet("Compartir el tablero");
        s.row(
                "Copiar FEN",
                "Posición y turno actuales",
                R.drawable.ic_copy,
                ACCENT,
                () -> u.copy("FEN", a.game.now.pos.fen()));
        s.row(
                "Copiar PGN",
                "Partida, comentarios y variantes",
                R.drawable.ic_clipboard_copy,
                BLUE,
                () -> u.copy("PGN", a.game.export()));
        s.row(
                "Compartir partida",
                null,
                R.drawable.ic_share_2,
                ACCENT,
                () -> share(a.game.export()));
        s.row(
                "Guardar archivo .pgn",
                null,
                R.drawable.ic_file_down,
                SUB,
                () -> {
                    toWrite = a.game.export();
                    Intent i =
                            new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                    .setType("application/x-chess-pgn");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.putExtra(Intent.EXTRA_TITLE, "Alfil-" + System.currentTimeMillis() + ".pgn");
                    launch(i, WRITE);
                });
        s.show();
    }

    void share(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        try {
            a.startActivity(Intent.createChooser(i, "Compartir PGN"));
        } catch (Exception ex) {
            u.copy("PGN", text);
        }
    }

    void launch(Intent intent, int request) {
        try {
            a.startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            u.alert("Archivos", "No hay un selector de archivos disponible en este dispositivo.");
        }
    }

    void pick(boolean image) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(image ? "image/*" : "*/*");
        launch(i, image ? IMAGE : FILE);
    }

    void importMenu() {
        Ui.Sheet s = u.sheet("Importar o crear");
        s.row(
                "Chess.com",
                "Buscar por jugador y mes",
                R.drawable.ic_chess_pawn,
                ACCENT,
                () -> publicDialog(false, "", null));
        s.row(
                "Lichess",
                "Buscar por usuario o enlace",
                R.drawable.ic_chess_knight,
                BLUE,
                () -> publicDialog(true, "", null));
        u.divider(s.content);
        s.row(
                "Pegar PGN o FEN",
                "También acepta enlaces de Lichess",
                R.drawable.ic_clipboard_paste,
                SUB,
                () -> paste(""));
        s.row(
                "Abrir archivo",
                "Partida PGN o posición FEN",
                R.drawable.ic_folder_open,
                GOLD,
                () -> pick(false));
        s.row(
                "Leer una captura",
                "Detectar el tablero desde una imagen",
                R.drawable.ic_scan_search,
                LILAC,
                () -> pick(true));
        s.row(
                "Editar posición",
                "Colocar piezas a mano",
                R.drawable.ic_square_pen,
                BLUE,
                () -> a.positionEditor(a.game.now.pos, null, a.flipped));
        s.row("Nuevo tablero", null, R.drawable.ic_plus, ACCENT, a::newGame);
        s.show();
    }

    void paste(String initial) {
        Ui.Sheet s = u.sheet("Pegar partida o posición");
        EditText text = u.add(s.content, u.input("Pega aquí un PGN, una FEN o un enlace…", true));
        text.setText(initial);
        u.space(s.content, 7);
        u.add(
                s.content,
                u.second(
                        "Pegar del portapapeles",
                        R.drawable.ic_clipboard,
                        () -> text.setText(u.paste())),
                MATCH,
                44);
        s.actionButton(
                "Abrir en el tablero",
                R.drawable.ic_arrow_right,
                () -> {
                    String raw = text.getText().toString().trim();
                    if (raw.isEmpty()) {
                        text.setError("Falta la partida");
                        return;
                    }
                    s.close();
                    fromText(raw);
                });
        s.show();
    }

    void publicDialog(boolean liche, String initial, String id) {
        String platform = liche ? "Lichess" : "Chess.com";
        Ui.Sheet s = u.sheet(platform);
        s.message(
                id != null
                        ? "Para localizar la partida compartida, indica el usuario de uno de los"
                              + " jugadores y el mes en que terminó."
                        : "Solo se consultan partidas públicas terminadas de ajedrez clásico. No"
                              + " hace falta iniciar sesión.");
        EditText who =
                u.add(
                        s.content,
                        u.input(
                                liche ? "Usuario o enlace de Lichess" : "Usuario de Chess.com",
                                false),
                        MATCH,
                        52);
        who.setText(initial.isEmpty() ? recent.getString(liche ? "lastL" : "lastC", "") : initial);
        EditText month = null;
        if (!liche) {
            u.space(s.content, 10);
            month = u.add(s.content, u.input("Año y mes, por ejemplo 2025-05", false), MATCH, 52);
            u.space(s.content, 7);
            s.message("Si dejas el mes vacío se usará el último mes disponible.");
        }
        EditText m = month;
        Runnable submit =
                () -> {
                    String value = who.getText().toString().trim();
                    if (value.isEmpty()) {
                        who.setError("Escribe un usuario");
                        return;
                    }
                    String date = m == null ? "" : m.getText().toString().trim();
                    if (!liche && !date.isEmpty() && !Sources.MONTH.matcher(date).matches()) {
                        m.setError("Usa el formato AAAA-MM");
                        return;
                    }
                    if (Sources.NAME.matcher(value).matches())
                        recent.edit().putString(liche ? "lastL" : "lastC", value).apply();
                    s.close();
                    query(liche, value, date, id);
                };
        (month == null ? who : month)
                .setOnEditorActionListener(
                        (v, action, event) -> {
                            if (action == EditorInfo.IME_ACTION_DONE) {
                                submit.run();
                                return true;
                            }
                            return false;
                        });
        s.actionButton("Buscar partidas", R.drawable.ic_search, submit);
        s.show();
    }

    <T> void work(String title, Callable<T> fn, Consumer<T> done) {
        Ui.Sheet s = u.sheet(title);
        LinearLayout box = u.add(s.content, u.row(), MATCH, 67);
        ProgressBar progress = new ProgressBar(a);
        u.add(box, progress, 28, 28);
        u.space(box, 12);
        u.flex(box, u.body("Procesando la partida…"), WRAP);
        s.show();
        a.io.execute(
                () -> {
                    try {
                        T data = fn.call();
                        a.post(
                                () -> {
                                    if (s.dialog.isShowing()) {
                                        s.close();
                                        done.accept(data);
                                    }
                                });
                    } catch (Exception e) {
                        String why =
                                e instanceof IllegalArgumentException
                                        ? e.getMessage()
                                        : "No se pudo leer el archivo. Revisa el formato o prueba a"
                                              + " pegar el PGN.";
                        a.post(
                                () -> {
                                    if (s.dialog.isShowing()) {
                                        s.close();
                                        u.alert("No se pudo importar", why);
                                    }
                                });
                    }
                });
    }

    void query(boolean liche, String who, String date, String id) {
        work(
                liche ? "Lichess" : "Chess.com",
                () -> liche ? Sources.lichess(who) : Sources.chess(who, date, id),
                picks -> {
                    if (id != null && picks.size() > 1)
                        u.toast("No se encontró ese enlace. Elige una partida del mes.");
                    showPicks(picks, who, true);
                });
    }

    void showPicks(List<Sources.Pick> entries, String who, boolean online) {
        if (entries.isEmpty()) {
            u.alert(
                    "Sin partidas",
                    "No se encontraron partidas de ajedrez clásico"
                            + (online ? " terminadas. Revisa el usuario o prueba otro mes." : "."));
            return;
        }
        if (entries.size() == 1) {
            load(entries.get(0).pgn, who);
            return;
        }
        pickPage(entries, who, 0);
    }

    void pickPage(List<Sources.Pick> entries, String who, int offset) {
        int end = Math.min(offset + 25, entries.size());
        Ui.Sheet s = u.sheet("Partidas · " + entries.size());
        LinearLayout controls = u.add(s.content, u.row(), MATCH, 44);
        if (offset > 0)
            u.add(
                    controls,
                    u.action(
                            R.drawable.ic_chevron_left,
                            "Anteriores",
                            INK,
                            SOFT,
                            40,
                            20,
                            () -> {
                                s.close();
                                pickPage(entries, who, offset - 25);
                            }),
                    40,
                    40);
        u.flex(
                controls,
                u.center((offset + 1) + " – " + end + " de " + entries.size(), 13, SUB, 700),
                44);
        if (end < entries.size())
            u.add(
                    controls,
                    u.action(
                            R.drawable.ic_chevron_right,
                            "Siguientes",
                            INK,
                            SOFT,
                            40,
                            20,
                            () -> {
                                s.close();
                                pickPage(entries, who, end);
                            }),
                    40,
                    40);
        for (Sources.Pick entry : entries.subList(offset, end)) {
            LinearLayout r = u.add(s.content, u.row(), MATCH, 67);
            r.setBackground(u.tap(0, 13, 0));
            u.pad(r, 4, 0, 4, 0);
            LinearLayout names = u.flex(r, u.col(), WRAP);
            u.add(names, u.line(entry.white + " – " + entry.black, 14.5f, INK, 750));
            u.space(names, 3);
            u.add(names, u.line(entry.date + "   ·   " + entry.info, 12.5f, SUB, 500));
            u.space(r, 7);
            u.add(r, u.badge(entry.result, ACCENT), WRAP, WRAP);
            r.setOnClickListener(
                    v -> {
                        s.close();
                        load(entry.pgn, who);
                    });
            u.divider(s.content);
        }
        s.show();
    }

    void load(String text, String who) {
        work(
                "Abrir partida",
                () -> Game.parse(text),
                g -> {
                    if (g.nodes > 0) g.go(g.root);
                    a.open(g, g.black.equalsIgnoreCase(who));
                    if (g.nodes > 0) u.toast("Usa las flechas para repasar la partida.");
                });
    }

    void fromText(String value) {
        String text = value.trim().replace("\ufeff", "");
        if (!text.startsWith("[") && Sources.lichessId(text) != null) {
            query(true, text, "", null);
            return;
        }
        if (!text.startsWith("[") && Sources.chessId(text) != null) {
            publicDialog(false, "", Sources.chessId(text));
            return;
        }
        if (text.startsWith("[") && Game.split(text).size() > 1) {
            work("Leyendo PGN", () -> Sources.list(text, false), v -> showPicks(v, "", false));
        } else load(text, "");
    }

    void result(int request, int status, Intent intent) {
        if (status != Activity.RESULT_OK || intent == null || intent.getData() == null) return;
        Uri uri = intent.getData();
        if (request == WRITE) {
            String data = toWrite != null ? toWrite : a.game.export();
            a.background(
                    () -> {
                        try (OutputStream out =
                                a.getContentResolver().openOutputStream(uri, "wt")) {
                            if (out == null) throw new IOException();
                            out.write(data.getBytes(StandardCharsets.UTF_8));
                        }
                        return true;
                    },
                    ok -> u.toast("Archivo guardado"));
        } else readUri(uri, request == IMAGE);
    }

    void readUri(Uri uri, boolean image) {
        if (uri == null || !"content".equals(uri.getScheme())) {
            u.toast("Selecciona el archivo desde el dispositivo.");
            return;
        }
        if (image) {
            a.lens.readImage(uri);
            return;
        }
        work(
                "Leyendo archivo",
                () -> Sources.read(a.getContentResolver().openInputStream(uri)),
                this::fromText);
    }

    void shared(Intent intent) {
        try {
            boolean image = intent.getType() != null && intent.getType().startsWith("image/");
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri == null) uri = intent.getData();
            if (uri != null) {
                readUri(uri, image);
                return;
            }
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (text != null) fromText(text.toString());
            else u.toast("No se recibió una partida.");
        } catch (RuntimeException e) {
            u.alert("Archivo no válido", "Abre el archivo desde Importar.");
        }
    }
}
