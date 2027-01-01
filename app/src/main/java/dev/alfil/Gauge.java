package dev.alfil;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Gauge extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float ratio = .5f;
    private boolean flipped;

    Gauge(Context c) {
        super(c);
    }

    void set(int score, boolean flip) {
        ratio = (float) Math.max(.015, Math.min(.985, Engine.whiteChance(score)));
        flipped = flip;
        setContentDescription("Evaluación para blancas " + Engine.format(score));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        path.reset();
        path.addRoundRect(0, 0, w, h, h * .5f, h * .5f, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        c.drawColor(0xff45544e);
        p.setColor(0xffebf3e7);
        c.drawRect(flipped ? w * (1 - ratio) : 0, 0, flipped ? w : w * ratio, h, p);
        p.setColor(0x66232c28);
        c.drawRect(w / 2 - h * .075f, 0, w / 2 + h * .075f, h, p);
        c.restore();
    }
}
