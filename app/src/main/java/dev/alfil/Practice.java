package dev.alfil;

import static dev.alfil.MainActivity.*;
import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.content.*;
import android.graphics.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;

import java.util.*;
import java.util.function.Consumer;

final class Practice {
    static final int BOT = 1, FRIEND = 2, PUZZLE = 3, OPENING = 4;
    final MainActivity a;
    final Ui u;
    int mode = 0, skill = 6, humanSide = 1;
    boolean hints, solved, helped;
    String lessonId = "", status = "";
    final Random rng = new Random();
    Runnable scheduled;
    final SharedPreferences stats;

    Practice(MainActivity activity) {
        a = activity;
        u = a.u;
        stats = a.getSharedPreferences("estudio", Context.MODE_PRIVATE);
    }

    void store(SharedPreferences.Editor e) {
        e.putInt("mode", mode)
                .putInt("skill", skill)
                .putInt("humanSide", humanSide)
                .putString("lesson", lessonId)
                .putBoolean("solved", solved)
                .putBoolean("helped", helped)
                .putBoolean("hints", hints);
    }

    void restore(SharedPreferences p) {
        mode = p.getInt("mode", 0);
        skill = p.getInt("skill", 6);
        humanSide = p.getInt("humanSide", 1);
        lessonId = p.getString("lesson", "");
        solved = p.getBoolean("solved", false);
        helped = p.getBoolean("helped", false);
        hints = p.getBoolean("hints", false);
    }

    void removePending() {
        if (scheduled != null) a.main.removeCallbacks(scheduled);
        scheduled = null;
    }

    void clear() {
        removePending();
        mode = 0;
        solved = hints = helped = false;
        lessonId = "";
        status = "";
    }

    void start(Game game, int kind, boolean flip, int side, String id) {
        a.library.beforeReplace();
        clear();
        mode = kind;
        lessonId = id;
        a.game = game;
        a.flipped = flip;
        humanSide = side;
        a.go(BOARD);
        a.library.persist();
    }

    void finish() {
        clear();
        a.enabled = true;
        a.go(BOARD);
        a.library.persist();
    }

    void exit() {
        if (mode == BOT || mode == FRIEND) finish();
        else if (a.library.recent.contains("old")) a.library.previous();
        else a.newGame();
    }

    String title() {
        switch (mode) {
            case BOT:
                return "Contra Stockfish";
            case FRIEND:
                return "Dos jugadores";
            case PUZZLE:
                return "Reto táctico";
            case OPENING:
                return "Aperturas";
        }
        return "Entrenar";
    }

