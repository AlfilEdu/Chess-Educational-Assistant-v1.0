package dev.alfil;

import static dev.alfil.Ui.*;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.util.*;

final class Options {
    final MainActivity a;
    final Ui u;

    Options(MainActivity owner) {
        a = owner;
        u = a.u;
    }

    void show(boolean engineOnly) {
        Settings s = new Settings(a);
        Ui.Sheet sheet = u.sheet(engineOnly ? "Stockfish 19" : "Configuración");
        LinearLayout box = sheet.content;
        LinearLayout head = u.add(box, u.row(), MATCH, 39);
        u.flex(head, u.line("Motor de análisis", 16, INK, 800), MATCH);
        u.add(head, u.badge("Stockfish 19", ACCENT), WRAP, WRAP);
        u.space(box, 6);
        if (engineOnly
                && a.page == MainActivity.BOARD
                && a.arena.current != null
                && a.arena.current.top() != null) {
            Engine.Line l = a.arena.current.top();
            u.add(
                    box,
                    u.text(
                            a.arena.detail.getText().toString().trim()
                                    + " · "
                                    + (l.nps / 1000)
                                    + " kn/s",
                            12,
                            SUB,
                            600));
            u.space(box, 10);
        }
        u.add(box, u.slider("Profundidad", 1, 30, s.depth, "", v -> s.depth = v));
        TextView tip =
                u.add(
                        box,
                        u.text(
                                "Más profundidad significa más cálculo, tiempo y consumo de"
                                    + " batería. Para empezar, prueba entre 10 y 14.",
                                12.5f,
                                SUB,
                                500));
        u.space(box, 14);
        u.add(box, u.line("Jugadas sugeridas", 14, INK, 700));
        u.space(box, 6);
        u.add(
                box,
                u.segment(
                        new String[] {"1", "2", "3", "4", "5"}, s.lines - 1, v -> s.lines = v + 1));
        u.space(box, 13);
        u.add(box, u.line("Flechas en el tablero", 14, INK, 700));
        u.space(box, 6);
        u.add(
                box,
                u.segment(
                        new String[] {"Ninguna", "La mejor", "Todas"},
                        s.arrows == 0 ? 0 : s.arrows == 1 ? 1 : 2,
                        v -> s.arrows = v == 2 ? 5 : v));
        u.space(box, 12);
        u.add(
                box,
                u.setting(
                        "Análisis automático",
                        "Al abrir o cambiar de partida",
                        s.autoAnalysis,
                        v -> s.autoAnalysis = v));
        LinearLayout advanced = u.col();
        LinearLayout toggle =
                u.item(
                        "Rendimiento",
                        s.threads
                                + " hilo"
                                + (s.threads > 1 ? "s" : "")
                                + " · "
                                + s.hash
                                + " MB de memoria",
                        R.drawable.ic_cpu,
                        BLUE,
                        () -> {
                            advanced.setVisibility(
                                    advanced.getVisibility() == View.VISIBLE
                                            ? View.GONE
                                            : View.VISIBLE);
                            sheet.scroll.post(() -> sheet.scroll.smoothScrollBy(0, u.dp(120)));
                        });
        u.add(box, toggle);
        u.add(box, advanced);
        advanced.setVisibility(View.GONE);
        u.add(
                advanced,
                u.slider(
                        "Hilos del procesador",
                        1,
                        Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors())),
                        s.threads,
                        "",
                        v -> s.threads = v));
        u.add(advanced, u.line("Memoria de análisis", 14, INK, 700));
        u.space(advanced, 5);
        u.add(
                advanced,
                u.segment(
                        new String[] {"16 MB", "32 MB", "64 MB", "128 MB"},
                        Integer.numberOfTrailingZeros(s.hash) - 4,
                        v -> s.hash = 16 << v));
        u.space(advanced, 10);
        if (!engineOnly) {
            u.divider(box);
            u.space(box, 15);
            u.add(box, u.line("Tablero", 17, INK, 800));
            u.space(box, 10);
            LinearLayout colors = u.add(box, u.row(), MATCH, 53);
            View[] tiles = new View[Settings.COLORS.length];
            for (int i = 0; i < tiles.length; i++) {
                final int n = i;
                View tile =
                        new View(a) {
                            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                            final Path p = new Path();

                            @Override
                            public void onDraw(Canvas c) {
                                float w = Math.min(getWidth() * .83f, getHeight() * .83f),
                                        x = (getWidth() - w) / 2f,
                                        y = (getHeight() - w) / 2f;
                                p.reset();
                                p.addRoundRect(
                                        x, y, x + w, y + w, u.dp(11), u.dp(11), Path.Direction.CW);
                                paint.setStyle(Paint.Style.FILL);
                                paint.setColor(Settings.COLORS[n][0]);
                                c.save();
                                c.clipPath(p);
                                c.drawColor(paint.getColor());
                                paint.setColor(Settings.COLORS[n][1]);
                                c.drawRect(x, y + w / 2, x + w / 2, y + w, paint);
                                c.drawRect(x + w / 2, y, x + w, y + w / 2, paint);
                                c.restore();
                                if (s.theme == n) {
                                    paint.setColor(ACCENT);
                                    paint.setStyle(Paint.Style.STROKE);
                                    paint.setStrokeWidth(u.dp(2));
                                    float d = u.dp(2);
                                    c.drawRoundRect(
                                            x - d, y - d, x + w + d, y + w + d, u.dp(13), u.dp(13),
                                            paint);
                                }
                            }
                        };
                tile.setContentDescription(Settings.THEMES[i]);
                tile.setOnClickListener(
                        v -> {
                            s.theme = n;
                            for (View t : tiles) t.invalidate();
                        });
                tiles[i] = u.flex(colors, tile, MATCH);
            }
            u.space(box, 8);
            LinearLayout styles = u.add(box, u.row(), MATCH, 72);
            LinearLayout[] groups = new LinearLayout[Settings.PIECES.length];
            for (int i = 0; i < groups.length; i++) {
                int n = i, prev = s.pieces;
                s.pieces = i;
                LinearLayout b = u.flex(styles, u.col(), MATCH);
                groups[i] = b;
                b.setGravity(Gravity.CENTER);
                u.add(b, BoardView.figurine(a, s, Position.N), 39, 39);
                u.space(b, 3);
                u.add(b, u.center(Settings.PIECE_NAMES[i], 10.5f, INK, 700), MATCH, 17);
                s.pieces = prev;
                b.setBackground(u.tap(prev == i ? MOSS : 0, 12, prev == i ? 0xff4c6c40 : 0));
                b.setOnClickListener(
                        v -> {
                            s.pieces = n;
                            for (int j = 0; j < groups.length; j++)
                                groups[j].setBackground(
                                        u.tap(n == j ? MOSS : 0, 12, n == j ? 0xff4c6c40 : 0));
                        });
            }
            u.space(box, 8);
            u.add(box, u.setting("Coordenadas", null, s.coords, v -> s.coords = v));
            u.add(box, u.setting("Mostrar destinos legales", null, s.dots, v -> s.dots = v));
            u.add(box, u.setting("Vibración al mover", null, s.vibrate, v -> s.vibrate = v));
            u.add(
                    box,
                    u.setting(
                            "Notación en español",
                            "C, A, T, D y R. Los PGN usan la notación internacional.",
                            s.spanish,
                            v -> s.spanish = v));
            u.divider(box);
            u.add(
                    box,
                    u.item(
                            "Acerca de Alfil",
                            "Privacidad, fuentes y licencias",
                            R.drawable.ic_info,
                            SUB,
                            this::about));
        }
        u.space(box, 6);
        u.divider(box);
        u.space(sheet.shell, 9);
        u.add(
                sheet.shell,
                u.primary(
                        "Aplicar cambios",
                        R.drawable.ic_check,
                        () -> {
                            boolean old = a.cfg.autoAnalysis;
                            a.arena.stop();
                            s.save();
                            a.cfg = s;
                            a.arena = new Arena(a);
                            LensService.settingsChanged();
                            if (engineOnly || old != s.autoAnalysis)
                                a.enabled = engineOnly || s.autoAnalysis;
                            sheet.close();
                            a.redraw();
                        }),
                MATCH,
                48);
        sheet.show();
    }

    void about() {
        Ui.Sheet sheet = u.sheet("Alfil 1.0");
        sheet.message(
                "Analiza y entrena sin cuenta, anuncios, suscripción ni límite de jugadas. Alfil es"
                    + " independiente de Chess.com y Lichess.");
        sheet.message(
                "La posición, las partidas guardadas y el reconocimiento de imágenes se procesan en"
                    + " el dispositivo. Solo la consulta de partidas públicas envía el usuario, mes"
                    + " o identificador a la plataforma elegida. No hay telemetría.");
        sheet.message(
                "Usa el motor para estudiar, revisar partidas terminadas o jugar contra la"
                    + " computadora cuando la plataforma lo permita. La ayuda de un motor está"
                    + " prohibida en partidas contra otras personas en Chess.com y Lichess.");
        sheet.message(
                "Motor Stockfish 19 © 2004–2026 Stockfish Developers. Código y red de evaluación"
                    + " según GNU GPL v3 o posterior. Alfil se distribuye sin garantía.");
        sheet.message(
                "Código del motor en github.com/official-stockfish/Stockfish, etiqueta sf_19. El"
                    + " proyecto de Alfil incluye el código, la red y los pasos de compilación.");
        u.add(
                sheet.content,
                u.item(
                        "Créditos y fuentes",
                        null,
                        R.drawable.ic_book_open,
                        ACCENT,
                        () -> license("Créditos", "Creditos.txt")));
        u.add(
                sheet.content,
                u.item(
                        "GNU GPL v3",
                        null,
                        R.drawable.ic_file_text,
                        SUB,
                        () -> license("GNU GPL v3", "GPL-3.txt")));
        u.add(
                sheet.content,
                u.item(
                        "Autores de Stockfish",
                        null,
                        R.drawable.ic_users_round,
                        SUB,
                        () -> license("Stockfish", "Stockfish-Authors.txt")));
        u.add(
                sheet.content,
                u.item(
                        "Manrope · SIL OFL",
                        null,
                        R.drawable.ic_file_text,
                        SUB,
                        () -> license("Manrope", "OFL.txt")));
        u.add(
                sheet.content,
                u.item(
                        "Lucide · ISC y MIT",
                        null,
                        R.drawable.ic_file_text,
                        SUB,
                        () -> license("Lucide", "Lucide.txt")));
        u.add(
                sheet.content,
                u.item(
                        "Chessnut · Apache 2.0",
                        null,
                        R.drawable.ic_file_text,
                        SUB,
                        () -> license("Chessnut", "Apache.txt")));
        u.add(
                sheet.content,
                u.item(
                        "Maurizio Monge · MIT",
                        null,
                        R.drawable.ic_file_text,
                        SUB,
                        () -> license("Piezas", "Monge.txt")));
        sheet.show();
    }

    void license(String title, String file) {
        try (BufferedReader r =
                new BufferedReader(new InputStreamReader(a.getAssets().open(file)))) {
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            Ui.Sheet s = u.sheet(title);
            TextView t = u.add(s.content, u.text(b.toString(), 12, SUB, 500));
            t.setTextIsSelectable(true);
            s.show();
        } catch (Exception e) {
            u.toast("No se encontró el documento.");
        }
    }
}
