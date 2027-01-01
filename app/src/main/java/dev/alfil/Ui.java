package dev.alfil;

import static android.view.Gravity.*;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

import java.util.*;
import java.util.function.*;

final class Ui {
    static final int BG = 0xff101513,
            SURFACE = 0xff1c2320,
            SOFT = 0xff272f2b,
            RIM = 0xff343e39,
            INK = 0xfff6f8f4,
            SUB = 0xffa9b5ad,
            FAINT = 0xff84948b,
            ACCENT = 0xffb6f56a,
            ON = 0xff17250f,
            MOSS = 0xff2d4026,
            BLUE = 0xff82d4ff,
            GOLD = 0xffffbd73,
            RED = 0xffff918b,
            LILAC = 0xffc6adff;
    static final int MATCH = -1, WRAP = -2;
    final Context c;
    final float density;
    static final Map<Integer, Typeface> faces = new HashMap<>();

    Ui(Context context) {
        c = context;
        density = c.getResources().getDisplayMetrics().density;
    }

    int dp(float d) {
        return Math.round(d * density);
    }

    int size(int x) {
        return x < 0 ? x : dp(x);
    }

    int width() {
        return c.getResources().getConfiguration().screenWidthDp;
    }

    int height() {
        return c.getResources().getConfiguration().screenHeightDp;
    }

    Typeface face(int weight) {
        Typeface f = faces.get(weight);
        if (f == null) {
            try {
                f =
                        new Typeface.Builder(c.getAssets(), "Manrope.ttf")
                                .setFontVariationSettings("'wght' " + weight)
                                .setWeight(weight)
                                .build();
            } catch (Exception ignored) {
            }
            if (f == null)
                f = Typeface.create("sans-serif", weight >= 650 ? Typeface.BOLD : Typeface.NORMAL);
            faces.put(weight, f);
        }
        return f;
    }

    static int alpha(int color, int value) {
        return (color & 0xffffff) | (value << 24);
    }

    GradientDrawable shape(int fill, float radius) {
        return shape(fill, radius, 0);
    }