    void render() {
        LinearLayout p = a.page(18);
        a.heading(p, "Entrenar", R.drawable.ic_sliders_horizontal, "Configuración", a::options);
        if (!a.data.ready) {
            u.add(p, u.body("Preparando la colección…"));
            return;
        }
        StudyData.Puzzle today = a.data.day();
        LinearLayout hero = u.add(p, u.row(), MATCH, 173);
        hero.setBackground(u.shape(0xff263c30, 22, 0xff3e5c45));
        u.pad(hero, 17, 13, 14, 13);
        LinearLayout left = u.flex(hero, u.col(), WRAP);
        TextView badge = u.add(left, u.label("Reto del día"));
        badge.setTextColor(ACCENT);
        u.space(left, 6);
        u.add(left, u.line(StudyData.THEMES[today.group], a.pageWidth() < 375 ? 18 : 21, INK, 800));
        u.space(left, 5);
        u.add(
                left,
                u.line(
                        stats.contains("done" + today.id)
                                ? "Completado"
                                : "Nivel "
                                        + today.rating
                                        + "  ·  "
                                        + (Position.parse(today.fen).side == 1
                                                ? "Blancas"
                                                : "Negras"),
                        12,
                        SUB,
                        600));
        u.space(left, 13);
        LinearLayout play =
                u.primary(
                        stats.contains("done" + today.id) ? "Repetir" : "Resolver",
                        R.drawable.ic_play,
                        () -> puzzle(today));
        play.setMinimumHeight(0);
        u.add(left, play, WRAP, 40);
        u.space(hero, 10);
        BoardView mini = new BoardView(a, a.cfg);
        mini.small();
        Position pos = Position.parse(today.fen);
        mini.render(pos, Collections.emptyList(), 0, pos.side < 0, false);
        int size = Math.min(140, (a.pageWidth() - 70) * 44 / 100);
        u.add(hero, mini, size, size);
        hero.setOnClickListener(v -> puzzle(today));
        u.space(p, 15);
        LinearLayout metrics = u.add(p, u.row(), MATCH, 67);
        int completed = stats.getInt("count", 0);
        metric(metrics, "" + completed, "Resueltos", ACCENT);
        metric(metrics, "" + stats.getInt("clean", 0), "Sin pistas", BLUE);
        metric(metrics, "" + stats.getInt("streak", 0), "Días seguidos", GOLD);
        u.space(p, 12);
        u.add(p, u.label("Practicar sin conexión"));
        u.space(p, 6);
        LinearLayout group = u.add(p, u.panel());
        u.pad(group, 9, 4, 9, 4);
        u.add(
                group,
                u.item(
                        "Jugar contra Stockfish",
                        "Elige el color y la fuerza del rival",
                        R.drawable.ic_bot,
                        ACCENT,
                        () -> setup(false)));
        u.divider(group);
        u.add(
                group,
                u.item(
                        "Táctica y mates",
                        "4.000 ejercicios en 8 categorías",
                        R.drawable.ic_target,
                        BLUE,
                        this::choosePuzzle));
        u.divider(group);
        u.add(
                group,
                u.item(
                        "Aperturas",
                        "Busca por nombre, código ECO o variante",
                        R.drawable.ic_book_open,
                        GOLD,
                        this::openingList));
        u.divider(group);
        u.add(
                group,
                u.item(
                        "Dos jugadores",
                        "Un tablero para compartir el teléfono",
                        R.drawable.ic_users_round,
                        LILAC,
                        () -> match(false, false, 1, 0)));
        u.space(p, 14);
        if (mode != 0)
            u.add(
                    p,
                    u.second(
                            "Volver al entrenamiento",
                            R.drawable.ic_arrow_right,
                            () -> a.go(BOARD)));
    }

    void metric(LinearLayout row, String value, String caption, int tint) {
        LinearLayout box = u.flex(row, u.col(), MATCH);
        box.setGravity(Gravity.CENTER);
        u.add(box, u.center(value, 22, tint, 800), MATCH, 32);
        u.add(box, u.center(caption, 12, SUB, 600), MATCH, 22);
    }

    void setup(boolean here) {
        Ui.Sheet s = u.sheet(here ? "Entrenar desde aquí" : "Jugar contra Stockfish");
        int[] side = {0}, level = {skill};
        s.message(
                here
                        ? "La práctica comienza en la posición actual."
                        : "Juega una partida local. Las pistas aparecen solo cuando las pidas.");
        u.add(s.content, u.label("Tu color"));
        u.space(s.content, 8);
        u.add(
                s.content,
                u.segment(new String[] {"Blancas", "Negras", "Al azar"}, 0, x -> side[0] = x));
        u.space(s.content, 10);
        u.add(s.content, u.slider("Fuerza de Stockfish", 0, 20, skill, "", v -> level[0] = v));
        s.message(
                "0 es el nivel más accesible del motor y 20 el más fuerte. Las respuestas tienen un"
                    + " tiempo de cálculo limitado para que la partida avance.");
        s.actionButton(
                "Empezar partida",
                R.drawable.ic_play,
                () -> {
                    s.close();
                    match(
                            here,
                            true,
                            side[0] == 2 ? (rng.nextBoolean() ? 1 : -1) : side[0] == 0 ? 1 : -1,
                            level[0]);
                });
        if (here)
            u.add(
                    s.content,
                    u.second(
                            "Jugar con otra persona",
                            R.drawable.ic_users_round,
                            () -> {
                                s.close();
                                match(true, false, 1, 0);
                            }));
        s.show();
    }

    void match(boolean here, boolean bot, int side, int level) {
        Game game = new Game(here ? new Position(a.game.now.pos) : Position.start());
        game.event = bot ? "Práctica con Stockfish" : "Partida local";
        game.date = java.time.LocalDate.now().toString().replace('-', '.');
        if (bot) {
            game.white = side > 0 ? "Tú" : "Stockfish 19";
            game.black = side < 0 ? "Tú" : "Stockfish 19";
            skill = level;
        }
        start(game, bot ? BOT : FRIEND, side < 0, side, "");
    }

