package dev.alfil;

import static dev.alfil.MainActivity.*;
import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;

import java.util.*;

final class Arena {
    final MainActivity a;
    final Ui u;
    final Settings cfg;
    LinearLayout root, side, turnRow, extras, strip, engineBox, engineBody, navButtons;
    TextView turn, score, opening, depth, detail;
    Gauge gauge;
    ImageView toggle, sideIcon;
    BoardView board;
    HorizontalScrollView timeline;
    Engine.Analysis current;
    List<Integer> legal = Collections.emptyList();
    String outcome;
    boolean running;
    int gaugeScore;
    Runnable pending;

    Arena(MainActivity owner) {
        a = owner;
        u = a.u;
        cfg = a.cfg;
    }

    void render() {
        boolean wide =
                a.stage.getWidth() > u.dp(670) && a.stage.getWidth() > a.stage.getHeight() * 1.18;
        if (wide) {
            LinearLayout both = u.row();
            u.pad(both, 14, 0, 14, 0);
            a.stage.addView(both, new FrameLayout.LayoutParams(MATCH, MATCH));
            int w =
                    Math.min(
                            (int) (a.stage.getHeight() / u.density) - 37,
                            (int) (a.stage.getWidth() / u.density * .53));
            root = u.add(both, u.col(), Math.max(200, w), WRAP);
            u.space(both, 16);
            side = u.col();
            u.pad(side, 0, 0, 0, 14);
            u.flex(both, u.scroll(side), MATCH);
        } else root = side = a.page(14);
        int total = a.availableHeight();
        boolean compact = !wide && total <= 620;
        LinearLayout head = u.add(side, u.row(), MATCH, compact ? 46 : 54);
        if (a.practice.mode == 0) {
            u.add(head, u.icon(R.drawable.logo, ACCENT), 32, 34);
            u.space(head, 3);
            TextView brand = u.add(head, u.line("Alfil", 25, INK, 800), WRAP, WRAP);
            brand.setLetterSpacing(-.04f);
            u.end(head);
            LinearLayout imp =
                    u.button(
                            "Importar",
                            R.drawable.ic_arrow_down_to_line,
                            SOFT,
                            INK,
                            a.library::importMenu);
            imp.setMinimumHeight(0);
            u.pad(imp, 13, 5, 13, 5);
            u.add(head, imp, WRAP, 38);
            u.space(head, 7);
            u.add(
                    head,
                    u.action(
                            R.drawable.ic_sliders_horizontal,
                            "Configuración",
                            INK,
                            SOFT,
                            40,
                            20,
                            a::options),
                    40,
                    40);
        } else {
            u.add(
                    head,
                    u.action(
                            R.drawable.ic_chevron_left,
                            "Terminar práctica",
                            INK,
                            SOFT,
                            38,
                            20,
                            a.practice::exit),
                    38,
                    38);
            u.space(head, 10);
            u.flex(head, u.line(a.practice.title(), 20, INK, 800), MATCH);
            u.add(
                    head,
                    u.action(
                            R.drawable.ic_sliders_horizontal,
                            "Configuración",
                            INK,
                            SOFT,
                            40,
                            20,
                            a::options),
                    40,
                    40);
        }
        turnRow = u.add(root, u.row(), MATCH, compact ? 27 : 32);
        sideIcon = u.add(turnRow, u.icon(R.drawable.ic_chess_pawn, INK), 18, 18);
        u.space(turnRow, 5);
        turn = u.add(turnRow, u.line("", 13.5f, INK, 750), WRAP, MATCH);
        u.space(turnRow, 10);
        opening = u.flex(turnRow, u.line("", 12.5f, SUB, 600), MATCH);
        opening.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        opening.setOnClickListener(v -> openingInfo());
        board = new BoardView(a, cfg);
        board.onMove = this::human;
        int target = total - 348 - Math.min(3, cfg.lines) * 8;
        int sz =
                wide
                        ? WRAP
                        : Math.min(
                                a.pageWidth() - 28,
                                Math.max(Math.max(274, a.pageWidth() - 65), target));
        if (a.practice.mode != 0 && !wide)
            sz = Math.min(a.pageWidth() - 28, Math.max(274, total - 320));
        if (compact)
            sz =
                    Math.min(
                            a.pageWidth() - 28,
                            Math.max(240, Math.min(a.pageWidth() - 49, total - 230)));
        if (wide) u.add(root, board, MATCH, WRAP);
        else {
            u.add(root, board, sz, sz);
            ((LinearLayout.LayoutParams) board.getLayoutParams()).gravity =
                    Gravity.CENTER_HORIZONTAL;
        }
        LinearLayout bar = u.add(side, u.row(), MATCH, compact ? 20 : 25);
        u.pad(bar, 1, 0, 1, 0);
        gauge = u.flex(bar, new Gauge(a), 7);
        u.space(bar, 11);
        score = u.add(bar, u.center("—", 13, INK, 800), WRAP, WRAP);
        bar.setOnClickListener(
                v ->
                        u.alert(
                                "Barra de evaluación",
                                "La cifra se da desde el lado de las blancas. Un valor positivo las"
                                    + " favorece y uno negativo favorece a las negras. M3 significa"
                                    + " mate en tres. La barra resume la ventaja estimada por el"
                                    + " motor."));
        timeline = new HorizontalScrollView(a);
        timeline.setHorizontalScrollBarEnabled(false);
        timeline.setOverScrollMode(View.OVER_SCROLL_NEVER);
        strip = u.row();
        timeline.addView(strip, new FrameLayout.LayoutParams(WRAP, MATCH));
        navButtons = u.add(side, u.row(), MATCH, 43);
        engineBox = u.add(side, u.col());
        engineBox.setBackground(u.shape(SURFACE, 20, RIM));
        u.pad(engineBox, 11, 7, 11, 5);
        u.margins(engineBox, 0, 6, 0, 0);
        LinearLayout eh = u.add(engineBox, u.row(), MATCH, 35);
        View dot = new View(a);
        dot.setBackground(u.shape(ACCENT, 5));
        u.add(eh, dot, 8, 8);
        u.space(eh, 8);
        TextView name = u.flex(eh, u.line("Stockfish 19", 16, INK, 800), MATCH);
        name.setOnClickListener(v -> a.options.show(true));
        depth = u.add(eh, u.center("Prof. " + cfg.depth, 12.5f, ACCENT, 800), WRAP, 32);
        depth.setBackground(u.tap(MOSS, 10, 0));
        u.pad(depth, 11, 0, 11, 0);
        depth.setOnClickListener(v -> a.options.show(true));
        u.space(eh, 5);
        toggle =
                u.add(
                        eh,
                        u.action(
                                R.drawable.ic_pause,
                                "Pausar el motor",
                                SUB,
                                0,
                                36,
                                19,
                                this::toggle),
                        36,
                        36);
        engineBody = u.add(engineBox, u.col());
        u.space(engineBox, 2);
        detail = u.add(engineBox, u.line("", 11.5f, SUB, 550), MATCH, 22);
        detail.setOnClickListener(v -> a.options.show(true));
        LinearLayout shortcuts = u.add(engineBox, u.row(), MATCH, 38);
        LinearLayout coachBtn =
                u.flex(
                        shortcuts,
                        u.button("Entrenador", R.drawable.ic_graduation_cap, 0, SUB, this::coach),
                        38);
        LinearLayout reportBtn =
                u.flex(
                        shortcuts,
                        u.button("Informe", R.drawable.ic_chart_spline, 0, SUB, a::review),
                        38);
        for (LinearLayout button : new LinearLayout[] {coachBtn, reportBtn}) {
            u.pad(button, 2, 3, 2, 3);
            button.setMinimumHeight(0);
            ((TextView) button.getChildAt(2)).setTextSize(13);
        }
        extras = u.add(side, u.col());
        refresh(false);
    }

