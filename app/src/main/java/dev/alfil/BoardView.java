package dev.alfil;

import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.util.*;
import java.util.function.IntConsumer;

final class BoardView extends View {
    private static final Map<String, Bitmap> cache = new HashMap<>();
    private final Settings settings;
    private final Ui ui;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path frame = new Path();
    private final RectF rect = new RectF();
    private float size, cell, radius;
    private Position pos;
    private List<Integer> moves = Collections.emptyList();
    private int last, selected = -1, from = -1, check = -1;
    private int[] arrows = new int[0];
    private float fingerX, fingerY, startX, startY;
    private boolean drag, already;
    boolean flipped, active = true, compact;
    int[] uncertain = new int[0];
    IntConsumer onMove, onSquare;
    private int animated, wrong = -1;
    private long animationStart, wrongAt;

    BoardView(Context context) {
        this(context, new Settings(context));
    }

    BoardView(Context context, Settings settings) {
        super(context);
        this.settings = settings;
        ui = new Ui(context);
        setFocusable(true);
        setClickable(true);
        paint.setTypeface(ui.face(800));
    }

    static Bitmap graphic(Context c, Settings s, int piece) {
        if (piece == 0) return null;
        String name =
                "pieces/"
                        + Settings.PIECES[s.pieces]
                        + "/"
                        + (piece > 0 ? "w" : "b")
                        + PIECES.charAt(Math.abs(piece))
                        + ".png";
        Bitmap bitmap = cache.get(name);
        if (bitmap == null) {
            try (InputStream stream = c.getAssets().open(name)) {
                bitmap = BitmapFactory.decodeStream(stream);
                cache.put(name, bitmap);
            } catch (IOException ignored) {
            }
        }
        return bitmap;
    }

    static ImageView figurine(Context c, Settings s, int piece) {
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(graphic(c, s, piece));
        return iv;
    }

    void render(Position p, List<Integer> legal, int previous, boolean flip, boolean animate) {
        if (animate
                && last != previous
                && previous != 0
                && pos != null
                && pos.cells[a(previous)] != 0) {
            animated = previous;
            animationStart = SystemClock.uptimeMillis();
        } else animated = 0;
        pos = p;
        moves = legal;
        last = previous;
        flipped = flip;
        selected = from = -1;
        drag = false;
        check = p.inCheck(p.side) ? p.king(p.side) : -1;
        if (onSquare != null) check = -1;
        setContentDescription(
                "Tablero de ajedrez. "
                        + p.who()
                        + " al turno. "
                        + (flip ? "Negras" : "Blancas")
                        + " abajo.");
        invalidate();
    }

    void highlight(int s) {
        selected = s;
        invalidate();
    }

    void flash(int square) {
        wrong = square;
        wrongAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void arrows(int... values) {
        arrows = values;
        invalidate();
    }

    void small() {
        compact = true;
        active = false;
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED)
            width = Math.min(width, MeasureSpec.getSize(h));
        setMeasuredDimension(width, width);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        size = Math.min(w, h);
        cell = size / 8f;
        radius = Math.min(cell * .28f, ui.dp(compact ? 8 : 12));
        frame.reset();
        frame.addRoundRect(0, 0, size, size, radius, radius, Path.Direction.CW);
    }

    int squareAt(float fx, float fy) {
        if (fx < 0 || fy < 0 || fx >= size || fy >= size || cell <= 0) return -1;
        int col = (int) (fx / cell), row = (int) (fy / cell);
        return flipped ? (7 - col) + row * 8 : col + (7 - row) * 8;
    }

    float x(int s) {
        return cell * (flipped ? 7 - (s & 7) : s & 7);
    }

    float y(int s) {
        return cell * (flipped ? s / 8 : 7 - s / 8);
    }

