package it.valori.batteria;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Regola la trasparenza del widget mentre lo si guarda sulla Home. */
public class WidgetSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Uscendo in qualsiasi modo il widget resta sulla Home.
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID)));

        SharedPreferences prefs = getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE);
        int opacity = prefs.getInt("opacity", BatteryWidget.DEFAULT_OPACITY);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad / 2);

        TextView title = new TextView(this);
        title.setText("Sfondo del widget");
        title.setTextSize(20);
        box.addView(title);

        TextView value = new TextView(this);
        value.setText("Opacità " + opacity + "%");
        value.setPadding(0, pad / 2, 0, pad / 2);
        box.addView(value);

        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(opacity);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                value.setText("Opacità " + progress + "%");
                prefs.edit().putInt("opacity", progress).apply();
                BatteryWidget.updateAll(WidgetSettingsActivity.this);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        box.addView(bar);

        TextView hint = new TextView(this);
        hint.setText("Più è trasparente, più si vede la sfocatura di One UI.");
        hint.setTextSize(13);
        hint.setPadding(0, pad / 2, 0, pad / 2);
        box.addView(hint);

        Button done = new Button(this);
        done.setText("Fatto");
        done.setOnClickListener(x -> finish());
        box.addView(done);

        setContentView(box);
        getWindow().setGravity(Gravity.BOTTOM);
        getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        BatteryWidget.updateAll(this);
        BatteryWidget.schedule(this);
    }
}