    void nav(int ico, String desc, boolean enabled, Runnable cb) {
        ImageView button = u.action(ico, desc, enabled ? INK : 0xff4d5a54, 0, 44, 22, cb);
        button.setEnabled(enabled);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (a.practice.mode == 0 && a.game.root.next() != null) {
            int size = a.pageWidth() < 365 ? 32 : 37;
            u.add(navButtons, button, size, 43);
            u.pad(button, 6, 7, 6, 7);
        } else u.flex(navButtons, button, 43);
    }

    void controls() {
        Game g = a.game;
        Game.Node n = g.now;
        boolean mode = a.practice.mode != 0;
        navButtons.removeAllViews();
        nav(R.drawable.ic_repeat_2, "Girar tablero", true, a::flip);
        if (!mode && g.root.next() == null) {
            nav(
                    R.drawable.ic_square_pen,
                    "Editar posición",
                    true,
                    () -> a.positionEditor(n.pos, null, a.flipped));
            nav(
                    R.drawable.ic_chess_knight,
                    "Entrenar desde aquí",
                    outcome == null,
                    () -> a.practice.setup(true));
            nav(R.drawable.ic_bookmark, "Guardar posición", true, a.library::save);
            nav(R.drawable.ic_share_2, "Compartir posición", true, a.library::exportMenu);
        } else if (!mode) {
            nav(R.drawable.ic_skip_back, "Ir al inicio", n != g.root, () -> a.moveTo(g.root));
            nav(
                    R.drawable.ic_chevron_left,
                    "Jugada anterior",
                    n.parent != null,
                    () -> a.moveTo(n.parent));
            u.flex(navButtons, timeline, 39);
            nav(
                    R.drawable.ic_chevron_right,
                    "Jugada siguiente",
                    n.next() != null,
                    () -> a.moveTo(n.next()));
            nav(
                    R.drawable.ic_skip_forward,
                    "Ir al final",
                    n.next() != null,
                    () -> a.moveTo(n.end()));
        } else {
            nav(
                    R.drawable.ic_undo_2,
                    "Deshacer",
                    n.parent != null
                            && a.practice.mode != Practice.PUZZLE
                            && a.practice.mode != Practice.OPENING,
                    a.practice::undo);
            nav(R.drawable.ic_lightbulb, "Pista", outcome == null, a.practice::hint);
            nav(R.drawable.ic_chart_spline, "Revisar en análisis", true, a.practice::finish);
        }
        nav(R.drawable.ic_ellipsis, "Más opciones", true, this::menu);
        strip.removeAllViews();
        if (g.root.next() == null || mode) {
            timeline.setVisibility(View.GONE);
            return;
        }
        timeline.setVisibility(View.VISIBLE);
        List<Game.Node> all = g.line();
        int begin = Math.max(1, n.ply - 35), end = Math.min(all.size(), n.ply + 45);
        if (begin > 1) u.add(strip, u.center("…", 13, SUB, 600), 24, MATCH);
        for (int i = begin; i < end; i++) {
            Game.Node entry = all.get(i);
            if (entry.parent.pos.side == 1 || i == begin) {
                TextView no = u.add(strip, u.center(entry.before(), 12.5f, FAINT, 600), WRAP, 32);
                u.pad(no, 6, 0, 2, 0);
            }
            boolean selected = entry == n;
            String san =
                    entry.notation(cfg.spanish)
                            + (entry.parent.children.size() > 1 ? " ▾" : "")
                            + (entry.note.isEmpty() ? "" : " ·");
            TextView t = u.add(strip, u.center(san, 13f, selected ? ACCENT : INK, 700), WRAP, 32);
            u.pad(t, 7, 0, 7, 0);
            t.setBackground(u.tap(selected ? MOSS : 0, 10, 0));
            if (!mode) {
                if (entry.parent.children.size() > 1) t.setTooltipText("Cambiar variante");
                t.setOnClickListener(
                        v -> {
                            if (a.game.now == entry && entry.parent.children.size() > 1)
                                branches(entry.parent);
                            else a.moveTo(entry);
                        });
                t.setOnLongClickListener(
                        v -> {
                            a.moveTo(entry);
                            if (entry.parent.children.size() > 1) branches(entry.parent);
                            else note();
                            return true;
                        });
            }
            if (selected)
                timeline.post(
                        () ->
                                timeline.scrollTo(
                                        Math.max(
                                                0,
                                                t.getLeft()
                                                        - (timeline.getWidth() - t.getWidth()) / 2),
                                        0));
        }
        if (n == g.root) timeline.post(() -> timeline.scrollTo(0, 0));
    }