    void choosePuzzle() {
        Ui.Sheet s = u.sheet("Táctica y mates");
        String[] levels = {
            "Encuentra el jaque mate",
            "Fuerza el mate en dos",
            "Calcula tres jugadas",
            "Menos de 1100",
            "1100 a 1449",
            "1450 a 1799",
            "1800 a 2149",
            "2150 o más"
        };
        for (int i = 0; i < 8; i++) {
            int n = i;
            s.row(
                    StudyData.THEMES[i],
                    levels[i] + "   ·   " + stats.getInt("group" + i, 0) + "/500",
                    i < 3 ? R.drawable.ic_chess_king : R.drawable.ic_target,
                    Settings.ARROWS[i % 5],
                    () -> randomPuzzle(n));
        }
        s.show();
    }

    void randomPuzzle(int k) {
        ArrayList<StudyData.Puzzle> pool = new ArrayList<>();
        for (StudyData.Puzzle p : a.data.puzzles)
            if (p.group == k && !stats.contains("done" + p.id)) pool.add(p);
        if (pool.isEmpty()) for (StudyData.Puzzle p : a.data.puzzles) if (p.group == k) pool.add(p);
        if (!pool.isEmpty()) puzzle(pool.get(rng.nextInt(pool.size())));
    }

    void puzzle(StudyData.Puzzle p) {
        Game g = new Game(Position.parse(p.fen));
        g.event = "Ejercicio " + p.id;
        start(g, PUZZLE, g.root.pos.side < 0, g.root.pos.side, p.id);
    }

    void openingList() {
        if (!a.data.ready) {
            u.toast("Preparando las aperturas…");
            return;
        }
        Ui.Sheet s = u.sheet("Explorar aperturas");
        EditText q =
                u.add(s.content, u.input("Nombre o código, por ejemplo B90", false), MATCH, 50);
        u.space(s.content, 9);
        LinearLayout items = u.add(s.content, u.col());
        ArrayList<StudyData.Opening> all = new ArrayList<>(a.data.openings.values());
        String popular =
                "|Apertura italiana|Defensa siciliana|Apertura española|Gambito de dama|Defensa"
                    + " Caro-Kann|Defensa francesa|Apertura inglesa|Sistema Londres|Defensa india"
                    + " de rey|Apertura escocesa|";
        Set<String> shown = new HashSet<>();
        List<StudyData.Opening> leaders = new ArrayList<>();
        all.sort(Comparator.comparingInt(op -> op.steps.length()));
        for (StudyData.Opening op : all)
            if (popular.contains("|" + op.name + "|") && shown.add(op.name)) leaders.add(op);
        leaders.sort(Comparator.comparingInt(op -> popular.indexOf("|" + op.name + "|")));
        all.removeAll(leaders);
        all.addAll(0, leaders);
        Consumer<String> refresh =
                value -> {
                    String key = StudyData.normalized(value);
                    items.removeAllViews();
                    List<StudyData.Opening> found = new ArrayList<>();
                    for (StudyData.Opening op : all) {
                        if (key.isEmpty() || op.search.contains(key)) found.add(op);
                    }
                    if (found.isEmpty())
                        u.add(
                                items,
                                u.body("Sin coincidencias. Prueba con otro nombre o código ECO."));
                    else openingPage(s, items, found, 0);
                };
        q.addTextChangedListener(
                new TextWatcher() {
                    public void beforeTextChanged(
                            CharSequence s, int start, int count, int after) {}

                    public void onTextChanged(CharSequence s, int start, int before, int count) {}

                    public void afterTextChanged(Editable s) {
                        refresh.accept(s.toString());
                    }
                });
        refresh.accept("");
        s.show();
    }

