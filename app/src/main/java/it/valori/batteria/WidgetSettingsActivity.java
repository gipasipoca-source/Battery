package it.valori.batteria;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Regola la trasparenza del widget (pressione lunga sul widget), con il cursore a pillola. */
public class WidgetSettingsActivity extends Activity {
    private SharedPreferences prefs;

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Uscendo in qualsiasi modo il widget resta sulla Home.
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID)));

        prefs = getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE);
        int opacity = prefs.getInt("opacity", BatteryWidget.DEFAULT_OPACITY);

        // Colori secondo il tema scelto nell'app.
        boolean night = Theme.night(this), amoled = Theme.amoled(this);
        int cardColor = amoled ? 0xFF000000 : night ? 0xFF1F1F23 : 0xFFFFFFFF;
        int titleColor = night ? 0xFFF2F2F5 : 0xFF242424;
        int accent = night ? 0xFF4C9AFF : 0xFF1A73E8;
        int trackColor = night ? 0xFF3A3A41 : 0xFFE6E5EA;
        int hintColor = night ? 0xFFA6A6AE : 0xFF696A6C;

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardColor);
        bg.setCornerRadius(dp(36));
        if (amoled) bg.setStroke(dp(1), 0x33FFFFFF);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(bg);
        card.setPadding(dp(26), dp(28), dp(26), dp(26));

        // Titolo a sinistra e valore in blu a destra.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText(Lang.s(this, R.string.background_opacity));
        label.setTextSize(17);
        label.setTextColor(titleColor);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView value = new TextView(this);
        value.setText(opacity + "%");
        value.setTextSize(17);
        value.setTextColor(accent);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(value);
        card.addView(row);

        PillSlider slider = new PillSlider(this, opacity, accent, trackColor, 0xFFFFFFFF);
        slider.setOnValue(v -> {
            value.setText(v + "%");
            prefs.edit().putInt("opacity", v).apply();
            BatteryWidget.updateAll(WidgetSettingsActivity.this);
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        sp.topMargin = dp(17);
        card.addView(slider, sp);

        TextView hint = new TextView(this);
        hint.setText(Lang.s(this, R.string.the_lower_it_is_the_more_of_the_blurre));
        hint.setTextSize(14);
        hint.setTextColor(hintColor);
        hint.setLineSpacing(0, 1.3f);
        hint.setPadding(0, dp(17), 0, 0);
        card.addView(hint);

        FrameLayout root = new FrameLayout(this);
        root.setPadding(dp(12), 0, dp(12), dp(12));
        root.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        getWindow().setGravity(Gravity.BOTTOM);
        getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        BatteryWidget.updateAll(this);
        BatteryWidget.schedule(this);
    }

    /** Cursore a pillola: parte blu fino al pallino, che è bianco con un anello blu. */
    private static final class PillSlider extends View {
        interface Listener {
            void onValue(int v);
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int accent, track, inner;
        private final float ring;
        private int value;
        private Listener listener;

        PillSlider(Context c, int value, int accent, int track, int inner) {
            super(c);
            this.value = value;
            this.accent = accent;
            this.track = track;
            this.inner = inner;
            this.ring = 4 * c.getResources().getDisplayMetrics().density;
            setContentDescription(Lang.s(c, R.string.background_opacity));
        }

        void setOnValue(Listener l) {
            listener = l;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            // Il centro del pallino corre da r a w - r.
            float x0 = r, x1 = w - r;
            float cx = x0 + value / 100f * (x1 - x0);
            paint.setStyle(Paint.Style.FILL);
            // Binario: pillola a tutta larghezza.
            paint.setColor(track);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, paint);
            // Parte blu: cerchio a sinistra, rettangolo, cerchio sotto il pallino. Con il cursore a 0%
            // i due cerchi coincidono e non sporge nulla; il binario non si vede a sinistra del pallino.
            paint.setColor(accent);
            canvas.drawCircle(x0, r, r, paint);
            if (cx > x0) {
                rect.set(x0, 0, cx, h);
                canvas.drawRect(rect, paint);
            }
            canvas.drawCircle(cx, r, r, paint);
            // Pallino pieno (bianco in ogni tema): niente sfondo che traspare al centro.
            paint.setColor(inner);
            canvas.drawCircle(cx, r, r - ring, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE:
                    float r = getHeight() / 2f, x0 = r, x1 = getWidth() - r;
                    int v = Math.round((e.getX() - x0) / (x1 - x0) * 20f) * 5;
                    v = Math.max(0, Math.min(100, v));
                    if (v != value) {
                        value = v;
                        invalidate();
                        // Solo quando il dito cambia davvero il valore: un tick, più marcato a 0%, 50% e 100%.
                        SliderHaptics.perform(this, v, 0, 100, true);
                        if (listener != null) listener.onValue(v);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
    }
}