    void refresh(boolean animate) {
        stop();
        current = null;
        gaugeScore = 0;
        Game.Node n = a.game.now;
        legal = n.pos.legal();
        outcome = n.outcome(legal);
        board.active = outcome == null || (!legal.isEmpty() && a.practice.mode == 0);
        board.render(n.pos, legal, n.move, a.flipped, animate);
        board.arrows();
        controls();
        updateTitle();
        updateGauge();
        extras.removeAllViews();
        if (a.practice.mode == 0) {
            engineBox.setVisibility(View.VISIBLE);
            if (!n.note.isEmpty()) {
                u.space(extras, 7);
                u.add(
                        extras,
                        u.item(
                                "Comentario",
                                n.note,
                                R.drawable.ic_message_square_text,
                                GOLD,
                                this::note));
            }
            if (n.children.size() > 1)
                u.add(
                        extras,
                        u.item(
                                n.children.size() + " continuaciones",
                                "Elige una variante",
                                R.drawable.ic_git_branch,
                                BLUE,
                                () -> branches(n)));

        } else {
            engineBox.setVisibility(View.GONE);
            a.practice.panel(extras);
        }
        analyze();
    }

    void updateTitle() {
        if (turn == null) return;
        Game.Node n = a.game.now;
        Position pos = n.pos;
        sideIcon.clearColorFilter();
        sideIcon.setImageBitmap(BoardView.graphic(a, cfg, pos.side * P));
        sideIcon.setBackground(u.shape(pos.side < 0 ? 0xff93a39a : 0, 6));
        turn.setText(
                pos.inCheck(pos.side)
                        ? pos.who() + " en jaque"
                        : "Juegan " + (pos.side == 1 ? "blancas" : "negras"));
        StudyData.Opening op = a.data.lookup(n);
        String title =
                op != null
                        ? op.shortName()
                        : (n == a.game.root && n.pos.fen().equals(INITIAL)
                                ? "Posición inicial"
                                : "Jugada " + pos.number);
        if (n == a.game.root && !a.game.white.equals("Blancas")) title = a.game.name();
        if (a.practice.mode == Practice.PUZZLE) title = "Reto táctico";
        if (a.practice.mode == Practice.OPENING) title = "Memoriza la línea";
        if (outcome != null) title = outcome;
        opening.setText(title);
        opening.setTextColor(outcome != null ? ACCENT : SUB);
    }

