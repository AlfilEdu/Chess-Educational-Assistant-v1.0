package dev.alfil;

import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;

import java.util.*;

final class Editor {
    final MainActivity a;
    final Ui u;
    final Settings cfg;
    Position draft;
    boolean flip;
    int chosen = 0;
    BoardView board;
    final ArrayList<Integer> uncertain = new ArrayList<>();
    final Map<Integer, View> options = new HashMap<>();
    final CheckBox[] rights = new CheckBox[4];
    TextView tip;
    boolean fromScan;
    LinearLayout turn;

    Editor(MainActivity activity, Position source, int[] unsure, boolean flipped) {
        a = activity;
        u = a.u;
        cfg = a.cfg;
        draft = new Position(source);
        flip = flipped;
        fromScan = unsure != null;
        if (unsure != null) for (int s : unsure) uncertain.add(s);
    }

    void render() {
        LinearLayout body = a.page(15);
        options.clear();
        LinearLayout top = u.add(body, u.row(), MATCH, 58);
        u.add(top, u.action(R.drawable.ic_x, "Cancelar", SUB, SOFT, 38, 20, this::cancel), 38, 38);
        u.space(top, 11);
        u.flex(top, u.line(fromScan ? "Revisar tablero" : "Editar posición", 19, INK, 800), MATCH);
        u.add(
                top,
                u.action(
                        R.drawable.ic_repeat_2,
                        "Girar la vista",
                        INK,
                        SOFT,
                        38,
                        20,
                        () -> {
                            flip = !flip;
                            refresh();
                        }),
                38,
                38);
        u.space(top, 7);
        u.add(
                top,
                u.action(R.drawable.ic_check, "Analizar posición", ON, ACCENT, 38, 22, this::done),
                38,
                38);
        tip = u.add(body, u.text("", 13, SUB, 600));
        u.space(body, 10);
        int size = Math.min(a.pageWidth() - 30, Math.max(270, a.contentHeight - 285));
        board = u.add(body, new BoardView(a, cfg), size, size);
        ((LinearLayout.LayoutParams) board.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        board.onSquare = this::place;
        u.space(body, 9);
        for (int side : new int[] {1, -1}) {
            LinearLayout row = u.add(body, u.row(), MATCH, 49);
            for (int type : new int[] {K, Q, ROOK, B, N, P}) {
                int piece = type * side;
                ImageView img = u.flex(row, BoardView.figurine(a, cfg, piece), 44);
                u.margins(img, 2, 0, 2, 0);
                u.pad(img, 3, 3, 3, 3);
                options.put(piece, img);
                img.setContentDescription(
                        pieceName(type) + (side > 0 ? " de blancas" : " de negras"));
                img.setOnClickListener(
                        v -> {
                            chosen = piece;
                            refresh();
                        });
            }
        }
        u.space(body, 5);
        LinearLayout actions = u.add(body, u.row(), MATCH, 41);
        LinearLayout erase =
                u.flex(
                        actions,
                        u.second(
                                "Borrar",
                                R.drawable.ic_eraser,
                                () -> {
                                    chosen = 0;
                                    refresh();
                                }),
                        40);
        options.put(0, erase);
        u.space(actions, 7);
        u.add(
                actions,
                u.action(
                        R.drawable.ic_trash_2,
                        "Vaciar tablero",
                        RED,
                        SOFT,
                        40,
                        19,
                        () -> {
                            draft = new Position();
                            uncertain.clear();
                            chosen = K;
                            renderAgain();
                        }),
                40,
                40);
        u.space(actions, 7);
        u.add(
                actions,
                u.action(
                        R.drawable.ic_rotate_ccw,
                        "Posición inicial",
                        INK,
                        SOFT,
                        40,
                        20,
                        () -> {
                            draft = Position.start();
                            uncertain.clear();
                            chosen = 0;
                            renderAgain();
                        }),
                40,
                40);
        if (fromScan) {
            u.space(actions, 7);
            u.add(
                    actions,
                    u.action(
                            R.drawable.ic_arrow_up_down,
                            "Interpretar desde el otro lado",
                            BLUE,
                            SOFT,
                            40,
                            20,
                            () -> {
                                Position other = new Position(draft);
                                for (int i = 0; i < 64; i++) other.cells[63 - i] = draft.cells[i];
                                for (int i = 0; i < uncertain.size(); i++)
                                    uncertain.set(i, 63 - uncertain.get(i));
                                other.castle = other.possibleCastling();
                                other.ep = -1;
                                draft = other;
                                flip = !flip;
                                renderAgain();
                            }),
                    40,
                    40);
        }
        u.space(body, 10);
        turn =
                u.add(
                        body,
                        u.segment(
                                new String[] {"Juegan blancas", "Juegan negras"},
                                draft.side == 1 ? 0 : 1,
                                index -> {
                                    draft.side = index == 0 ? 1 : -1;
                                    draft.ep = -1;
                                    refresh();
                                }));
        u.space(body, 12);
        u.add(body, u.label("Derechos de enroque"));
        LinearLayout castles = u.add(body, u.row(), MATCH, 44);
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            CheckBox b = rights[i] = u.flex(castles, new CheckBox(a), 44);
            b.setText(new String[] {"O-O", "O-O-O", "O-O", "O-O-O"}[i]);
            b.setTextColor(i < 2 ? INK : BLUE);
            b.setTextSize(12);
            b.setTypeface(u.face(750));
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(i < 2 ? ACCENT : BLUE));
            b.setContentDescription(
                    (i < 2 ? "Blancas" : "Negras") + (i % 2 == 0 ? " corto" : " largo"));
            b.setOnCheckedChangeListener(
                    (x, on) -> {
                        if (on) draft.castle |= bit;
                        else draft.castle &= ~bit;
                    });
        }
        u.add(
                body,
                u.text(
                        "De izquierda a derecha, enroques corto y largo de blancas y de negras.",
                        12,
                        SUB,
                        500));
        u.space(body, 12);
        u.add(
                body,
                u.primary("Analizar posición", R.drawable.ic_chart_spline, this::done),
                MATCH,
                50);
        u.space(body, 8);
        u.add(
                body,
                u.second("Copiar FEN", R.drawable.ic_copy, () -> u.copy("FEN", draft.fen())),
                MATCH,
                45);
        refresh();
    }

    void renderAgain() {
        a.stage.removeAllViews();
        render();
    }

    void place(int s) {
        if (chosen != 0 && draft.cells[s] == chosen) draft.cells[s] = 0;
        else {
            if (Math.abs(chosen) == K)
                for (int i = 0; i < 64; i++) if (draft.cells[i] == chosen) draft.cells[i] = 0;
            draft.cells[s] = (byte) chosen;
        }
        uncertain.remove(Integer.valueOf(s));
        draft.ep = -1;
        draft.half = 0;
        draft.castle &= draft.possibleCastling();
        refresh();
    }

    void refresh() {
        int[] sq = new int[uncertain.size()];
        for (int i = 0; i < sq.length; i++) sq[i] = uncertain.get(i);
        board.uncertain = sq;
        board.render(draft, Collections.emptyList(), 0, flip, false);
        tip.setText(
                fromScan
                        ? (sq.length > 0
                                ? "Comprueba las casillas naranjas y el turno."
                                : "Comprueba las piezas, el turno y los enroques.")
                        : "Elige una pieza y toca su casilla. Usa Borrar para quitarla.");
        for (int key : options.keySet()) {
            View v = options.get(key);
            boolean on = chosen == key;
            v.setBackground(
                    u.tap(
                            on ? (key == 0 ? MOSS : 0xff94b578) : key < 0 ? 0xff62736d : SOFT,
                            12,
                            on ? ACCENT : 0));
        }
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            boolean yes = (draft.possibleCastling() & bit) != 0;
            rights[i].setEnabled(yes);
            rights[i].setAlpha(yes ? 1 : .35f);
            rights[i].setChecked((draft.castle & bit) != 0 && yes);
        }
    }

    void cancel() {
        a.editor = null;
        a.redraw();
    }

    void done() {
        try {
            draft.validate();
        } catch (IllegalArgumentException e) {
            u.alert("Revisa la posición", e.getMessage());
            return;
        }
        Game g = new Game(new Position(draft));
        g.event = fromScan ? "Tablero capturado" : "Posición personal";
        a.open(g, flip);
    }
}
