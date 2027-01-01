package dev.alfil;

import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;

import java.util.*;

final class Review {
    final MainActivity a;
    final Ui u;
    final List<Game.Node> nodes;
    final int[] scores, best;
    int done, depth = 9, selected = -1;
    boolean running;
    TextView status, progressLabel;
    LinearLayout details, actions, results;
    ProgressBar bar;
    Plot chart;

    Review(MainActivity owner) {
        a = owner;
        u = a.u;
        nodes = a.game.line();
        scores = new int[nodes.size()];
        best = new int[nodes.size()];
        depth = Math.max(1, Math.min(10, a.cfg.depth));
    }

    void render() {
        boolean resume = running;
        LinearLayout p = a.page(17);
        LinearLayout h = u.add(p, u.row(), MATCH, 62);
        u.add(
                h,
                u.action(
                        R.drawable.ic_chevron_left,
                        "Volver al tablero",
                        INK,
                        SOFT,
                        40,
                        20,
                        this::leave),
                40,
                40);
        u.space(h, 10);
        u.flex(h, u.line("Informe de partida", 21, INK, 800), MATCH);
        u.add(
                h,
                u.action(R.drawable.ic_info, "Cómo se calcula", SUB, SOFT, 38, 18, this::info),
                38,
                38);
        u.add(p, u.line(a.game.name(), 16, INK, 750));
        StudyData.Opening op = a.data.lookup(nodes.get(nodes.size() - 1));
        if (op != null) {
            u.space(p, 4);
            u.add(p, u.line(op.eco + "  ·  " + op.name, 13, SUB, 600));
        }
        u.space(p, 16);
        LinearLayout box = u.add(p, u.panel());
        u.pad(box, 13, 14, 13, 12);
        LinearLayout row = u.add(box, u.row(), MATCH, 25);
        status = u.flex(row, u.line("Preparando informe…", 14, INK, 750), MATCH);
        progressLabel = u.add(row, u.line("", 12, ACCENT, 750), WRAP, MATCH);
        u.space(box, 9);
        chart = u.add(box, new Plot(), MATCH, 152);
        u.space(box, 6);
        LinearLayout axis = u.add(box, u.row());
        u.add(axis, u.line("Inicio", 11, SUB, 600), WRAP, WRAP);
        u.end(axis);
        u.add(axis, u.line((nodes.size() - 1) + " movimientos", 11, SUB, 600), WRAP, WRAP);
        u.space(box, 7);
        bar =
                u.add(
                        box,
                        new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal),
                        MATCH,
                        8);
        bar.setMax(nodes.size());
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        details = u.add(p, u.col());
        u.space(p, 12);
        actions = u.add(p, u.row(), MATCH, 46);
        results = u.add(p, u.col());
        update(true);
        if (resume) a.main.post(this::step);
    }

    void info() {
        u.alert(
                "Cómo leer el informe",
                "Stockfish analiza cada posición a profundidad "
                        + depth
                        + ". El gráfico sube cuando mejoran las blancas y baja cuando mejoran las"
                        + " negras. Toca cualquier punto para inspeccionarlo.\n\n"
                        + "La precisión es una estimación propia. Se calcula a partir de la pérdida"
                        + " de ventaja de cada jugada, convertida a una escala de 0 a 100. Los"
                        + " porcentajes pueden diferir de otras plataformas. Para un análisis más"
                        + " profundo, abre la posición en el tablero.");
    }

    void start() {
        if (a.report != this) return;
        running = true;
        update(true);
        step();
    }

    void abort() {
        running = false;
        a.engine.cancel();
    }

    void leave() {
        abort();
        a.report = null;
        a.redraw();
    }

    void pause() {
        abort();
        if (status != null) update(true);
    }

    void step() {
        if (!running || a.report != this || !a.foreground) return;
        if (done >= nodes.size()) {
            running = false;
            update(true);
            return;
        }
        Game.Node n = nodes.get(done);
        List<Integer> legal = n.pos.legal();
        String outcome = n.outcome(legal);
        if (outcome != null) {
            scores[done] = outcome.startsWith("Jaque") ? -n.pos.side * Engine.MATE : 0;
            n.remember(31, scores[done], 0);
            done++;
            update(false);
            a.main.post(this::step);
            return;
        }
        Engine.Params p = new Engine.Params(a.cfg);
        p.depth = depth;
        p.lines = 1;
        a.engine.analyze(
                n,
                p,
                r -> {
                    if (!r.done
                            || !running
                            || a.report != this
                            || done >= nodes.size()
                            || nodes.get(done) != n) return;
                    if (r.error != null || r.top() == null) {
                        pause();
                        u.toast("Se interrumpió el motor. Puedes continuar con el informe.");
                        return;
                    }
                    scores[done] = r.top().score;
                    best[done] = r.best;
                    n.remember(r.top().depth, scores[done], r.best);
                    done++;
                    update(false);
                    a.main.post(this::step);
                });
    }

    double drop(int i) {
        if (i <= 0 || i >= done || best[i - 1] == nodes.get(i).move) return 0;
        int sign = nodes.get(i - 1).pos.side;
        return loss(scores[i - 1], scores[i], sign);
    }

    String grade(int i) {
        if (i == 0) return "Inicio";
        return label(best[i - 1] == nodes.get(i).move, drop(i));
    }

    static double loss(int before, int after, int sign) {
        return Math.max(0, (Engine.whiteChance(before) - Engine.whiteChance(after)) * sign * 100);
    }

    static String label(boolean best, double v) {
        if (best) return "Mejor jugada";
        if (v >= 20) return "Error grave";
        if (v >= 10) return "Error";
        if (v >= 5) return "Imprecisión";
        return v < 1.5 ? "Excelente" : "Buena";
    }

    int tint(int i) {
        return drop(i) >= 10 ? RED : drop(i) >= 5 ? GOLD : ACCENT;
    }

    void update(boolean rebuild) {
        boolean finished = done == nodes.size();
        status.setText(
                finished
                        ? "Análisis completo"
                        : running ? "Analizando · Prof. " + depth : "Análisis en pausa");
        progressLabel.setText(done + " / " + nodes.size());
        bar.setProgress(done);
        chart.invalidate();
        if (!rebuild) return;
        actions.removeAllViews();
        results.removeAllViews();
        details.removeAllViews();
        if (!finished) {
            u.flex(actions, u.second("Volver al tablero", R.drawable.ic_grid_2x2, this::leave), 46);
            u.space(actions, 8);
            u.flex(
                    actions,
                    u.primary(
                            running ? "Pausar" : "Continuar",
                            running ? R.drawable.ic_pause : R.drawable.ic_play,
                            () -> {
                                if (running) pause();
                                else start();
                            }),
                    46);
        } else {
            u.flex(actions, u.second("Ver tablero", R.drawable.ic_grid_2x2, this::leave), 46);
            u.space(actions, 8);
            u.flex(actions, u.primary("Recalcular", R.drawable.ic_refresh_cw, this::redo), 46);
        }
        if (done > 1) {
            u.space(details, 14);
            u.add(details, u.label("Precisión estimada"));
            u.space(details, 6);
            LinearLayout row = u.add(details, u.row(), MATCH, 107);
            metrics(row, 1);
            u.space(row, 9);
            metrics(row, -1);
            List<Integer> moments = new ArrayList<>();
            for (int i = 1; i < done; i++) moments.add(i);
            moments.sort((x, y) -> Double.compare(drop(y), drop(x)));
            if (selected < 0 && finished) selected = moments.get(0);
            if (selected >= 0 && selected < done) inspect(selected);
            u.space(results, 19);
            u.add(results, u.label("Momentos clave"));
            u.space(results, 8);
            for (int i : moments.subList(0, Math.min(8, moments.size()))) {
                Game.Node n = nodes.get(i);
                LinearLayout item = u.add(results, u.row(), MATCH, 65);
                item.setBackground(u.tap(0, 12, 0));
                u.pad(item, 4, 0, 4, 0);
                u.add(
                        item,
                        u.line(n.before() + " " + n.notation(a.cfg.spanish), 15, INK, 750),
                        84,
                        MATCH);
                u.flex(
                        item,
                        u.line(
                                Engine.format(scores[i - 1]) + " → " + Engine.format(scores[i]),
                                12,
                                SUB,
                                600),
                        MATCH);
                u.add(item, u.badge(grade(i), tint(i)), WRAP, WRAP);
                item.setOnClickListener(v -> jump(i - 1));
                u.divider(results);
            }
            u.space(results, 10);
            u.add(
                    results,
                    u.body(
                            "Toca una jugada para ver la posición anterior y comparar tu elección"
                                + " con la sugerencia del motor."));
        }
    }

    void metrics(LinearLayout row, int side) {
        int total = 0, error = 0;
        double sum = 0;
        for (int i = 1; i < done; i++)
            if (nodes.get(i - 1).pos.side == side) {
                total++;
                double lost = drop(i);
                if (lost >= 10) error++;
                sum += 100 * Math.exp(-lost * .047);
            }
        LinearLayout box = u.flex(row, u.panel(), MATCH);
        u.pad(box, 14, 10, 10, 9);
        u.add(box, u.line(side == 1 ? "Blancas" : "Negras", 12, SUB, 650));
        u.add(
                box,
                u.line(
                        total == 0 ? "—" : String.format(Locale.US, "%.1f%%", sum / total),
                        24,
                        INK,
                        800),
                MATCH,
                39);
        u.add(
                box,
                u.line(
                        error + (error == 1 ? " error" : " errores") + "  ·  " + total + " jug.",
                        12,
                        error > 0 ? GOLD : SUB,
                        600));
    }

    void inspect(int i) {
        if (i <= 0 || i >= done) return;
        Game.Node n = nodes.get(i), prev = nodes.get(i - 1);
        if (best[i - 1] == 0) return;
        String move = prev.pos.san(best[i - 1]);
        u.space(details, 10);
        LinearLayout row = u.add(details, u.row(), MATCH, 114);
        row.setBackground(u.tap(SURFACE, 18, RIM));
        u.pad(row, 10, 10, 10, 10);
        BoardView mini = u.add(row, new BoardView(a, a.cfg), 90, 90);
        mini.small();
        mini.render(prev.pos, Collections.emptyList(), prev.move, a.flipped, false);
        mini.arrows(best[i - 1]);
        u.space(row, 13);
        LinearLayout words = u.flex(row, u.col(), WRAP);
        u.add(words, u.line(n.before() + " " + n.notation(a.cfg.spanish), 16, INK, 800));
        u.space(words, 2);
        u.add(words, u.line(grade(i), 13, tint(i), 700));
        u.space(words, 4);
        u.add(words, u.line("Mejor  " + (a.cfg.spanish ? es(move) : move), 13, SUB, 600));
        u.add(row, u.icon(R.drawable.ic_chevron_right, SUB), 18, 18);
        row.setOnClickListener(v -> jump(i - 1));
    }

    void jump(int i) {
        abort();
        a.report = null;
        a.game.go(nodes.get(i));
        a.practice.clear();
        a.enabled = true;
        a.go(MainActivity.BOARD);
        a.library.persist();
    }

    void redo() {
        Ui.Sheet sheet = u.sheet("Profundidad del informe");
        int[] d = {depth};
        u.add(sheet.content, u.slider("Profundidad", 1, 30, depth, "", v -> d[0] = v));
        sheet.message(
                "El motor calcula todas las posiciones. Una profundidad alta puede tardar mucho y"
                    + " consumir batería.");
        sheet.actionButton(
                "Analizar de nuevo",
                R.drawable.ic_play,
                () -> {
                    sheet.close();
                    depth = d[0];
                    done = 0;
                    selected = -1;
                    start();
                });
        sheet.show();
    }

    final class Plot extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path area = new Path(), line = new Path();

        Plot() {
            super(a);
            setContentDescription("Gráfico de ventaja de las blancas");
            setClickable(true);
        }

        float x(int i) {
            return getWidth() * (float) i / (nodes.size() - 1);
        }

        float y(int i) {
            return (float) (getHeight() * (.95 - .90 * Engine.whiteChance(scores[i])));
        }

        @Override
        protected void onDraw(Canvas c) {
            float mid = getHeight() / 2f, w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff131a16);
            c.drawRoundRect(0, 0, w, h, 16, 16, p);
            if (done > 0) {
                line.rewind();
                line.moveTo(x(0), y(0));
                for (int i = 1; i < done; i++) line.lineTo(x(i), y(i));
                area.set(line);
                area.lineTo(x(done - 1), mid);
                area.lineTo(0, mid);
                area.close();
                c.save();
                c.clipRect(0, 0, w, mid);
                p.setColor(0x55b6f56a);
                c.drawPath(area, p);
                c.restore();
                c.save();
                c.clipRect(0, mid, w, h);
                p.setColor(0x4582d4ff);
                c.drawPath(area, p);
                c.restore();
                p.setColor(INK);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u.dp(1.4f));
                p.setStrokeJoin(Paint.Join.ROUND);
                c.drawPath(line, p);
            }
            p.setStrokeWidth(2);
            p.setColor(0x885f7167);
            c.drawLine(0, mid, w, mid, p);
            p.setStyle(Paint.Style.FILL);
            for (int i = 1; i < done; i++)
                if (drop(i) >= 10) {
                    p.setColor(RED);
                    c.drawCircle(x(i), y(i), u.dp(3), p);
                }
            if (selected >= 0 && selected < done) {
                p.setColor(ACCENT);
                p.setStrokeWidth(3);
                c.drawLine(x(selected), 0, x(selected), h, p);
                c.drawCircle(x(selected), y(selected), u.dp(5), p);
            }
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (done <= 1) return false;
            selected =
                    Math.max(
                            1,
                            Math.min(
                                    done - 1,
                                    Math.round(e.getX() / getWidth() * (nodes.size() - 1))));
            if (e.getAction() == MotionEvent.ACTION_UP) {
                performClick();
                update(true);
            }
            invalidate();
            return true;
        }
    }
}