    void openingInfo() {
        StudyData.Opening op = a.data.lookup(a.game.now);
        if (op == null) {
            if (a.practice.mode == 0) a.practice.openingList();
            return;
        }
        Ui.Sheet s = u.sheet("Apertura " + op.eco);
        u.add(s.content, u.text(op.name, 17, INK, 750));
        u.space(s.content, 9);
        StringBuilder b = new StringBuilder();
        for (Game.Node n : op.create().line())
            if (n.parent != null) {
                if (n.parent.pos.side == 1) b.append(n.before()).append(' ');
                b.append(n.notation(cfg.spanish)).append(' ');
            }
        s.message(b.toString());
        s.actionButton(
                "Practicar esta apertura",
                R.drawable.ic_target,
                () -> {
                    s.close();
                    a.practice.opening(op);
                });
        s.show();
    }

    void updateGauge() {
        if (gauge == null) return;
        gauge.set(gaugeScore, a.flipped);
        boolean show = a.practice.mode == 0 || a.practice.hints;
        score.setText(
                outcome != null
                        ? a.game.now.result(legal)
                        : show && current != null && current.top() != null
                                ? Engine.format(gaugeScore)
                                : "—");
    }

    void stop() {
        if (a.practice != null) a.practice.removePending();
        if (pending != null) a.main.removeCallbacks(pending);
        pending = null;
        running = false;
        a.engine.cancel();
    }

