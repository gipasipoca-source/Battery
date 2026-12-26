package it.valori.batteria;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/** Gli archi del widget piccolo: batteria a sinistra, temperatura a destra. */
final class Gauges {
    private static final float CELL = 300f, STROKE = 34f;

    private Gauges() {
    }

    /**
     * Un arco (solo batteria) oppure due affiancati (batteria e temperatura).
     * Con white (opacità dello sfondo a 0%) icona e numero sono bianchi #FFFFFF e la traccia è bianca tenue, in ogni tema.
     */
    static Bitmap render(int level, boolean charging, float tempC, boolean night, boolean dual, boolean white) {
        Bitmap bmp = Bitmap.createBitmap((int) (dual ? CELL * 2 : CELL), (int) CELL, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int ink = white ? WidgetInk.WHITE : night ? 0xFFFAFAFF : 0xFF0B0B0D;
        int track = night || white ? 0x40FFFFFF : 0x24000000;

        boolean low = level <= 20;
        gauge(c, 0, ink, track, level / 100f, low ? 0xFFFFA070 : 0xFF8BE05A, low ? 0xFFE5432C : 0xFF1FC85A,
                false, String.valueOf(level), charging);

        if (dual) {
            boolean known = !Float.isNaN(tempC);
            int c1 = 0xFF7FD4FF, c2 = 0xFF2F8CF0;
            if (known && tempC >= 42) {
                c1 = 0xFFFFA070;
                c2 = 0xFFE5432C;
            } else if (known && tempC >= 38) {
                c1 = 0xFFFFD166;
                c2 = 0xFFFF9F1C;
            }
            gauge(c, CELL, ink, track, known ? tempC / 50f : 0f, c1, c2,
                    true, known ? Math.round(tempC) + "°" : "–", false);
        }
        return bmp;
    }

    /** Arco di 270° aperto in basso, con icona al centro e numero sotto. */
    private static void gauge(Canvas c, float left, int ink, int track, float frac, int c1, int c2,
                              boolean thermometer, String text, boolean bolt) {
        float cx = left + CELL / 2, cy = CELL * 0.47f, r = CELL / 2 - STROKE / 2 - 14;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);

        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(track);
        c.drawArc(oval, 135, 270, false, arc);

        float sweep = 270f * Math.max(0f, Math.min(1f, frac));
        if (sweep > 0) {
            // Il gradiente parte dall'inizio dell'arco (in basso a sinistra), 9° prima
            // così anche la punta arrotondata ha il primo colore.
            SweepGradient g = new SweepGradient(cx, cy, new int[]{c1, c1, c2, c2},
                    new float[]{0f, 0.025f, 0.775f, 1f});
            Matrix m = new Matrix();
            m.setRotate(126, cx, cy);
            g.setLocalMatrix(m);
            // Con un gradiente l'opacità del pennello si applica ai colori: va tolta
            // (altrimenti l'arco colorato prende la trasparenza della traccia grigia).
            arc.setColor(0xFF000000);
            arc.setShader(g);
            c.drawArc(oval, 135, Math.max(sweep, 1f), false, arc);
            arc.setShader(null);
        }

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(ink);
        if (thermometer) thermometer(c, cx, cy - 14, 84, fill);
        else battery(c, cx, cy - 14, 84, fill, bolt);

        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(ink);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTextSize(66);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        c.drawText(text, cx, cy + r * 0.72f + 24, t);
    }

    private static void battery(Canvas c, float cx, float cy, float h, Paint fill, boolean bolt) {
        float w = h * 0.56f, nubH = h * 0.09f, nubW = w * 0.42f, top = cy - h / 2;
        RectF body = new RectF(cx - w / 2, top + nubH, cx + w / 2, cy + h / 2);
        Path path = new Path();
        path.addRoundRect(body, w * 0.22f, w * 0.22f, Path.Direction.CW);
        path.addRoundRect(new RectF(cx - nubW / 2, top, cx + nubW / 2, top + nubH + 2),
                nubH / 2, nubH / 2, Path.Direction.CW);
        if (bolt) {
            // In carica: il fulmine è un vuoto dentro la batteria.
            float bh = body.height();
            Path b = new Path();
            b.moveTo(cx + 0.06f * w, body.top + 0.12f * bh);
            b.lineTo(cx - 0.26f * w, body.top + 0.55f * bh);
            b.lineTo(cx - 0.02f * w, body.top + 0.55f * bh);
            b.lineTo(cx - 0.08f * w, body.bottom - 0.12f * bh);
            b.lineTo(cx + 0.26f * w, body.top + 0.45f * bh);
            b.lineTo(cx + 0.02f * w, body.top + 0.45f * bh);
            b.close();
            path.op(b, Path.Op.DIFFERENCE);
        }
        c.drawPath(path, fill);
    }

    private static void thermometer(Canvas c, float cx, float cy, float h, Paint fill) {
        float stem = h * 0.2f, bulb = h * 0.2f, top = cy - h / 2, bottom = cy + h / 2;
        c.drawRoundRect(new RectF(cx - stem / 2, top, cx + stem / 2, bottom - bulb), stem / 2, stem / 2, fill);
        c.drawCircle(cx, bottom - bulb, bulb, fill);
    }
}
