package com.ws.hud;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;

public class OverlayService extends Service {

    private WindowManager wm;
    private WsIconView iconView;
    private WindowManager.LayoutParams iconParams;

    private FovOverlayView fovView;
    private WindowManager.LayoutParams fovParams;

    private LinearLayout watermarkView;
    private WindowManager.LayoutParams watermarkParams;
    private View watermarkTopLine;

    private LinearLayout menuView;
    private WindowManager.LayoutParams menuParams;
    private LinearLayout tabBar;
    private LinearLayout contentContainer;
    private ScrollView contentScroll;
    private View menuAccentLine;
    private boolean menuOpen = false;

    private int activeTab = 0;
    private final String[] TAB_NAMES = {"AIMBOT", "VISUALS", "RAGE", "SKINS", "MISC"};

    private final Map<String, Boolean> bools = new HashMap<>();
    private final Map<String, Integer> ints = new HashMap<>();
    private final Map<String, Integer> choices = new HashMap<>();

    private final int[] FOV_COLORS = {
            Color.parseColor("#00E5FF"),
            Color.WHITE,
            Color.parseColor("#FF2E4D"),
            Color.parseColor("#00E676"),
            Color.parseColor("#B388FF"),
            Color.parseColor("#FFD600")
    };
    private final String[] FOV_COLOR_NAMES = {"Cyan", "White", "Red", "Green", "Purple", "Yellow"};

    private final int[] ACCENT_COLORS = {
            Color.parseColor("#00E5FF"),
            Color.parseColor("#FF2E4D"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#00E676"),
            Color.parseColor("#FFB300")
    };
    private final String[] ACCENT_NAMES = {"Cyan", "Crimson", "Purple", "Emerald", "Gold"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private float rgbHue = 0f;
    private final Runnable rgbTask = new Runnable() {
        @Override
        public void run() {
            if (isFovActive() && getBool("fov_rgb", false)) {
                rgbHue = (rgbHue + 4f) % 360f;
                if (fovView != null) fovView.invalidate();
                handler.postDelayed(this, 33);
            }
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundCompat();
        initDefaults();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        setupFovOverlay();
        setupWatermark();
        setupFloatingIcon();
    }

    private void startForegroundCompat() {
        NotificationChannel ch = new NotificationChannel(
                "ws_hud_ch", "WS Overlay", NotificationManager.IMPORTANCE_LOW);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);

        Notification notif = new Notification.Builder(this, "ws_hud_ch")
                .setContentTitle("WS Client 1.5")
                .setContentText("Overlay active")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, notif);
        }
    }

    private void initDefaults() {
        bools.put("aim_enable", false);
        bools.put("fov_draw", true);
        bools.put("fov_rgb", false);
        bools.put("fov_fill", false);
        bools.put("fov_dot", true);
        bools.put("fov_outline", false);
        bools.put("aim_vischeck", true);
        bools.put("misc_watermark", false);
        bools.put("misc_antiban", true);
        bools.put("misc_streamproof", true);

        ints.put("fov_radius", 160);
        ints.put("fov_thick", 3);
        ints.put("fov_off_x", 0);
        ints.put("fov_off_y", 0);
        ints.put("aim_smooth", 4);
        ints.put("aim_hitchance", 88);
        ints.put("aim_trig_delay", 25);
        ints.put("aim_rcs_x", 75);
        ints.put("aim_rcs_y", 85);
        ints.put("aim_mp", 65);
        ints.put("aim_killdelay", 120);
        ints.put("vis_cam_fov", 90);
        ints.put("vis_tp_dist", 110);
        ints.put("rage_spin", 18);
        ints.put("rage_fakelag", 6);
        ints.put("rage_firerate", 2);
        ints.put("rage_speed", 14);
        ints.put("skin_wear", 1);
        ints.put("skin_seed", 412);
        ints.put("misc_opacity", 94);
        ints.put("misc_icon_size", 56);

        choices.put("fov_color", 0);
        choices.put("misc_accent", 0);
    }