    void openingPage(Ui.Sheet s, LinearLayout list, List<StudyData.Opening> entries, int start) {
        int end = Math.min(start + 18, entries.size());
        for (StudyData.Opening op : entries.subList(start, end)) {
            LinearLayout row = u.add(list, u.row());
            u.pad(row, 3, 12, 3, 12);
            u.add(row, u.badge(op.eco, BLUE), WRAP, WRAP);
            u.space(row, 12);
            LinearLayout desc = u.flex(row, u.col(), WRAP);
            u.add(desc, u.text(op.name, 14, INK, 700));
            u.space(desc, 3);
            List<Game.Node> seq = op.create().line();
            StringBuilder shortLine = new StringBuilder();
            int startAt = Math.max(1, seq.size() - 6);
            if (startAt > 1) shortLine.append("… ");
            for (int j = startAt; j < seq.size(); j++) {
                Game.Node step = seq.get(j);
                if (j == startAt || step.parent.pos.side == 1)
                    shortLine.append(step.before()).append(' ');
                shortLine.append(step.notation(a.cfg.spanish)).append(' ');
            }
            u.add(desc, u.line(shortLine.toString().trim(), 12, SUB, 550));
            u.space(row, 5);
            u.add(row, u.icon(R.drawable.ic_chevron_right, FAINT), 17, 17);
            row.setBackground(u.tap(0, 10, 0));
            row.setOnClickListener(
                    v -> {
                        s.close();
                        openingInfo(op);
                    });
            u.divider(list);
        }
        if (end < entries.size()) {
            LinearLayout b =
                    u.add(list, u.second("Mostrar más", R.drawable.ic_chevron_down, () -> {}));
            b.setOnClickListener(
                    v -> {
                        list.removeView(b);
                        openingPage(s, list, entries, end);
                    });
        }
    }

    void openingInfo(StudyData.Opening op) {
        Ui.Sheet s = u.sheet("Apertura " + op.eco);
        u.add(s.content, u.text(op.name, 18, INK, 800));
        u.space(s.content, 10);
        Game preview = op.create();
        StringBuilder line = new StringBuilder();
        for (Game.Node n : preview.line())
            if (n.parent != null) {
                if (n.parent.pos.side == 1) line.append(n.before()).append(' ');
                line.append(n.notation(a.cfg.spanish)).append(' ');
            }
        s.message(line.toString());
        s.actionButton(
                "Practicar de memoria",
                R.drawable.ic_target,
                () -> {
                    s.close();
                    opening(op);
                });
        u.add(
                s.content,
                u.second(
                        "Analizar la posición final",
                        R.drawable.ic_grid_2x2,
                        () -> {
                            s.close();
                            a.open(preview, false);
                        }),
                MATCH,
                46);
        s.show();
    }

    void opening(StudyData.Opening op) {
        Game g = new Game(Position.start());
        g.event = op.name;
        start(g, OPENING, false, 1, op.key);
    }

    StudyData.Puzzle puzzle() {
        return a.data.ready ? a.data.ids.get(lessonId) : null;
    }

    StudyData.Opening book() {
        return a.data.ready ? a.data.openings.get(lessonId) : null;
    }

    int expected() {
        int index = a.game.now.ply;
        if (mode == PUZZLE && puzzle() != null) {
            int[] m = puzzle().moves;
            return index >= m.length ? 0 : m[index];
        }
        if (mode == OPENING && book() != null) {
            String[] m = book().steps.split(" ");
            return index >= m.length ? 0 : code(m[index]);
        }
        return 0;
    }

