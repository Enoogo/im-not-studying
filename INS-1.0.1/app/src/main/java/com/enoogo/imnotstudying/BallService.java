package com.enoogo.imnotstudying;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.widget.Toast;

public final class BallService extends Service
    implements SharedPreferences.OnSharedPreferenceChangeListener {
  private static final String STOP = "stop";
  private static final String CHANNEL = "ins_ball";
  private WindowManager windows;
  private WindowManager.LayoutParams layout;
  private Ball ball;
  private SharedPreferences prefs;
  private int travelX, travelY;
  private boolean cameraMode;
  private CameraCapture shot;
  private Intent launchIntent;

  // The activity and service share a main thread. Slider previews never write to disk.
  private static BallService active;

  static void preview(int diameter, float opacity) {
    if (active != null) active.updateWindow(diameter, opacity);
  }

  @Override
  public void onCreate() {
    super.onCreate();
    prefs = AppPrefs.get(this);
    windows = getSystemService(WindowManager.class);
    prefs.registerOnSharedPreferenceChangeListener(this);
  }

  @android.annotation.SuppressLint("RtlHardcoded") // Positions use physical screen coordinates.
  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if ((intent != null && STOP.equals(intent.getAction()))
        || !Settings.canDrawOverlays(this)
        || !prefs.getBoolean("enabled", false)) {
      prefs.edit().putBoolean("enabled", false).apply();
      stopSelf();
      return START_NOT_STICKY;
    }
    try {
      promote();
      if (ball == null) {
        layout =
            new WindowManager.LayoutParams(
                1,
                1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        layout.gravity = Gravity.TOP | Gravity.LEFT;
        layout.setTitle("INS");
        layout.setFitInsetsTypes(
            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        layout.setFitInsetsIgnoringVisibility(true);
        ball = new Ball();
        refresh();
        windows.addView(ball, layout);
        active = this;
      }
      cacheTarget();
    } catch (RuntimeException e) {
      Log.e("INS", "Could not display overlay", e);
      message(R.string.overlay_error);
      prefs.edit().putBoolean("enabled", false).apply();
      stopSelf();
      return START_NOT_STICKY;
    }
    return START_STICKY;
  }

  // Request camera service privileges from the visible settings activity, never from a background
  // tap.
  private void promote() {
    Context c = AppPrefs.localized(this);
    NotificationChannel channel =
        new NotificationChannel(
            CHANNEL, c.getString(R.string.ball), NotificationManager.IMPORTANCE_LOW);
    channel.setShowBadge(false);
    getSystemService(NotificationManager.class).createNotificationChannel(channel);
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            0,
            new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, BallService.class).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE);
    boolean photo = AppPrefs.photo(this) && AppPrefs.permitted(this);
    Notification.Builder n =
        new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_touch_app)
            .setContentTitle("INS")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentText(c.getString(photo ? R.string.photo_active : R.string.active))
            .addAction(
                new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(
                            this, R.drawable.ic_stop_circle),
                        c.getString(R.string.stop),
                        stop)
                    .build());
    int special = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
    try {
      startForeground(
          17, n.build(), special | (photo ? ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA : 0));
      cameraMode = photo;
    } catch (SecurityException denied) {
      if (!photo) throw denied;
      Log.w("INS", "Camera foreground access unavailable", denied);
      cameraMode = false;
      startForeground(17, n.setContentText(c.getString(R.string.camera_retry)).build(), special);
    }
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences p, String key) {
    if (ball == null || key == null) return;
    switch (key) {
      case "target_package" -> cacheTarget();
      case "size", "alpha", "color_hex", "color_system", "position_x", "position_y" -> refresh();
    }
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    if (ball != null) refresh();
  }

  private void refresh() {
    updateWindow(prefs.getInt("size", 64), prefs.getFloat("alpha", 1));
  }

  private static int clamp(int x, int max) {
    return Math.max(0, Math.min(max, x));
  }

  private void updateWindow(int diameter, float opacity) {
    WindowMetrics metrics = windows.getCurrentWindowMetrics();
    Rect bounds = metrics.getBounds();
    Insets insets =
        metrics
            .getWindowInsets()
            .getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
    int width = bounds.width() - insets.left - insets.right;
    int height = bounds.height() - insets.top - insets.bottom;
    int size = Math.max(1, Math.min(Math.min(1000, diameter), Math.min(width, height)));
    travelX = width - size;
    travelY = height - size;
    layout.width = layout.height = size;
    // Migrate 1.0.0's top-left pixel coordinates, then store position relative to available travel.
    if (prefs.contains("x") || prefs.contains("y")) {
      SharedPreferences.Editor editor = prefs.edit();
      if (prefs.contains("x") && !prefs.contains("position_x"))
        editor.putFloat(
            "position_x", clamp(prefs.getInt("x", 32), travelX) / (float) Math.max(1, travelX));
      if (prefs.contains("y") && !prefs.contains("position_y"))
        editor.putFloat(
            "position_y",
            clamp(prefs.getInt("y", travelY / 2), travelY) / (float) Math.max(1, travelY));
      editor.remove("x").remove("y").apply();
    }
    layout.x = clamp(Math.round(travelX * prefs.getFloat("position_x", .04f)), travelX);
    layout.y = clamp(Math.round(travelY * prefs.getFloat("position_y", .5f)), travelY);
    layout.alpha = Math.max(.01f, Math.min(1, opacity));
    ball.paint.setColor(AppPrefs.color(this));
    ball.invalidate();
    if (ball.isAttachedToWindow()) windows.updateViewLayout(ball, layout);
  }

  private void cacheTarget() {
    String pkg = prefs.getString("target_package", "");
    launchIntent = pkg.isEmpty() ? null : getPackageManager().getLaunchIntentForPackage(pkg);
  }

  private void performAction() {
    if (AppPrefs.photo(this)) {
      if (!cameraMode || !AppPrefs.permitted(this)) {
        message(R.string.camera_retry);
        return;
      }
      if (shot != null) return;
      int rotation = ball.getDisplay().getRotation();
      shot =
          new CameraCapture(
              this,
              prefs.getBoolean("front_camera", false),
              prefs.getString("quality", "max"),
              rotation,
              error -> {
                shot = null;
                if (error != 0 && active == this) message(error);
              });
      shot.start();
      return;
    }
    try {
      if (launchIntent == null && !prefs.getString("target_package", "").isEmpty()) cacheTarget();
      Intent target =
          launchIntent == null
              ? new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
              : new Intent(launchIntent);
      startActivity(
          target.addFlags(
              Intent.FLAG_ACTIVITY_NEW_TASK
                  | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                  | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    } catch (ActivityNotFoundException | SecurityException e) {
      cacheTarget();
      message(R.string.app_error);
    }
  }

  private void message(int id) {
    Toast.makeText(this, AppPrefs.localized(this).getString(id), Toast.LENGTH_LONG).show();
  }

  @Override
  public void onDestroy() {
    prefs.unregisterOnSharedPreferenceChangeListener(this);
    if (active == this) active = null;
    if (shot != null) shot.cancel();
    if (ball != null && ball.isAttachedToWindow()) windows.removeViewImmediate(ball);
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  private final class Ball extends View {
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    private float startX, startY;
    private int originX, originY;
    private boolean dragging, cancelled;

    Ball() {
      super(BallService.this);
      slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
      setClickable(true);
      setSoundEffectsEnabled(false);
      setContentDescription(AppPrefs.localized(getContext()).getString(R.string.ball));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      super.onSizeChanged(w, h, oldW, oldH);
      Region region = new Region(0, 0, w, h);
      if (w > 1) {
        Path path = new Path();
        path.addCircle(w / 2f, h / 2f, w / 2f, Path.Direction.CW);
        region.setPath(path, new Region(0, 0, w, h));
      }
      AttachedSurfaceControl root = getRootSurfaceControl();
      if (root != null) root.setTouchableRegion(region);
    }

    @Override
    protected void onDraw(Canvas canvas) {
      float radius = getWidth() / 2f;
      canvas.drawCircle(radius, radius, radius, paint);
    }

    @Override
    public boolean performClick() {
      super.performClick();
      performAction();
      return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN -> {
          // Hit-test once. Retain the gesture even if the finger outruns the moving window.
          float radius = getWidth() / 2f;
          if (getWidth() > 1 && Math.hypot(event.getX() - radius, event.getY() - radius) > radius)
            return false;
          startX = event.getRawX();
          startY = event.getRawY();
          originX = layout.x;
          originY = layout.y;
          dragging = false;
          cancelled = false;
        }
        case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
          cancelled = true;
          refresh();
        }
        case MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
          if (cancelled) return true;
          float dx = event.getRawX() - startX, dy = event.getRawY() - startY;
          dragging |= dx * dx + dy * dy > slop * slop;
          boolean up = event.getActionMasked() == MotionEvent.ACTION_UP;
          if (dragging) {
            layout.x = clamp(originX + Math.round(dx), travelX);
            layout.y = clamp(originY + Math.round(dy), travelY);
            windows.updateViewLayout(this, layout);
            if (up)
              prefs
                  .edit()
                  .putFloat("position_x", layout.x / (float) Math.max(1, travelX))
                  .putFloat("position_y", layout.y / (float) Math.max(1, travelY))
                  .apply();
          } else if (up) performClick();
        }
      }
      return true;
    }
  }
}