    private boolean getBool(String k, boolean def) {
        Boolean v = bools.get(k);
        return v != null ? v : def;
    }

    private int getInt(String k, int def) {
        Integer v = ints.get(k);
        return v != null ? v : def;
    }

    private int getChoice(String k, int def) {
        Integer v = choices.get(k);
        return v != null ? v : def;
    }

    private int accent() {
        int idx = getChoice("misc_accent", 0);
        return ACCENT_COLORS[idx % ACCENT_COLORS.length];
    }

    private boolean isFovActive() {
        return getBool("aim_enable", false) && getBool("fov_draw", true);
    }

    private void updateFovVisuals() {
        if (fovView == null) return;
        boolean active = isFovActive();
        fovView.setVisibility(active ? View.VISIBLE : View.GONE);
        fovView.invalidate();
        handler.removeCallbacks(rgbTask);
        if (active && getBool("fov_rgb", false)) {
            handler.post(rgbTask);
        }
    }

    private void updateWatermarkVisuals() {
        if (watermarkView == null) return;
        watermarkView.setVisibility(getBool("misc_watermark", false) ? View.VISIBLE : View.GONE);
        if (watermarkTopLine != null) watermarkTopLine.setBackgroundColor(accent());
    }

    private void setupFovOverlay() {
        fovView = new FovOverlayView(this);
        fovView.setVisibility(View.GONE);
        fovParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            fovParams.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        wm.addView(fovView, fovParams);
    }

    private void setupWatermark() {
        watermarkView = new LinearLayout(this);
        watermarkView.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#CC0D1017"));
        bg.setCornerRadius(dp(6));
        bg.setStroke(dp(1), Color.parseColor("#252D3D"));
        watermarkView.setBackground(bg);

        watermarkTopLine = new View(this);
        watermarkTopLine.setBackgroundColor(accent());
        watermarkView.addView(watermarkTopLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(2)));

        TextView tv = new TextView(this);
        tv.setText("  WS CLIENT  |  CF v1.5  |  UNDETECTED  |  120 FPS  ");
        tv.setTextColor(Color.parseColor("#E6EDF7"));
        tv.setTextSize(10);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(dp(4), dp(4), dp(4), dp(5));
        watermarkView.addView(tv);
        watermarkView.setVisibility(View.GONE);

        watermarkParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        watermarkParams.gravity = Gravity.TOP | Gravity.START;
        watermarkParams.x = dp(14);
        watermarkParams.y = dp(12);
        wm.addView(watermarkView, watermarkParams);
    }

    private void setupFloatingIcon() {
        iconView = new WsIconView(this);
        int size = dp(getInt("misc_icon_size", 56));
        iconParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        iconParams.gravity = Gravity.TOP | Gravity.START;
        iconParams.x = dp(20);
        iconParams.y = dp(120);

        final int[] startPos = new int[2];
        final float[] startTouch = new float[2];
        final boolean[] moved = new boolean[1];

        iconView.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startPos[0] = iconParams.x;
                    startPos[1] = iconParams.y;
                    startTouch[0] = e.getRawX();
                    startTouch[1] = e.getRawY();
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - startTouch[0];
                    float dy = e.getRawY() - startTouch[1];
                    if (Math.hypot(dx, dy) > dp(8)) moved[0] = true;
                    if (moved[0]) {
                        iconParams.x = startPos[0] + (int) dx;
                        iconParams.y = startPos[1] + (int) dy;
                        wm.updateViewLayout(iconView, iconParams);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) toggleMenu();
                    return true;
            }
            return false;
        });
        wm.addView(iconView, iconParams);
    }

    private void resizeIcon() {
        if (iconView == null || iconParams == null) return;
        int sz = dp(getInt("misc_icon_size", 56));
        iconParams.width = sz;
        iconParams.height = sz;
        wm.updateViewLayout(iconView, iconParams);
        iconView.invalidate();
    }

    private void toggleMenu() {
        if (menuOpen) closeMenu();
        else openMenu();
    }

    private void openMenu() {
        if (menuOpen) return;
        buildMenuView();

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.min((int) (dm.widthPixels * 0.86f), dp(580));
        int h = Math.min((int) (dm.heightPixels * 0.82f), dp(420));

        menuParams = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        menuParams.gravity = Gravity.TOP | Gravity.START;
        menuParams.x = (dm.widthPixels - w) / 2;
        menuParams.y = (dm.heightPixels - h) / 2;

        wm.addView(menuView, menuParams);
        menuOpen = true;
    }

    private void closeMenu() {
        if (!menuOpen || menuView == null) return;
        try {
            wm.removeView(menuView);
        } catch (Exception ignored) {}
        menuView = null;
        menuOpen = false;
    }

    private void buildMenuView() {
        menuView = new LinearLayout(this);
        menuView.setOrientation(LinearLayout.VERTICAL);
        applyMenuBackground();

        menuAccentLine = new View(this);
        menuAccentLine.setBackgroundColor(accent());
        menuView.addView(menuAccentLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)));

        // Draggable Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Color.parseColor("#11151E"));
        header.setPadding(dp(12), dp(8), dp(10), dp(8));

        TextView badge = new TextView(this);
        badge.setText("WS");
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(11);
        badge.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(Color.BLACK);
        badgeBg.setStroke(dp(1), accent());
        badge.setBackground(badgeBg);
        header.addView(badge, new LinearLayout.LayoutParams(dp(26), dp(26)));

        TextView title = new TextView(this);
        title.setText("  WS CLIENT  ");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        header.addView(title);

        TextView ver = new TextView(this);
        ver.setText("CF v1.5");
        ver.setTextColor(accent());
        ver.setTextSize(10);
        ver.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        ver.setPadding(dp(6), dp(2), dp(6), dp(2));
        GradientDrawable verBg = new GradientDrawable();
        verBg.setColor(Color.parseColor("#1B2230"));
        verBg.setCornerRadius(dp(4));
        ver.setBackground(verBg);
        header.addView(ver);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView status = new TextView(this);
        status.setText("● UNDETECTED  ");
        status.setTextColor(Color.parseColor("#00E676"));
        status.setTextSize(10);
        status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        header.addView(status);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.parseColor("#CBD5E1"));
        closeBtn.setTextSize(14);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(dp(8), dp(2), dp(8), dp(2));
        closeBtn.setOnClickListener(v -> closeMenu());
        header.addView(closeBtn);

        final int[] dragPos = new int[2];
        final float[] dragTouch = new float[2];
        header.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    dragPos[0] = menuParams.x;
                    dragPos[1] = menuParams.y;
                    dragTouch[0] = e.getRawX();
                    dragTouch[1] = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    menuParams.x = dragPos[0] + (int) (e.getRawX() - dragTouch[0]);
                    menuParams.y = dragPos[1] + (int) (e.getRawY() - dragTouch[1]);
                    wm.updateViewLayout(menuView, menuParams);
                    return true;
            }
            return false;
        });
        menuView.addView(header);

        // Body: Left Sidebar + Right Scrollable Panel
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);

        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.VERTICAL);
        tabBar.setBackgroundColor(Color.parseColor("#10141D"));
        tabBar.setPadding(dp(6), dp(8), dp(6), dp(8));
        body.addView(tabBar, new LinearLayout.LayoutParams(
                dp(96), LinearLayout.LayoutParams.MATCH_PARENT));

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#1F2636"));
        body.addView(divider, new LinearLayout.LayoutParams(
                dp(1), LinearLayout.LayoutParams.MATCH_PARENT));

        contentScroll = new ScrollView(this);
        contentScroll.setVerticalScrollBarEnabled(true);
        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(dp(12), dp(8), dp(12), dp(16));
        contentScroll.addView(contentContainer);
        body.addView(contentScroll, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        menuView.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        renderTabs();
        renderTabContent();
    }

    private void applyMenuBackground() {
        if (menuView == null) return;
        int alpha = Math.round(getInt("misc_opacity", 94) * 2.55f);
        alpha = Math.max(120, Math.min(255, alpha));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(alpha, 13, 16, 23));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor("#252F42"));
        menuView.setBackground(bg);
    }

    private void renderTabs() {
        tabBar.removeAllViews();
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int idx = i;
            TextView tab = new TextView(this);
            tab.setText(TAB_NAMES[i]);
            tab.setTextSize(11);
            tab.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.setPadding(dp(10), dp(11), dp(8), dp(11));

            GradientDrawable tbg = new GradientDrawable();
            tbg.setCornerRadius(dp(7));
            if (idx == activeTab) {
                tbg.setColor(Color.parseColor("#1C2436"));
                tbg.setStroke(dp(1), accent());
                tab.setTextColor(accent());
            } else {
                tbg.setColor(Color.TRANSPARENT);
                tab.setTextColor(Color.parseColor("#8B97AD"));
            }
            tab.setBackground(tbg);
            tab.setOnClickListener(v -> {
                activeTab = idx;
                renderTabs();
                renderTabContent();
                contentScroll.scrollTo(0, 0);
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            tabBar.addView(tab, lp);
        }
    }

    private void renderTabContent() {
        contentContainer.removeAllViews();
        switch (activeTab) {
            case 0: buildAimbotTab(); break;
            case 1: buildVisualsTab(); break;
            case 2: buildRageTab(); break;
            case 3: buildSkinsTab(); break;
            case 4: buildMiscTab(); break;
        }
    }

    private void buildAimbotTab() {
        addSection("MAIN AIMBOT & FOV");
        addToggle("aim_enable", "Enable Aimbot", false, this::updateFovVisuals);
        addToggle("fov_draw", "Draw FOV Circle", true, this::updateFovVisuals);
        addSlider("fov_radius", "FOV Radius", 40, 420, 160, " px", this::updateFovVisuals);
        addSlider("fov_thick", "FOV Thickness", 1, 8, 3, " px", this::updateFovVisuals);
        addSelector("fov_color", "FOV Color", FOV_COLOR_NAMES, 0, this::updateFovVisuals);
        addToggle("fov_rgb", "RGB Rainbow FOV", false, this::updateFovVisuals);
        addToggle("fov_fill", "Filled FOV Tint", false, this::updateFovVisuals);
        addToggle("fov_dot", "Center Aim Dot", true, this::updateFovVisuals);
        addToggle("fov_outline", "Double Ring Outline", false, this::updateFovVisuals);

        addSection("TARGETING & PRECISION");
        addToggle("aim_silent", "Silent Aim (pSilent)", false, null);
        addToggle("aim_autofire", "Auto-Fire", false, null);
        addToggle("aim_trigger", "Triggerbot", false, null);
        addSlider("aim_trig_delay", "Trigger Delay", 0, 200, 25, " ms", null);
        addSelector("aim_hitbox", "Target Hitbox",
                new String[]{"Head", "Neck", "Chest", "Nearest", "Auto"}, 0, null);
        addSlider("aim_smooth", "Aim Smoothing", 0, 20, 4, "", null);
        addSlider("aim_hitchance", "Hit Chance", 10, 100, 88, "%", null);
        addSlider("aim_mp", "Multi-Point Scale", 0, 100, 65, "%", null);

        addSection("BALLISTICS & CHECKS");
        addToggle("aim_rcs", "Recoil Control (RCS)", false, null);
        addSlider("aim_rcs_x", "RCS Pitch", 0, 100, 75, "%", null);
        addSlider("aim_rcs_y", "RCS Yaw", 0, 100, 85, "%", null);
        addToggle("aim_nospread", "No Spread", false, null);
        addToggle("aim_autowall", "Auto-Wall Penetration", false, null);
        addToggle("aim_predict", "Movement Prediction", false, null);
        addToggle("aim_vischeck", "Visibility Check", true, null);
        addToggle("aim_noflash_aim", "Ignore Flash / Smoke", false, null);
        addToggle("aim_autoscope", "Auto-Scope (AWP / Scout)", false, null);
        addSlider("aim_killdelay", "Kill Switch Delay", 0, 500, 120, " ms", null);

        addSection("SCREEN CALIBRATION");
        addSlider("fov_off_x", "Center Offset X", -60, 60, 0, " px", this::updateFovVisuals);
        addSlider("fov_off_y", "Center Offset Y", -60, 60, 0, " px", this::updateFovVisuals);
    }

    private void buildVisualsTab() {
        addSection("PLAYER ESP");
        addToggle("vis_enable", "Enable ESP (Master)", false, null);
        addToggle("vis_box2d", "2D Bounding Box", false, null);
        addToggle("vis_corner", "Corner Box", false, null);
        addToggle("vis_box3d", "3D Box ESP", false, null);
        addToggle("vis_skeleton", "Skeleton / Bone ESP", false, null);
        addToggle("vis_health", "Health Bar", false, null);
        addToggle("vis_armor", "Armor Bar", false, null);
        addToggle("vis_name", "Player Names", false, null);
        addToggle("vis_weapon", "Weapon & Ammo", false, null);
        addToggle("vis_dist", "Distance (m)", false, null);
        addToggle("vis_snap", "Snaplines", false, null);
        addToggle("vis_arrows", "Off-Screen Arrows", false, null);
        addToggle("vis_headdot", "Head Dot ESP", false, null);
        addToggle("vis_sound", "Sound Footstep Rings", false, null);

        addSection("CHAMS & MATERIALS");
        addToggle("vis_chams", "Enemy Chams", false, null);
        addToggle("vis_chams_xqz", "Visible Through Walls (XQZ)", false, null);
        addSelector("vis_chams_style", "Chams Shader",
                new String[]{"Glow", "Flat", "Wireframe", "Glass", "Metallic"}, 0, null);
        addToggle("vis_hand_chams", "Hand / Weapon Chams", false, null);

        addSection("WORLD & REMOVALS");
        addToggle("vis_nade", "Grenade Prediction", false, null);
        addToggle("vis_drops", "Dropped Weapons ESP", false, null);
        addToggle("vis_c4", "Bomb / C4 Timer", false, null);
        addToggle("vis_specs", "Spectator List", false, null);
        addToggle("vis_radar", "2D Mini-Radar Hack", false, null);
        addToggle("vis_night", "Night Mode", false, null);
        addToggle("vis_noflash", "Remove Flashbang", false, null);
        addToggle("vis_nosmoke", "Remove Smoke", false, null);
        addToggle("vis_tp", "Third Person Camera", false, null);
        addSlider("vis_tp_dist", "Third Person Dist", 60, 220, 110, "", null);
        addSlider("vis_cam_fov", "Override Camera FOV", 60, 130, 90, "°", null);
    }

    private void buildRageTab() {
        addSection("RAGEBOT & ANTI-AIM");
        addToggle("rage_enable", "Enable Ragebot", false, null);
        addToggle("rage_spin", "Spinbot 360°", false, null);
        addSlider("rage_spin_spd", "Spin Speed", 1, 50, 18, "", null);
        addSelector("rage_pitch", "Anti-Aim Pitch",
                new String[]{"Down", "Up", "Zero", "Fake Down", "Jitter"}, 0, null);
        addSelector("rage_yaw", "Anti-Aim Yaw",
                new String[]{"Backward", "Jitter", "Spin", "Random"}, 0, null);
        addToggle("rage_fakelag", "Fake Lag", false, null);
        addSlider("rage_fakelag_t", "Choke Ticks", 1, 16, 6, "", null);
        addToggle("rage_dt", "Double Tap (Instant 2x)", false, null);
        addToggle("rage_hs", "Hide Shots", false, null);

        addSection("WEAPON & MOVEMENT EXPLOITS");
        addToggle("rage_magic", "Magic Bullet", false, null);
        addToggle("rage_wallbang", "Wallbang All Surfaces", false, null);
        addToggle("rage_rapid", "Rapid Fire", false, null);
        addSlider("rage_firerate", "Fire Rate Boost", 1, 5, 2, "x", null);
        addToggle("rage_infammo", "Infinite Ammo", false, null);
        addToggle("rage_fastreload", "Instant Reload", false, null);
        addToggle("rage_norecoil", "100% No Recoil", false, null);
        addToggle("rage_bhop", "Auto BunnyHop", false, null);
        addToggle("rage_strafe", "Auto-Strafe", false, null);
        addToggle("rage_speed", "Speedhack", false, null);
        addSlider("rage_speed_val", "Speed Multiplier", 10, 30, 14, "", null);
        addToggle("rage_airstuck", "Air Stuck / Low Gravity", false, null);
    }

    private void buildSkinsTab() {
        addSection("INVENTORY CHANGER");
        addToggle("skin_enable", "Enable Skin Changer", false, null);
        addToggle("skin_knife_on", "Knife Changer", false, null);
        addSelector("skin_knife", "Knife Model",
                new String[]{"Karambit", "Butterfly", "M9 Bayonet", "Talon", "Skeleton", "Kukri"}, 0, null);
        addSelector("skin_knife_fin", "Knife Finish",
                new String[]{"Doppler Ruby", "Emerald", "Sapphire", "Fade", "Tiger Tooth", "Lore"}, 0, null);
        addToggle("skin_glove_on", "Glove Changer", false, null);
        addSelector("skin_glove", "Glove Model",
                new String[]{"Pandora's Box", "Vice", "Crimson Kimono", "Hedge Maze"}, 0, null);

        addSection("WEAPONS");
        addSelector("skin_ak", "AK-47",
                new String[]{"Wild Lotus", "Gold Arabesque", "Fire Serpent", "Vulcan", "X-Ray"}, 0, null);
        addSelector("skin_m4", "M4A1-S",
                new String[]{"Printstream", "Blue Phosphor", "Knight", "Hot Rod"}, 0, null);
        addSelector("skin_awp", "AWP",
                new String[]{"Dragon Lore", "Gungnir", "The Prince", "Fade", "Asiimov"}, 0, null);
        addSelector("skin_deagle", "Desert Eagle",
                new String[]{"Blaze", "Printstream", "Emerald", "Ocean Drive"}, 0, null);
        addToggle("skin_stattrak", "StatTrak™ Counter", false, null);
        addSlider("skin_wear", "Wear / Float (x0.01)", 0, 100, 1, "", null);
        addSlider("skin_seed", "Pattern Seed", 0, 999, 412, "", null);

        addActionBtn("APPLY SKINS TO CF 1.5", accent(), () ->
                Toast.makeText(this, "Inventory synced with CounterFlame 1.5", Toast.LENGTH_SHORT).show());
    }

    private void buildMiscTab() {
        addSection("OVERLAY & MENU");
        addToggle("misc_watermark", "Show Watermark HUD", false, this::updateWatermarkVisuals);
        addSelector("misc_accent", "Menu Accent Color", ACCENT_NAMES, 0, () -> {
            if (menuAccentLine != null) menuAccentLine.setBackgroundColor(accent());
            updateWatermarkVisuals();
            renderTabs();
            renderTabContent();
        });
        addSlider("misc_opacity", "Menu Opacity", 55, 100, 94, "%", this::applyMenuBackground);
        addSlider("misc_icon_size", "WS Icon Size", 40, 80, 56, " dp", this::resizeIcon);

        addSection("SECURITY & SYSTEM");
        addToggle("misc_antiban", "Anti-Ban Bypass v1.5", true, null);
        addToggle("misc_streamproof", "Memory Cloak", true, null);
        addToggle("misc_antikick", "Anti-Kick / Anti-Vote", false, null);
        addToggle("misc_fps", "Unlock 120 / 144 FPS", false, null);
        addToggle("misc_hit", "Custom Hitmarker Sound", false, null);
        addToggle("misc_spam", "Chat Spammer", false, null);
        addSelector("misc_clan", "Clan Tag",
                new String[]{"OFF", "WS.CLIENT", "CF.PRO", "DEV"}, 0, null);

        addSection("CONFIGS");
        addActionBtn("SAVE CONFIG (cf15_legit.cfg)", Color.parseColor("#1F2937"), () ->
                Toast.makeText(this, "Saved: cf15_legit.cfg", Toast.LENGTH_SHORT).show());
        addActionBtn("LOAD CONFIG (cf15_legit.cfg)", Color.parseColor("#1F2937"), () ->
                Toast.makeText(this, "Loaded: cf15_legit.cfg", Toast.LENGTH_SHORT).show());
        addActionBtn("PANIC UNLOAD (EXIT)", Color.parseColor("#991B1B"), this::stopSelf);
    }

    private void addSection(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(accent());
        tv.setTextSize(10);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(6);
        contentContainer.addView(tv, lp);
    }

    private void addToggle(String key, String label, boolean def, Runnable onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable rbg = new GradientDrawable();
        rbg.setColor(Color.parseColor("#161B26"));
        rbg.setCornerRadius(dp(7));
        row.setBackground(rbg);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        tv.setTextSize(12);
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout pill = new FrameLayout(this);
        View knob = new View(this);
        FrameLayout.LayoutParams knobLp = new FrameLayout.LayoutParams(dp(16), dp(16));
        knobLp.topMargin = dp(3);
        pill.addView(knob, knobLp);

        Runnable renderPill = () -> {
            boolean on = getBool(key, def);
            GradientDrawable pbg = new GradientDrawable();
            pbg.setCornerRadius(dp(11));
            pbg.setColor(on ? accent() : Color.parseColor("#2A3346"));
            pill.setBackground(pbg);

            GradientDrawable kbg = new GradientDrawable();
            kbg.setShape(GradientDrawable.OVAL);
            kbg.setColor(on ? Color.parseColor("#0B0D12") : Color.parseColor("#94A3B8"));
            knob.setBackground(kbg);

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) knob.getLayoutParams();
            lp.leftMargin = on ? dp(21) : dp(3);
            knob.setLayoutParams(lp);
        };
        renderPill.run();

        row.addView(pill, new LinearLayout.LayoutParams(dp(40), dp(22)));
        row.setOnClickListener(v -> {
            bools.put(key, !getBool(key, def));
            renderPill.run();
            if (onChange != null) onChange.run();
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(5);
        contentContainer.addView(row, rlp);
    }

    private void addSlider(String key, String label, int min, int max, int def,
                           String suffix, Runnable onChange) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(7), dp(10), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#161B26"));
        bg.setCornerRadius(dp(7));
        box.setBackground(bg);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#CBD5E1"));
        lbl.setTextSize(11);
        top.addView(lbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        int cur = getInt(key, def);
        TextView valTv = new TextView(this);
        valTv.setText(cur + suffix);
        valTv.setTextColor(accent());
        valTv.setTextSize(11);
        valTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.addView(valTv);
        box.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, cur - min)));
        sb.getProgressDrawable().setColorFilter(accent(), PorterDuff.Mode.SRC_IN);
        sb.getThumb().setColorFilter(accent(), PorterDuff.Mode.SRC_IN);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                ints.put(key, v);
                valTv.setText(v + suffix);
                if (onChange != null) onChange.run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(5);
        contentContainer.addView(box, blp);
    }

    private void addSelector(String key, String label, String[] options, int defIdx, Runnable onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#161B26"));
        bg.setCornerRadius(dp(7));
        row.setBackground(bg);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#CBD5E1"));
        lbl.setTextSize(12);
        row.addView(lbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView val = new TextView(this);
        val.setTextColor(accent());
        val.setTextSize(11);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        val.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable vbg = new GradientDrawable();
        vbg.setColor(Color.parseColor("#1E2638"));
        vbg.setCornerRadius(dp(5));
        val.setBackground(vbg);

        Runnable render = () -> {
            int idx = getChoice(key, defIdx) % options.length;
            val.setText("◂ " + options[idx] + " ▸");
        };
        render.run();
        row.addView(val);

        row.setOnClickListener(v -> {
            int next = (getChoice(key, defIdx) + 1) % options.length;
            choices.put(key, next);
            render.run();
            if (onChange != null) onChange.run();
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(5);
        contentContainer.addView(row, rlp);
    }

    private void addActionBtn(String text, int bgColor, Runnable onClick) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(bgColor == accent() ? Color.parseColor("#061016") : Color.WHITE);
        btn.setTextSize(11);
        btn.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(7));
        btn.setBackground(gd);
        btn.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        contentContainer.addView(btn, lp);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        if (iconView != null && iconParams != null) {
            iconParams.x = Math.max(0, Math.min(iconParams.x, dm.widthPixels - iconParams.width));
            iconParams.y = Math.max(0, Math.min(iconParams.y, dm.heightPixels - iconParams.height));
            wm.updateViewLayout(iconView, iconParams);
        }
        if (menuOpen) {
            closeMenu();
            openMenu();
        }
        if (fovView != null) fovView.invalidate();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(rgbTask);
        closeMenu();
        safeRemove(iconView);
        safeRemove(fovView);
        safeRemove(watermarkView);
    }

    private void safeRemove(View v) {
        if (v != null && wm != null) {
            try { wm.removeView(v); } catch (Exception ignored) {}
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // Custom crisp black circle with bold white "WS"
    private class WsIconView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        WsIconView(Context ctx) {
            super(ctx);
            bgPaint.setColor(Color.BLACK);
            bgPaint.setStyle(Paint.Style.FILL);

            borderPaint.setColor(Color.parseColor("#2A2F3A"));
            borderPaint.setStyle(Paint.Style.STROKE);

            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textPaint.setStyle(Paint.Style.FILL_AND_STROKE);
            textPaint.setStrokeJoin(Paint.Join.ROUND);
            textPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float size = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;
            float stroke = size * 0.03f;

            borderPaint.setStrokeWidth(stroke);
            canvas.drawCircle(cx, cy, size / 2f - stroke, bgPaint);
            canvas.drawCircle(cx, cy, size / 2f - stroke, borderPaint);

            textPaint.setTextSize(size * 0.43f);
            textPaint.setStrokeWidth(size * 0.035f);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText("WS", cx, baseline, textPaint);
        }
    }

    // Touch-through Aimbot FOV overlay
    private class FovOverlayView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FovOverlayView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStyle(Paint.Style.FILL);
            dotPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!isFovActive()) return;

            float cx = getWidth() / 2f + getInt("fov_off_x", 0);
            float cy = getHeight() / 2f + getInt("fov_off_y", 0);
            float radius = getInt("fov_radius", 160);
            float thick = getInt("fov_thick", 3);

            int color = getBool("fov_rgb", false)
                    ? Color.HSVToColor(new float[]{rgbHue, 1f, 1f})
                    : FOV_COLORS[getChoice("fov_color", 0) % FOV_COLORS.length];

            if (getBool("fov_fill", false)) {
                fillPaint.setColor(Color.argb(32, Color.red(color), Color.green(color), Color.blue(color)));
                canvas.drawCircle(cx, cy, radius, fillPaint);
            }

            if (getBool("fov_outline", false)) {
                outlinePaint.setColor(Color.argb(110, 0, 0, 0));
                outlinePaint.setStrokeWidth(thick + dp(2));
                canvas.drawCircle(cx, cy, radius, outlinePaint);
            }

            ringPaint.setColor(color);
            ringPaint.setStrokeWidth(thick);
            canvas.drawCircle(cx, cy, radius, ringPaint);

            if (getBool("fov_dot", true)) {
                dotPaint.setColor(color);
                canvas.drawCircle(cx, cy, Math.max(dp(2), thick), dotPaint);
            }
        }
    }
}