    private void piece(Canvas canvas, int piece, float x, float y, float scale) {
        Bitmap bitmap = graphic(getContext(), settings, piece);
        if (bitmap == null) return;
        float inset = (1 - scale) * cell * .5f;
        rect.set(x + inset, y + inset, x + cell - inset, y + cell - inset);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        if (!compact && scale > 0.75f) {
            rect.offset(0, cell * .019f);
            paint.setAlpha(47);
            paint.setColorFilter(new PorterDuffColorFilter(0xff06110e, PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(bitmap, null, rect, paint);
            paint.setColorFilter(null);
            paint.setAlpha(255);
            rect.offset(0, -cell * .019f);
        }
        canvas.drawBitmap(bitmap, null, rect, paint);
    }

    private void fillSquare(Canvas canvas, int s, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRect(x(s), y(s), x(s) + cell, y(s) + cell, paint);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (pos == null || cell <= 0) return;
        int[] palette = Settings.COLORS[settings.theme];
        c.save();
        c.clipPath(frame);
        long now = SystemClock.uptimeMillis();
        paint.setStyle(Paint.Style.FILL);
        paint.setAntiAlias(false);
        c.drawColor(palette[0]);
        for (int s = 0; s < 64; s++) if (((s + (s >> 3)) & 1) == 0) fillSquare(c, s, palette[1]);
        if (last != 0) {
            fillSquare(c, a(last), 0x83f1f569);
            fillSquare(c, b(last), 0x99e4f748);
        }
        if (check >= 0) fillSquare(c, check, 0xbcff6460);
        if (selected >= 0) fillSquare(c, selected, 0xb4b9f557);
        if (wrong >= 0 && now - wrongAt < 410) {
            fillSquare(c, wrong, alpha(RED, (int) (190 * (410 - (now - wrongAt)) / 410)));
            postInvalidateOnAnimation();
        }
        paint.setAntiAlias(true);
        if (settings.coords && !compact) {
            paint.setTextSize(cell * .188f);
            for (int i = 0; i < 8; i++) {
                paint.setTextAlign(Paint.Align.LEFT);
                paint.setColor(palette[1 - i % 2]);
                c.drawText(
                        Integer.toString(flipped ? i + 1 : 8 - i),
                        cell * .052f,
                        cell * (i + .214f),
                        paint);
                paint.setTextAlign(Paint.Align.RIGHT);
                paint.setColor(palette[i % 2]);
                c.drawText(
                        String.valueOf((char) ('a' + (flipped ? 7 - i : i))),
                        cell * (i + .952f),
                        size - cell * .052f,
                        paint);
            }
        }
        float progress = Math.min(1f, (now - animationStart) / 155f);
        if (progress >= 1) animated = 0;
        float scale = settings.pieces == 0 ? .96f : settings.pieces == 2 ? .97f : .97f;
        for (int s = 0; s < 64; s++) {
            if ((drag && s == from) || (animated != 0 && b(animated) == s)) continue;
            if (pos.cells[s] != 0) piece(c, pos.cells[s], x(s), y(s), scale);
        }
        if (selected >= 0 && settings.dots) {
            for (int m : moves)
                if (a(m) == selected) {
                    int t = b(m);
                    paint.setColor(0x60314733);
                    if (pos.cells[t] == 0) {
                        paint.setStyle(Paint.Style.FILL);
                        c.drawCircle(x(t) + cell * .5f, y(t) + cell * .5f, cell * .133f, paint);
                    } else {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(cell * .065f);
                        c.drawCircle(x(t) + cell * .5f, y(t) + cell * .5f, cell * .455f, paint);
                    }
                }
        }
        if (animated != 0) {
            float z = 1 - progress;
            float f = z * z * z;
            int end = b(animated), start = a(animated);
            piece(
                    c,
                    pos.cells[end],
                    x(end) + (x(start) - x(end)) * f,
                    y(end) + (y(start) - y(end)) * f,
                    scale);
            postInvalidateOnAnimation();
        }
        if (uncertain.length > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(cell * .07f);
            paint.setColor(0xffef762e);
            for (int s : uncertain)
                c.drawRect(
                        x(s) + cell * .05f,
                        y(s) + cell * .05f,
                        x(s) + cell * .95f,
                        y(s) + cell * .95f,
                        paint);
        }
        if (!drag && selected < 0 && arrows != null) {
            arrowLayer.draw(c, 0, 0, cell, flipped, arrows);
        }
        c.restore();
        if (drag && from >= 0)
            piece(c, pos.cells[from], fingerX - cell * .5f, fingerY - cell * .78f, 1.21f);
    }

    private final ArrowLayer arrowLayer = new ArrowLayer();

    /** Render badges after the arrows so two candidates can share a destination square. */
    static final class ArrowLayer {
        private final float[] txs = new float[5], tys = new float[5];
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private static final String[] labels = {"1", "2", "3", "4", "5"};

        void draw(Canvas canvas, float left, float top, float cell, boolean flip, int[] moves) {
            for (int i = moves.length - 1; i >= 0; i--)
                drawMove(canvas, left, top, cell, flip, moves, i, false);
            if (moves.length < 2) return;
            for (int i = 0; i < moves.length; i++)
                drawMove(canvas, left, top, cell, flip, moves, i, true);
        }

        private void drawMove(
                Canvas c,
                float left,
                float top,
                float cell,
                boolean flip,
                int[] moves,
                int index,
                boolean badge) {
            int move = moves[index];
            if (move == 0) return;
            int start = a(move) ^ (flip ? 7 : 56), end = b(move) ^ (flip ? 7 : 56);
            float x1 = left + cell * ((start & 7) + .5f), y1 = top + cell * ((start >> 3) + .5f);
            float x2 = left + cell * ((end & 7) + .5f), y2 = top + cell * ((end >> 3) + .5f);
            int dx = end % 8 - start % 8, dy = end / 8 - start / 8;
            int total = 1, preceding = 0;
            for (int i = 0; i < moves.length; i++) {
                if (i == index || moves[i] == 0) continue;
                int other = moves[i],
                        from = a(other) ^ (flip ? 7 : 56),
                        to = b(other) ^ (flip ? 7 : 56);
                if (from != start && to != end) continue;
                int ox = to % 8 - from % 8, oy = to / 8 - from / 8;
                if (dx * oy == dy * ox && dx * ox + dy * oy > 0) {
                    total++;
                    if (i < index) preceding++;
                }
            }
            if (total > 1) {
                float offset =
                        (preceding - (total - 1) * .5f)
                                * cell
                                * (total <= 2 ? .35f : .22f)
                                / (float) Math.hypot(dx, dy);
                x1 -= dy * offset;
                y1 += dx * offset;
                x2 -= dy * offset;
                y2 += dx * offset;
            }
            float vx = x2 - x1, vy = y2 - y1, dist = (float) Math.hypot(vx, vy);
            if (dist < cell * .45f) return;
            int number = moves.length > 1 ? index + 1 : 0;
            int color = Settings.ARROWS[index];
            if (badge) {
                float best = -1, tx = 0, ty = 0;
                // Move a label toward its origin only if a higher-priority badge is in the way.
                for (int k = 0; k < 16; k++) {
                    float offset = cell * (.52f + .13f * k);
                    if (offset > dist - cell * .22f) break;
                    float x = x2 - vx * offset / dist, y = y2 - vy * offset / dist;
                    float free = cell;
                    for (int j = 0; j < index; j++)
                        if (moves[j] != 0)
                            free = Math.min(free, (float) Math.hypot(txs[j] - x, tys[j] - y));
                    if (free > best) {
                        best = free;
                        tx = x;
                        ty = y;
                    }
                    if (free > cell * .45f) break;
                }
                txs[index] = tx;
                tys[index] = ty;
                p.setColor(0xff1a281c);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(tx, ty, cell * .18f, p);
                p.setColor(color);
                p.setStrokeWidth(.022f * cell);
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(tx, ty, cell * .18f, p);
                p.setStyle(Paint.Style.FILL);
                p.setTextSize(.24f * cell);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.DEFAULT_BOLD);
                c.drawText(labels[index], tx, ty - (p.ascent() + p.descent()) / 2, p);
                return;
            }
            float k = number > 1 ? .83f : 1f;
            float w = cell * .075f * k,
                    head = cell * .225f * k,
                    tailOffset = Math.min(.28f * cell, .25f * dist);
            float tipOffset = dist - cell * .058f, wing = tipOffset - .345f * cell * k;
            p.setStyle(Paint.Style.FILL_AND_STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.save();
            c.translate(x1, y1);
            c.rotate((float) Math.toDegrees(Math.atan2(vy, vx)));
            shape.rewind();
            shape.moveTo(tailOffset, -w);
            shape.lineTo(wing, -w);
            shape.lineTo(wing, -head);
            shape.lineTo(tipOffset, 0);
            shape.lineTo(wing, head);
            shape.lineTo(wing, w);
            shape.lineTo(tailOffset, w);
            shape.quadTo(tailOffset - 2 * w, 0, tailOffset, -w);
            shape.close();
            p.setColor(0x80121e15);
            p.setStrokeWidth(.067f * cell * k);
            c.drawPath(shape, p);
            p.setColor(alpha(color, number > 1 ? 225 : 246));
            p.setStrokeWidth(.016f * cell * k);
            c.drawPath(shape, p);
            c.restore();
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!active || pos == null) return false;
        float fx = e.getX(), fy = e.getY();
        int target = squareAt(fx, fy);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (target < 0) return false;
                animated = 0;
                startX = fx;
                startY = fy;
                drag = false;
                if (onSquare != null) return true;
                already = selected == target;
                if (pos.cells[target] * pos.side > 0) {
                    selected = target;
                    from = target;
                    getParent().requestDisallowInterceptTouchEvent(true);
                } else from = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (onSquare != null) return true;
                if (from >= 0 && Math.hypot(fx - startX, fy - startY) > cell * .145f) drag = true;
                fingerX = fx;
                fingerY = fy;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                drag = false;
                from = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                getParent().requestDisallowInterceptTouchEvent(false);
                performClick();
                if (onSquare != null) {
                    if (target >= 0) onSquare.accept(target);
                    return true;
                }
                boolean moved = drag;
                from = -1;
                drag = false;
                if (target >= 0 && selected >= 0 && target != selected) {
                    for (int m : moves)
                        if (a(m) == selected && b(m) == target) {
                            selected = -1;
                            invalidate();
                            if (settings.vibrate)
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            if (onMove != null) onMove.accept(m);
                            return true;
                        }
                    if (pos.cells[target] * pos.side <= 0) {
                        flash(target);
                        selected = -1;
                    } else selected = target;
                } else if (already || moved || target < 0) selected = -1;
                invalidate();
                return true;
        }
        return true;
    }
}