    void analyze() {
        if (a.page != BOARD || a.editor != null || a.report != null || board == null) return;
        stop();
        if (a.practice.mode != 0) {
            a.practice.turn();
            return;
        }
        if (outcome != null) {
            gaugeScore = outcome.startsWith("Jaque") ? -a.game.now.pos.side * Engine.MATE : 0;
            a.game.now.remember(31, gaugeScore, 0);
            updateGauge();
            message(
                    outcome,
                    legal.isEmpty()
                            ? "La partida terminó."
                            : "Puedes seguir explorando la posición.");
            return;
        }
        if (!a.enabled) {
            message("Motor en pausa", "Toca el botón de inicio para analizar.");
            return;
        }
        if (!a.foreground) return;
        running = true;
        if (current == null) message("Analizando…", "Calculando las mejores jugadas");
        else toggleState();
        Game.Node requested = a.game.now;
        Engine.Params p = new Engine.Params(cfg);
        p.lines = Math.min(legal.size(), cfg.lines);
        pending =
                () ->
                        a.engine.analyze(
                                requested,
                                p,
                                result -> {
                                    if (a.game.now != requested
                                            || a.page != BOARD
                                            || a.report != null
                                            || a.editor != null) return;
                                    current = result;
                                    running = !result.done;
                                    if (result.error != null) {
                                        message("Motor detenido", result.error);
                                        return;
                                    }
                                    if (result.done
                                            && result.top() != null
                                            && legal.contains(result.best))
                                        requested.remember(
                                                result.top().depth,
                                                result.top().score,
                                                result.best);
                                    showAnalysis();
                                });
        a.main.postDelayed(pending, 85);
    }

    void toggleState() {
        boolean paused = !a.enabled;
        int res =
                paused
                        ? R.drawable.ic_play
                        : current != null && current.error != null
                                ? R.drawable.ic_refresh_cw
                                : R.drawable.ic_pause;
        String desc =
                paused
                        ? "Iniciar motor"
                        : current != null && current.error != null
                                ? "Volver a analizar"
                                : "Pausar motor";
        toggle.setImageResource(res);
        toggle.setContentDescription(desc);
        toggle.setTooltipText(desc);
        toggle.setVisibility(outcome == null ? View.VISIBLE : View.GONE);
        depth.setText(
                "Prof. "
                        + (current != null && current.top() != null && running
                                ? current.top().depth + "/"
                                : "")
                        + cfg.depth);
    }

    void toggle() {
        if (a.enabled && (current == null || current.error == null)) {
            a.enabled = false;
            stop();
            toggleState();
            current = null;
            board.arrows();
            gaugeScore = 0;
            updateGauge();
            message("Motor en pausa", "Toca el botón de inicio para analizar.");
        } else {
            a.enabled = true;
            analyze();
        }
    }

    void message(String title, String info) {
        toggleState();
        engineBody.removeAllViews();
        detail.setVisibility(View.VISIBLE);
        u.add(engineBody, u.text(title, 16, INK, 750), MATCH, 41);
        detail.setText(info);
        detail.setSingleLine(false);
        detail.setMaxLines(3);
        detail.getLayoutParams().height = WRAP;
        detail.setMinHeight(u.dp(22));
        detail.requestLayout();
    }

    String[] notation(Engine.Line l, int count) {
        ArrayList<String> text = new ArrayList<>();
        Position p = a.game.now.pos;
        if (l != null && l.pv != null)
            for (int j = 0; j < Math.min(l.pv.length, count); j++) {
                int m = l.pv[j];
                List<Integer> all = j == 0 ? legal : p.legal();
                if (!all.contains(m)) break;
                String san = p.san(m, all);
                text.add(cfg.spanish ? es(san) : san);
                p = p.after(m);
            }
        return text.toArray(new String[0]);
    }

