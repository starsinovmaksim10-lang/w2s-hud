package com.ws.hud;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#0B0D12"));
        root.setPadding(dp(24), dp(24), dp(24), dp(24));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(28), dp(24), dp(28));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#141821"));
        cardBg.setCornerRadius(dp(16));
        cardBg.setStroke(dp(1), Color.parseColor("#252D3D"));
        card.setBackground(cardBg);

        TextView logo = new TextView(this);
        logo.setText("WS");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(30);
        logo.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.BLACK);
        circle.setStroke(dp(2), Color.parseColor("#00E5FF"));
        logo.setBackground(circle);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(76), dp(76));
        logoLp.bottomMargin = dp(16);
        card.addView(logo, logoLp);

        TextView title = new TextView(this);
        title.setText("WS CLIENT");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("CounterFlame v1.5  •  UNDETECTED");
        sub.setTextColor(Color.parseColor("#00E676"));
        sub.setTextSize(13);
        sub.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(22);
        card.addView(sub, subLp);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#9BA6B8"));
        statusView.setTextSize(12);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.bottomMargin = dp(18);
        card.addView(statusView, stLp);

        Button startBtn = makeButton("ЗАПУСТИТЬ WS OVERLAY", "#00B8D4", "#061016");
        startBtn.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Включи разрешение «Поверх других окон» для WS 1.5", Toast.LENGTH_LONG).show();
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            }
            startForegroundService(new Intent(this, OverlayService.class));
            Toast.makeText(this, "WS Client активен. Открывай CounterFlame 1.5", Toast.LENGTH_SHORT).show();
            moveTaskToBack(true);
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        btnLp.bottomMargin = dp(10);
        card.addView(startBtn, btnLp);

        Button stopBtn = makeButton("ОСТАНОВИТЬ", "#232A38", "#E2E8F0");
        stopBtn.setOnClickListener(v -> {
            stopService(new Intent(this, OverlayService.class));
            Toast.makeText(this, "WS Client выгружен", Toast.LENGTH_SHORT).show();
        });
        card.addView(stopBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        root.addView(card, cardLp);
        setContentView(root);
        updateStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private void updateStatus() {
        if (Settings.canDrawOverlays(this)) {
            statusView.setText("Разрешение поверх окон: АКТИВНО\nГотово к запуску поверх CounterFlame 1.5");
            statusView.setTextColor(Color.parseColor("#80CBC4"));
        } else {
            statusView.setText("Нужно разрешение «Поверх других окон»\nНажми кнопку ниже для настройки");
            statusView.setTextColor(Color.parseColor("#FFAB40"));
        }
    }

    private Button makeButton(String text, String bgHex, String textHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.parseColor(textHex));
        b.setTextSize(14);
        b.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(10));
        b.setBackground(gd);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