    GradientDrawable shape(int fill, float radius, int line) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (line != 0) g.setStroke(Math.max(1, dp(.7f)), line);
        return g;
    }

    RippleDrawable tap(int fill, float radius, int line) {
        return new RippleDrawable(
                ColorStateList.valueOf(fill == ACCENT ? 0x40101b10 : 0x24ffffff),
                shape(fill, radius, line),
                shape(Color.WHITE, radius));
    }

    void pad(View v, int l, int t, int r, int b) {
        v.setPadding(dp(l), dp(t), dp(r), dp(b));
    }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(CENTER_VERTICAL);
        return l;
    }

    LinearLayout panel() {
        LinearLayout box = col();
        box.setBackground(shape(SURFACE, 20, RIM));
        pad(box, 16, 14, 16, 14);
        return box;
    }

    LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(size(w), size(h));
    }

    <T extends View> T add(LinearLayout l, T v, int w, int h) {
        l.addView(v, lp(w, h));
        return v;
    }

    <T extends View> T add(LinearLayout l, T v) {
        return add(l, v, MATCH, WRAP);
    }

    <T extends View> T flex(LinearLayout l, T v, int h) {
        l.addView(v, new LinearLayout.LayoutParams(0, size(h), 1));
        return v;
    }

    <T extends View> T grow(LinearLayout l, T v) {
        l.addView(v, new LinearLayout.LayoutParams(MATCH, 0, 1));
        return v;
    }

    void space(LinearLayout l, int size) {
        if (l.getOrientation() == LinearLayout.HORIZONTAL) add(l, new Space(c), size, 1);
        else add(l, new Space(c), 1, size);
    }

    void divider(LinearLayout l) {
        View v = new View(c);
        v.setBackgroundColor(RIM);
        l.addView(v, new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(.65f))));
    }

    void end(LinearLayout l) {
        flex(l, new Space(c), 1);
    }

    void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        v.setLayoutParams(p);
    }

    TextView text(String s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setIncludeFontPadding(false);
        t.setTextColor(color);
        t.setTypeface(face(weight));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(START | CENTER_VERTICAL);
        t.setText(s);
        t.setLineSpacing(dp(2), 1);
        return t;
    }

    TextView line(String s, float sp, int color, int weight) {
        TextView t = text(s, sp, color, weight);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setHorizontallyScrolling(false);
        return t;
    }

    TextView center(String s, float sp, int color, int weight) {
        TextView t = line(s, sp, color, weight);
        t.setGravity(CENTER);
        return t;
    }

    TextView body(String s) {
        TextView t = text(s, 14, SUB, 500);
        t.setLineSpacing(dp(3), 1.03f);
        return t;
    }

    TextView label(String s) {
        TextView t = line(s.toUpperCase(new Locale("es")), 11, SUB, 800);
        t.setLetterSpacing(.1f);
        return t;
    }

    TextView badge(String s, int color) {
        TextView t = center(s, 12, color, 800);
        pad(t, 10, 5, 10, 5);
        t.setBackground(shape(alpha(color, 28), 16));
        return t;
    }

    TextView title(String s) {
        return text(s, 22, INK, 800);
    }

    ImageView icon(int res, int color) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImageResource(res);
        v.setColorFilter(color);
        return v;
    }

    ImageView action(
            int res, String description, int color, int fill, int dim, int ico, Runnable cb) {
        ImageView t = icon(res, color);
        int pad = (dim - ico) / 2;
        pad(t, pad, pad, pad, pad);
        t.setBackground(tap(fill, Math.min(16, dim / 2), 0));
        t.setOnClickListener(v -> cb.run());
        t.setContentDescription(description);
        t.setTooltipText(description);
        t.setFocusable(true);
        return t;
    }

    LinearLayout button(String s, int res, int fill, int fg, Runnable cb) {
        LinearLayout r = row();
        r.setGravity(CENTER);
        pad(r, 12, 7, 12, 7);
        r.setMinimumHeight(dp(46));
        r.setBackground(tap(fill, 14, 0));
        r.setOnClickListener(v -> cb.run());
        r.setFocusable(true);
        if (res != 0) {
            add(r, icon(res, fg), 19, 19);
            space(r, 8);
        }
        TextView t = center(s, 14, fg, 800);
        add(r, t, WRAP, WRAP);
        r.setContentDescription(s);
        return r;
    }

    LinearLayout primary(String s, int icon, Runnable cb) {
        return button(s, icon, ACCENT, ON, cb);
    }

    LinearLayout second(String s, int icon, Runnable cb) {
        return button(s, icon, SOFT, INK, cb);
    }

    LinearLayout item(String s, String desc, int res, int tint, Runnable cb) {
        LinearLayout r = row();
        r.setMinimumHeight(dp(58));
        pad(r, 6, 9, 6, 9);
        if (res != 0) {
            ImageView iv = icon(res, tint);
            iv.setBackground(shape(alpha(tint, 24), 13));
            pad(iv, 10, 10, 10, 10);
            add(r, iv, 41, 41);
            space(r, 13);
        }
        LinearLayout title = flex(r, col(), WRAP);
        add(title, text(s, 15, INK, 750));
        if (desc != null && !desc.isEmpty()) {
            space(title, 3);
            TextView sub = text(desc, 12.5f, SUB, 500);
            sub.setLineSpacing(dp(1), 1);
            add(title, sub);
        }
        if (cb != null) {
            space(r, 8);
            add(r, icon(dev.alfil.R.drawable.ic_chevron_right, FAINT), 18, 18);
            r.setBackground(tap(0, 14, 0));
            r.setOnClickListener(v -> cb.run());
            r.setFocusable(true);
        }
        return r;
    }

    LinearLayout setting(String title, String info, boolean value, Consumer<Boolean> cb) {
        LinearLayout r = row();
        pad(r, 0, 7, 0, 7);
        LinearLayout labels = flex(r, col(), WRAP);
        add(labels, text(title, 14, INK, 700));
        if (info != null) {
            space(labels, 2);
            add(labels, text(info, 12.5f, SUB, 500));
        }
        Switch sw = new Switch(c);
        sw.setChecked(value);
        sw.setShowText(false);
        sw.setContentDescription(title);
        ColorStateList thumb =
                new ColorStateList(
                        new int[][] {{android.R.attr.state_checked}, {}}, new int[] {ACCENT, SUB});
        ColorStateList track =
                new ColorStateList(
                        new int[][] {{android.R.attr.state_checked}, {}},
                        new int[] {0xff63884e, RIM});
        sw.setThumbTintList(thumb);
        sw.setTrackTintList(track);
        sw.setOnCheckedChangeListener((v, b) -> cb.accept(b));
        space(r, 10);
        add(r, sw, WRAP, 40);
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    LinearLayout segment(String[] labels, int value, IntConsumer cb) {
        LinearLayout r = row();
        r.setBackground(shape(0xff121815, 14));
        pad(r, 4, 4, 4, 4);
        TextView[] views = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int n = i;
            TextView t = center(labels[i], labels.length > 4 ? 13 : 13.5f, SUB, 750);
            t.setMinimumWidth(0);
            t.setFocusable(true);
            views[i] = t;
            flex(r, t, 36);
            t.setOnClickListener(
                    v -> {
                        select(views, n);
                        cb.accept(n);
                    });
        }
        select(views, value);
        return r;
    }

    void select(TextView[] views, int sel) {
        for (int i = 0; i < views.length; i++) {
            TextView t = views[i];
            t.setTextColor(i == sel ? ACCENT : SUB);
            t.setBackground(tap(i == sel ? MOSS : 0, 11, i == sel ? 0xff435b38 : 0));
            t.setSelected(i == sel);
        }
    }

    LinearLayout slider(String label, int min, int max, int value, String suffix, IntConsumer cb) {
        LinearLayout box = col();
        LinearLayout head = add(box, row(), MATCH, 34);
        flex(head, line(label, 15, INK, 750), WRAP);
        TextView count = add(head, badge(value + suffix, ACCENT), WRAP, WRAP);
        LinearLayout line = add(box, row(), MATCH, 44);
        SeekBar seek = new SeekBar(c);
        seek.setMax(max - min);
        seek.setProgress(value - min);
        seek.setContentDescription(label);
        seek.setProgressTintList(ColorStateList.valueOf(ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(ACCENT));
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar s, int i, boolean user) {
                        count.setText((i + min) + suffix);
                        cb.accept(i + min);
                    }

                    public void onStartTrackingTouch(SeekBar s) {}

                    public void onStopTrackingTouch(SeekBar s) {}
                });
        add(
                line,
                action(
                        R.drawable.ic_minus,
                        "Reducir " + label,
                        SUB,
                        SOFT,
                        36,
                        16,
                        () -> seek.setProgress(seek.getProgress() - 1)),
                36,
                36);
        flex(line, seek, 44);
        add(
                line,
                action(
                        R.drawable.ic_plus,
                        "Aumentar " + label,
                        SUB,
                        SOFT,
                        36,
                        16,
                        () -> seek.setProgress(seek.getProgress() + 1)),
                36,
                36);
        return box;
    }

    EditText input(String hint, boolean multi) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(FAINT);
        e.setTextColor(INK);
        e.setTextSize(15);
        e.setTypeface(face(550));
        e.setIncludeFontPadding(false);
        e.setBackground(shape(0xff111815, 14, RIM));
        pad(e, 14, 13, 14, 13);
        e.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        | (multi ? android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        e.setGravity(START | (multi ? TOP : CENTER_VERTICAL));
        e.setSingleLine(!multi);
        if (multi) {
            e.setMinLines(4);
            e.setMaxLines(10);
            e.setHorizontallyScrolling(false);
        } else e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(multi ? 1500000 : 250)});
        return e;
    }

    ScrollView scroll(View child) {
        ScrollView sc = new ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        sc.addView(child, new ScrollView.LayoutParams(MATCH, WRAP));
        return sc;
    }

    void toast(String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    void copy(String label, String s) {
        c.getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText(label, s));
        if (Build.VERSION.SDK_INT < 33) toast(label + " copiado");
    }

    String paste() {
        ClipData data = c.getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
        if (data == null || data.getItemCount() == 0) return "";
        CharSequence s = data.getItemAt(0).getText();
        return s == null ? "" : s.toString().trim();
    }

    final class Sheet {
        final Dialog dialog;
        final LinearLayout shell, content;
        final ScrollView scroll;

        Sheet(String name) {
            dialog = new Dialog(c, android.R.style.Theme_Material_Dialog_NoActionBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            shell = col();
            GradientDrawable bg = shape(SURFACE, 0);
            float r = dp(26);
            bg.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
            shell.setBackground(bg);
            pad(shell, 19, 10, 19, 18);
            View grip = new View(c);
            grip.setBackground(shape(0xff43524b, 3));
            LinearLayout.LayoutParams params = lp(40, 4);
            params.gravity = CENTER_HORIZONTAL;
            shell.addView(grip, params);
            space(shell, 7);
            LinearLayout head = add(shell, Ui.this.row(), MATCH, 46);
            flex(head, line(name, 20, INK, 800), MATCH);
            add(head, action(R.drawable.ic_x, "Cerrar", SUB, SOFT, 36, 18, this::close), 36, 36);
            space(shell, 8);
            content = col();
            scroll =
                    new ScrollView(c) {
                        protected void onMeasure(int w, int h) {
                            int footer = shell.getChildCount() > 5 ? 57 : 0;
                            int max = Math.max(dp(80), dp(height() - 182 - footer));
                            int spec =
                                    MeasureSpec.makeMeasureSpec(
                                            Math.min(max, MeasureSpec.getSize(h)),
                                            MeasureSpec.AT_MOST);
                            super.onMeasure(w, spec);
                        }
                    };
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
            shell.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1f));
            dialog.setContentView(shell);
            dialog.setCanceledOnTouchOutside(true);
            Window win = dialog.getWindow();
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setGravity(BOTTOM);
            win.setDimAmount(.65f);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        void show() {
            dialog.show();
            dialog.getWindow()
                    .setLayout(
                            Math.min(c.getResources().getDisplayMetrics().widthPixels, dp(540)),
                            WRAP);
        }

        void close() {
            dialog.dismiss();
        }

        void row(String label, String sub, int info, int color, Runnable cb) {
            add(
                    content,
                    item(
                            label,
                            sub,
                            info,
                            color,
                            () -> {
                                close();
                                cb.run();
                            }));
        }

        void actionButton(String label, int icon, Runnable cb) {
            space(content, 13);
            add(content, primary(label, icon, cb), MATCH, 50);
            space(content, 5);
        }

        void message(String s) {
            add(content, body(s));
            space(content, 12);
        }
    }

    Sheet sheet(String name) {
        return new Sheet(name);
    }

    void alert(String title, String text) {
        Sheet s = sheet(title);
        s.message(text);
        s.actionButton("Entendido", 0, s::close);
        s.show();
    }

    void confirm(String title, String message, String label, Runnable callback) {
        Sheet s = sheet(title);
        s.message(message);
        LinearLayout line = add(s.content, row());
        flex(line, second("Cancelar", 0, s::close), 48);
        space(line, 10);
        flex(
                line,
                primary(
                        label,
                        0,
                        () -> {
                            s.close();
                            callback.run();
                        }),
                48);
        s.show();
    }
}