    void showAnalysis() {
        if (current == null || current.top() == null) return;
        toggleState();
        Engine.Line best = current.top();
        gaugeScore = best.score;
        updateGauge();
        engineBody.removeAllViews();
        ArrayList<Integer> arrows = new ArrayList<>();
        for (int i = 0; i < current.lines.length; i++) {
            Engine.Line l = current.lines[i];
            if (l == null) continue;
            int m = l.move();
            if (!legal.contains(m) || arrows.contains(m)) continue;
            arrows.add(m);
            String[] san = notation(l, 9);
            if (san.length == 0) continue;
            int accent = Settings.ARROWS[i];
            LinearLayout r = u.add(engineBody, u.row(), MATCH, i == 0 ? 41 : 37);
            r.setBackground(u.tap(i == 0 ? 0xff2a3928 : 0, 12, 0));
            u.pad(r, 9, 0, 8, 0);
            TextView rank = u.add(r, u.center("" + (i + 1), 12, i == 0 ? ON : accent, 800), 22, 22);
            rank.setBackground(u.shape(i == 0 ? ACCENT : alpha(accent, 32), 8));
            u.space(r, 9);
            TextView name =
                    u.add(
                            r,
                            u.line(san[0], i == 0 ? 17 : 15, i == 0 ? ACCENT : INK, 800),
                            WRAP,
                            MATCH);
            name.setMinWidth(u.dp(38));
            u.space(r, 6);
            String pv = String.join("  ", Arrays.copyOfRange(san, 1, san.length));
            u.flex(r, u.line(pv, 13, SUB, 550), MATCH);
            u.space(r, 6);
            u.add(r, u.line(l.label(), 13.5f, i == 0 ? ACCENT : INK, 800), WRAP, MATCH);
            u.space(r, 4);
            u.add(r, u.icon(R.drawable.ic_chevron_right, i == 0 ? ACCENT : FAINT), 15, 15);
            r.setOnClickListener(v -> lineSheet(l));
            r.setOnLongClickListener(
                    v -> {
                        play(m, true);
                        return true;
                    });
        }
        int[] shown = new int[Math.min(cfg.arrows, arrows.size())];
        for (int i = 0; i < shown.length; i++) shown[i] = arrows.get(i);
        board.arrows(shown);
        detail.setSingleLine();
        detail.getLayoutParams().height = u.dp(22);
        detail.setVisibility(View.GONE);
        String count =
                best.nodes < 1000
                        ? "" + best.nodes
                        : String.format(Locale.US, "%.1fk", best.nodes / 1000f);
        String time =
                best.millis < 1000
                        ? best.millis + " ms"
                        : String.format(Locale.US, "%.1f s", best.millis / 1000f);
        String desc =
                best.mate() != 0
                        ? "Mate en "
                                + Math.abs(best.mate())
                                + " para "
                                + (best.mate() > 0 ? "blancas" : "negras")
                        : (current.done ? "Profundidad " + best.depth : "Buscando…");
        detail.setText(" " + desc + "   ·   " + count + " nodos   ·   " + time);
    }

    void lineSheet(Engine.Line l) {
        String[] notes = notation(l, 24);
        if (notes.length == 0) return;
        Position p = a.game.now.pos;
        Ui.Sheet sheet = u.sheet(l.rank == 1 ? "Mejor jugada" : "Alternativa " + l.rank);
        LinearLayout head = u.add(sheet.content, u.row(), MATCH, 52);
        ImageView glyph = u.add(head, BoardView.figurine(a, cfg, p.cells[a(l.move())]), 43, 43);
        glyph.setBackground(u.shape(0xff96b3a5, 11));
        u.pad(glyph, 2, 2, 2, 2);
        u.space(head, 7);
        u.flex(
                head,
                u.line(notes[0] + "   " + sq(a(l.move())) + " → " + sq(b(l.move())), 18, INK, 800),
                MATCH);
        u.add(head, u.badge(l.label(), ACCENT), WRAP, WRAP);
        sheet.message(StudyData.plan(p, l.move()));
        u.add(sheet.content, u.label("Continuación sugerida"));
        u.space(sheet.content, 7);
        StringBuilder seq = new StringBuilder();
        int z = p.number, side = p.side;
        for (int j = 0; j < notes.length; j++) {
            if (side == 1 || j == 0) seq.append(z).append(side == 1 ? ". " : "... ");
            seq.append(notes[j]).append("  ");
            if (side < 0) z++;
            side = -side;
        }
        u.add(sheet.content, u.text(seq.toString(), 15, INK, 650));
        u.space(sheet.content, 5);
        sheet.actionButton(
                "Jugar " + notes[0],
                R.drawable.ic_move_up_right,
                () -> {
                    sheet.close();
                    play(l.move(), true);
                });
        if (notes.length > 1)
            u.add(
                    sheet.content,
                    u.second(
                            "Añadir la línea como variante",
                            R.drawable.ic_git_branch,
                            () -> {
                                sheet.close();
                                Game.Node first = null;
                                try {
                                    for (int i = 0; i < notes.length; i++) {
                                        Game.Node n = a.game.play(l.pv[i]);
                                        if (i == 0) first = n;
                                    }
                                } catch (IllegalArgumentException e) {
                                    u.toast(e.getMessage());
                                }
                                if (first == null) return;
                                a.moveTo(first);
                            }),
                    MATCH,
                    46);
        sheet.show();
    }