    void panel(LinearLayout parent) {
        LinearLayout box = u.add(parent, u.panel());
        u.margins(box, 0, 7, 0, 0);
        if (mode == PUZZLE || mode == OPENING) {
            if (!a.data.ready) {
                u.add(box, u.body("Preparando el ejercicio…"));
                return;
            }
            StudyData.Puzzle p = puzzle();
            String title =
                    mode == OPENING && book() != null
                            ? book().name
                            : p != null
                                    ? StudyData.THEMES[p.group] + "  ·  " + p.rating
                                    : "Práctica";
            u.add(box, u.text(solved ? "¡Completado!" : title, 17, solved ? ACCENT : INK, 800));
            u.space(box, 7);
            String desc =
                    mode == OPENING
                            ? "Juega la línea de memoria con ambos colores."
                            : p != null && p.group == 0
                                    ? "Encuentra la jugada que da jaque mate."
                                    : "Encuentra la mejor jugada. Alfil responde por el rival.";
            u.add(
                    box,
                    u.body(
                            solved
                                    ? (helped
                                            ? "Repítelo sin pistas para afianzar la idea."
                                            : "Resolviste la línea sin pistas.")
                                    : status.isEmpty() ? desc : status));
            u.space(box, 13);
            LinearLayout actions = u.add(box, u.row(), MATCH, 44);
            if (solved) {
                u.flex(actions, u.second("Analizar", R.drawable.ic_grid_2x2, this::finish), 44);
                u.space(actions, 7);
                u.flex(
                        actions,
                        u.primary(
                                mode == PUZZLE ? "Siguiente" : "Repetir",
                                R.drawable.ic_arrow_right,
                                () -> {
                                    if (mode == PUZZLE && p != null) randomPuzzle(p.group);
                                    else if (book() != null) opening(book());
                                }),
                        44);
            } else {
                u.flex(actions, u.second("Pista", R.drawable.ic_lightbulb, this::hint), 44);
                u.space(actions, 7);
                u.flex(actions, u.second("Solución", R.drawable.ic_eye, this::solution), 44);
            }
        } else {
            String title = a.arena.outcome;
            if (title == null)
                title = mode == BOT ? "Stockfish 19  ·  Nivel " + skill : "Partida local";
            u.add(box, u.text(title, 17, INK, 800));
            u.space(box, 6);
            String desc =
                    mode == BOT
                            ? (a.game.now.pos.side == humanSide
                                    ? "Tu turno"
                                    : "Stockfish está pensando…")
                            : "Juegan " + a.game.now.pos.who().toLowerCase(Locale.ROOT);
            if (a.arena.outcome != null) desc = "Resultado  " + a.game.now.result(a.arena.legal);
            u.add(box, u.body(status.isEmpty() ? desc : status));
            u.space(box, 12);
            LinearLayout r = u.add(box, u.row(), MATCH, 45);
            if (a.arena.outcome == null)
                u.flex(r, u.second("Pista", R.drawable.ic_lightbulb, this::hint), 45);
            else
                u.flex(
                        r,
                        u.second(
                                "Informe",
                                R.drawable.ic_chart_spline,
                                () -> {
                                    finish();
                                    a.review();
                                }),
                        45);
            u.space(r, 8);
            u.flex(r, u.primary("Analizar", R.drawable.ic_grid_2x2, this::finish), 45);
        }
    }

    void updatePanel() {
        a.arena.extras.removeAllViews();
        panel(a.arena.extras);
    }

    boolean intercept(int m) {
        if (solved) return true;
        if (mode == BOT && a.game.now.pos.side != humanSide) return true;
        if (mode == PUZZLE || mode == OPENING) {
            if (!a.data.ready || mode == PUZZLE && a.game.now.pos.side != humanSide) return true;
            Position p = a.game.now.pos;
            boolean mate =
                    mode == PUZZLE && p.after(m).inCheck(-p.side) && p.after(m).legal().isEmpty();
            if (m != expected() && !mate) {
                status =
                        mode == PUZZLE
                                ? "Prueba otra jugada. " + (puzzle() == null ? "" : puzzle().idea())
                                : "Esa jugada no pertenece a la variante elegida. Vuelve a"
                                      + " intentarlo.";
                a.arena.board.flash(b(m));
                updatePanel();
                return true;
            }
            if (mate && m != expected()) solved = true;
            status = "¡Bien! Sigue con la línea.";
        } else status = "";
        hints = false;
        return false;
    }

    void resolved() {
        solved = true;
        a.arena.board.active = false;
        if (mode == PUZZLE && puzzle() != null && !stats.contains("done" + lessonId)) {
            SharedPreferences.Editor edit =
                    stats.edit()
                            .putBoolean("done" + lessonId, true)
                            .putInt("count", stats.getInt("count", 0) + 1);
            int k = puzzle().group;
            edit.putInt("group" + k, stats.getInt("group" + k, 0) + 1);
            if (!helped) edit.putInt("clean", stats.getInt("clean", 0) + 1);
            long day = java.time.LocalDate.now().toEpochDay(), prev = stats.getLong("day", 0);
            if (day != prev)
                edit.putInt("streak", day == prev + 1 ? stats.getInt("streak", 0) + 1 : 1)
                        .putLong("day", day);
            edit.apply();
        }
        updatePanel();
        a.library.persist();
    }