    void previousMove(Ui.Sheet s) {
        Game.Node n = a.game.now, prev = n.parent;
        if (prev == null || prev.preferred == 0 || n.analysisDepth == 0 || prev.analysisDepth == 0)
            return;
        boolean best = prev.preferred == n.move;
        double lost = Review.loss(prev.evaluation, n.evaluation, prev.pos.side);
        String san = prev.pos.san(prev.preferred);
        int color = best ? ACCENT : lost >= 10 ? RED : lost >= 5 ? GOLD : BLUE;
        LinearLayout row = u.add(s.content, u.row(), MATCH, 37);
        u.flex(row, u.line(n.before() + " " + n.notation(cfg.spanish), 17, INK, 800), MATCH);
        u.add(row, u.badge(Review.label(best, lost), color), WRAP, WRAP);
        int depth = Math.min(n.analysisDepth, prev.analysisDepth);
        String desc =
                best
                        ? "Coincide con la primera opción del motor."
                        : "El motor prefería " + (cfg.spanish ? es(san) : san) + ".";
        u.space(s.content, 5);
        s.message(
                desc
                        + " Evaluación "
                        + Engine.format(prev.evaluation)
                        + " → "
                        + Engine.format(n.evaluation)
                        + " (prof. "
                        + depth
                        + ").");
        if (!best)
            u.add(
                    s.content,
                    u.second(
                            "Comparar en el tablero",
                            R.drawable.ic_git_branch,
                            () -> {
                                s.close();
                                a.moveTo(prev);
                            }),
                    MATCH,
                    43);
        u.space(s.content, 12);
        u.divider(s.content);
        u.space(s.content, 14);
    }

    void coach() {
        if (outcome != null) {
            Ui.Sheet end = u.sheet("Entrenador");
            previousMove(end);
            end.message(outcome + ".");
            if (a.game.now.parent != null)
                end.actionButton(
                        "Informe de partida",
                        R.drawable.ic_chart_spline,
                        () -> {
                            end.close();
                            a.review();
                        });
            end.show();
            return;
        }
        if (current == null || current.top() == null) {
            if (!a.enabled) {
                a.enabled = true;
                analyze();
            }
            u.toast(outcome != null ? outcome : "Espera a que el motor calcule la jugada.");
            return;
        }
        Engine.Line best = current.top();
        String[] steps = notation(best, 5);
        if (steps.length == 0) return;
        Position p = a.game.now.pos;
        Ui.Sheet s = u.sheet("Entrenador");
        previousMove(s);
        String first = pieceName(p.cells[a(best.move())]);
        String who =
                best.mate() != 0
                        ? "Hay una secuencia de mate para "
                                + (best.mate() > 0 ? "blancas." : "negras.")
                        : Math.abs(best.score) < 35
                                ? "La posición está equilibrada."
                                : "Las "
                                        + (best.score > 0 ? "blancas" : "negras")
                                        + " tienen ventaja.";
        s.message(
                who
                        + " Observa qué puede hacer "
                        + (first.equals("dama") || first.equals("torre") ? "la " : "el ")
                        + first
                        + " de "
                        + sq(a(best.move()))
                        + ".");
        ArrayList<String> threats = new ArrayList<>();
        for (int i = 0; i < 64; i++)
            if (p.side * p.cells[i] > 1
                    && p.side * p.cells[i] != K
                    && p.attacked(i, -p.side)
                    && !p.attacked(i, p.side)) threats.add(pieceName(p.cells[i]) + " en " + sq(i));
        if (!threats.isEmpty())
            s.message("Piezas atacadas sin defensa directa  ·  " + String.join(", ", threats));
        u.add(s.content, u.label("Plan para esta posición"));
        u.space(s.content, 6);
        s.message(StudyData.plan(p, best.move()));
        if (steps.length > 1)
            s.message(
                    "Tras "
                            + steps[0]
                            + ", la respuesta principal del rival es "
                            + steps[1]
                            + (steps.length > 2
                                    ? ". Calcula la continuación " + steps[2] + "."
                                    : "."));
        s.actionButton(
                "Ver la variante",
                R.drawable.ic_git_branch,
                () -> {
                    s.close();
                    lineSheet(best);
                });
        s.show();
    }