    void turn() {
        removePending();
        if (!a.foreground || mode == 0) return;
        Arena arena = a.arena;
        Game.Node n = a.game.now;
        if (mode == PUZZLE || mode == OPENING) {
            if (!a.data.ready) {
                arena.board.active = false;
                return;
            }
            if (expected() == 0 || solved) {
                resolved();
                return;
            }
            if (mode == PUZZLE && n.pos.side != humanSide) {
                arena.board.active = false;
                int move = expected();
                scheduled =
                        () -> {
                            if (a.game.now != n
                                    || a.page != BOARD
                                    || mode != PUZZLE
                                    || a.editor != null
                                    || a.report != null
                                    || !a.foreground) return;
                            a.game.play(move);
                            arena.refresh(true);
                            a.library.persist();
                        };
                a.main.postDelayed(scheduled, 440);
            } else arena.board.active = true;
            return;
        }
        if (mode == BOT && n.pos.side != humanSide && arena.outcome == null) {
            arena.board.active = false;
            Engine.Params p = new Engine.Params(a.cfg);
            p.lines = 1;
            p.skill = skill;
            p.depth = Math.min(a.cfg.depth, Math.max(2, 4 + skill));
            p.millis = 350 + 85 * skill;
            a.engine.analyze(
                    n,
                    p,
                    r -> {
                        if (!r.done || a.game.now != n || mode != BOT || a.page != BOARD) return;
                        if (r.error != null || !arena.legal.contains(r.best)) {
                            status =
                                    "El motor se detuvo. Vuelve a abrir el tablero para"
                                        + " reintentar.";
                            updatePanel();
                            return;
                        }
                        scheduled =
                                () -> {
                                    if (a.game.now != n
                                            || mode != BOT
                                            || !a.foreground
                                            || a.page != BOARD
                                            || a.editor != null
                                            || a.report != null) return;
                                    a.game.play(r.best);
                                    status = "";
                                    a.arena.refresh(true);
                                    a.library.persist();
                                };
                        a.main.postDelayed(scheduled, 300);
                    });
        } else arena.board.active = arena.outcome == null;
    }

    void hint() {
        if (solved) return;
        if (mode == PUZZLE || mode == OPENING) {
            if (expected() == 0 || !a.arena.board.active) return;
            int m = expected();
            status =
                    "Mira "
                            + sq(a(m))
                            + ". "
                            + (mode == PUZZLE && puzzle() != null
                                    ? puzzle().idea()
                                    : "Busca la siguiente jugada de la apertura.");
            helped = true;
            a.arena.board.highlight(a(m));
            updatePanel();
            a.library.persist();
            return;
        }
        if (mode == BOT && a.game.now.pos.side != humanSide) return;
        Game.Node n = a.game.now;
        Engine.Params p = new Engine.Params(a.cfg);
        p.lines = 1;
        p.millis = 2500;
        status = "Buscando una pista…";
        updatePanel();
        a.engine.analyze(
                n,
                p,
                r -> {
                    if (!r.done || a.game.now != n) return;
                    if (!a.arena.legal.contains(r.best)) {
                        status = "No hay una pista disponible.";
                        updatePanel();
                        return;
                    }
                    hints = true;
                    a.arena.current = r;
                    a.arena.board.arrows(r.best);
                    a.arena.gaugeScore = r.top() == null ? 0 : r.top().score;
                    a.arena.updateGauge();
                    status = StudyData.plan(n.pos, r.best);
                    updatePanel();
                });
    }

    void solution() {
        int m = expected();
        if (m == 0 || !a.arena.board.active) return;
        helped = true;
        a.arena.board.highlight(-1);
        a.arena.board.arrows(m);
        status =
                "Prueba "
                        + (a.cfg.spanish ? es(a.game.now.pos.san(m)) : a.game.now.pos.san(m))
                        + ". "
                        + StudyData.plan(a.game.now.pos, m);
        updatePanel();
        a.library.persist();
    }

    void undo() {
        Game.Node n = a.game.now.parent;
        if (n == null) return;
        if (mode == BOT && n.pos.side != humanSide && n.parent != null) n = n.parent;
        status = "";
        a.moveTo(n);
    }
}