    void human(int m) {
        if (promo(m) == 0) {
            play(m, true);
            return;
        }
        Ui.Sheet s = u.sheet("Elige la promoción");
        LinearLayout row = u.add(s.content, u.row(), MATCH, 74);
        for (int i : new int[] {Q, ROOK, B, N}) {
            ImageView v = BoardView.figurine(a, cfg, i * a.game.now.pos.side);
            v.setBackground(u.tap(0xff9aada0, 14, 0));
            v.setContentDescription(pieceName(i));
            v.setOnClickListener(
                    x -> {
                        s.close();
                        play(move(a(m), b(m)) | (i << 12), true);
                    });
            u.flex(row, v, 66);
            if (i != N) u.space(row, 6);
        }
        s.show();
    }

    void play(int m, boolean animate) {
        if (!legal.contains(m)) return;
        if (a.practice.mode != 0 && a.practice.intercept(m)) return;
        try {
            a.game.add(m, legal);
        } catch (IllegalArgumentException e) {
            u.toast(e.getMessage());
            return;
        }
        refresh(animate);
        a.library.persist();
    }

    void note() {
        Game.Node n = a.game.now;
        Ui.Sheet s = u.sheet("Comentario");
        EditText e = u.add(s.content, u.input("Anota tu idea para esta posición…", true));
        e.setText(n.note);
        s.actionButton(
                "Guardar comentario",
                R.drawable.ic_check,
                () -> {
                    String t = e.getText().toString().trim();
                    if (t.length() > 3000) {
                        u.toast("Usa hasta 3000 caracteres.");
                        return;
                    }
                    n.note = t;
                    s.close();
                    a.library.persist();
                    refresh(false);
                });
        s.show();
    }

    void branches(Game.Node parent) {
        Ui.Sheet s = u.sheet("Variantes");
        for (int i = 0; i < parent.children.size(); i++) {
            Game.Node n = parent.children.get(i);
            s.row(
                    n.before() + " " + n.notation(cfg.spanish),
                    i == 0 ? "Línea principal" : "Variante " + i,
                    R.drawable.ic_git_branch,
                    Settings.ARROWS[i % 5],
                    () -> a.moveTo(n));
        }
        s.show();
    }

    void menu() {
        Ui.Sheet s = u.sheet("Opciones del tablero");
        s.row(
                "Nueva partida",
                "Empezar con la posición inicial",
                R.drawable.ic_plus,
                ACCENT,
                a::newGame);
        s.row(
                "Editar posición",
                "Colocar piezas o cambiar el turno",
                R.drawable.ic_square_pen,
                BLUE,
                () -> a.positionEditor(a.game.now.pos, null, a.flipped));
        s.row("Guardar en Partidas", null, R.drawable.ic_bookmark, ACCENT, a.library::save);
        s.row(
                "Compartir o copiar",
                "PGN, FEN y archivo de partida",
                R.drawable.ic_share_2,
                SUB,
                a.library::exportMenu);
        s.row("Añadir comentario", null, R.drawable.ic_message_square_text, GOLD, this::note);
        Game.Node n = a.game.now;
        while (n != null && n.children.size() < 2) n = n.parent;
        if (n != null) {
            Game.Node branch = n;
            s.row("Ver variantes", null, R.drawable.ic_git_branch, BLUE, () -> branches(branch));
        }
        s.row(
                "Entrenar desde aquí",
                "Jugar contra Stockfish o con otra persona",
                R.drawable.ic_chess_knight,
                LILAC,
                () -> a.practice.setup(true));
        s.row(
                "Informe de la partida",
                "Evaluación, precisión y errores",
                R.drawable.ic_chart_spline,
                GOLD,
                a::review);
        s.show();
    }
}
