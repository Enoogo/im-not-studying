package com.enoogo.imnotstudying;

import android.Manifest;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.*;
import java.text.Collator;
import java.util.*;
import java.util.function.IntConsumer;

public final class MainActivity extends AppCompatActivity
    implements SharedPreferences.OnSharedPreferenceChangeListener {
  private SharedPreferences prefs;
  private MaterialSwitch toggle;
  private LinearLayout content, photoOptions;
  private MaterialButton target, allow, sizeLabel;
  private MaterialAutoCompleteTextView palette;
  private TextInputEditText hex;
  private TextInputLayout hexBox;
  private Slider size, opacity;
  private View swatch;
  private boolean updating;
  private int primary, secondary;
  private static final int[] COLORS = {0xff6750a4, 0xff3f51b5, 0xff008577};
  private final ActivityResultLauncher<Intent> overlayPermission =
      registerForActivityResult(
          new ActivityResultContracts.StartActivityForResult(),
          r -> {
            if (Settings.canDrawOverlays(this)) enable(true);
            else toast(R.string.overlay_error);
          });
  private final ActivityResultLauncher<String> cameraPermission =
      registerForActivityResult(
          new ActivityResultContracts.RequestPermission(),
          granted -> {
            showAction();
            syncService();
            if (!granted) toast(R.string.camera_retry);
          });

  @Override
  protected void attachBaseContext(Context base) {
    super.attachBaseContext(AppPrefs.localized(base));
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    DynamicColors.applyToActivityIfAvailable(this);
    prefs = AppPrefs.get(this);
    primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0xff6750a4);
    secondary =
        MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
    ScrollView scroll = new ScrollView(this);
    scroll.setOnApplyWindowInsetsListener(
        (v, i) -> {
          Insets bars =
              i.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.ime());
          v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
          return i;
        });
    content = column(16, 10);
    scroll.addView(content);
    scroll.setId(View.generateViewId());
    setContentView(scroll);
    LinearLayout title = row();
    title.setPadding(dp(10), dp(6), dp(10), dp(18));
    title.addView(icon(R.drawable.ic_touch_app));
    TextView brand = label("INS", 30);
    brand.setPadding(dp(12), 0, 0, 0);
    title.addView(brand);
    content.addView(title);

    LinearLayout top = card();
    toggle = new MaterialSwitch(this);
    toggle.setText(R.string.ball);
    toggle.setTextSize(21);
    toggle.setTypeface(Typeface.DEFAULT_BOLD);
    toggle.setMinHeight(dp(48));
    toggle.setOnClickListener(v -> enable(toggle.isChecked()));
    top.addView(toggle, match());
    top.addView(caption(R.string.drag));
    MaterialButton position = button(R.string.position, R.drawable.ic_adjust);
    position.setOnClickListener(v -> positionDialog());
    top.addView(position);

    LinearLayout actions = card();
    menu(
        actions,
        R.string.action,
        new int[] {R.string.open, R.string.photo},
        AppPrefs.photo(this) ? 1 : 0,
        i -> {
          prefs.edit().putString("action", i == 1 ? "photo" : "open").apply();
          showAction();
          syncService();
          if (i == 1 && !AppPrefs.permitted(this))
            cameraPermission.launch(Manifest.permission.CAMERA);
        });
    target = button(R.string.home, R.drawable.ic_home);
    target.setOnClickListener(v -> chooseApp());
    actions.addView(target, match());
    photoOptions = column(0, 0);
    menu(
        photoOptions,
        R.string.camera,
        new int[] {R.string.back, R.string.front},
        prefs.getBoolean("front_camera", false) ? 1 : 0,
        i -> prefs.edit().putBoolean("front_camera", i == 1).apply());
    List<String> qualities = List.of("max", "high", "standard");
    menu(
        photoOptions,
        R.string.quality,
        new int[] {R.string.maximum, R.string.high, R.string.standard},
        Math.max(0, qualities.indexOf(prefs.getString("quality", "max"))),
        i -> prefs.edit().putString("quality", qualities.get(i)).apply());
    photoOptions.addView(caption(R.string.save_path));
    allow = button(R.string.allow, R.drawable.ic_info);
    allow.setOnClickListener(
        v -> {
          if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
            cameraPermission.launch(Manifest.permission.CAMERA);
          else
            startActivity(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        });
    photoOptions.addView(allow);
    actions.addView(photoOptions);
    buildAppearance();
    LinearLayout options = card();
    List<String> langs = List.of("system", "en", "zh");
    menu(
        options,
        R.string.language,
        new int[] {R.string.system, R.string.english, R.string.chinese},
        Math.max(0, langs.indexOf(prefs.getString("language", "system"))),
        i -> {
          if (!langs.get(i).equals(prefs.getString("language", "system"))) {
            prefs.edit().putString("language", langs.get(i)).apply();
            recreate();
          }
        });
    TextView version = label("INS  ·  1.0.1", 12);
    version.setTextColor(secondary);
    version.setGravity(Gravity.CENTER);
    version.setPadding(0, dp(8), 0, dp(14));
    content.addView(version);
  }

  @Override
  protected void onResume() {
    super.onResume();
    prefs.registerOnSharedPreferenceChangeListener(this);
    if (!Settings.canDrawOverlays(this)) enable(false);
    toggle.setChecked(prefs.getBoolean("enabled", false));
    showAction();
    syncColor();
    syncService();
  }

  @Override
  protected void onPause() {
    prefs.unregisterOnSharedPreferenceChangeListener(this);
    super.onPause();
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences p, String key) {
    if ("enabled".equals(key)) toggle.setChecked(p.getBoolean("enabled", false));
  }

  private void enable(boolean on) {
    if (on && !Settings.canDrawOverlays(this)) {
      toggle.setChecked(false);
      overlayPermission.launch(
          new Intent(
              Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
      return;
    }
    prefs.edit().putBoolean("enabled", on).apply();
    toggle.setChecked(on);
    if (!on) stopService(new Intent(this, BallService.class));
    else {
      syncService();
      if (AppPrefs.photo(this) && !AppPrefs.permitted(this))
        cameraPermission.launch(Manifest.permission.CAMERA);
    }
  }

  private void syncService() {
    if (prefs.getBoolean("enabled", false) && Settings.canDrawOverlays(this)) {
      try {
        startForegroundService(new Intent(this, BallService.class));
      } catch (IllegalStateException | SecurityException e) {
        enable(false);
        toast(R.string.overlay_error);
      }
    }
  }

  private void showAction() {
    boolean photo = AppPrefs.photo(this);
    photoOptions.setVisibility(photo ? View.VISIBLE : View.GONE);
    target.setVisibility(photo ? View.GONE : View.VISIBLE);
    allow.setVisibility(AppPrefs.permitted(this) ? View.GONE : View.VISIBLE);
    String pkg = prefs.getString("target_package", "");
    target.setIconResource(pkg.isEmpty() ? R.drawable.ic_home : R.drawable.ic_apps);
    target.setText(pkg.isEmpty() ? getString(R.string.home) : prefs.getString("target_label", pkg));
    target.setContentDescription(getString(R.string.target) + ", " + target.getText());
  }

  private void buildAppearance() {
    LinearLayout box = card();
    LinearLayout head = row();
    head.addView(icon(R.drawable.ic_palette));
    TextView name = label(getString(R.string.appearance), 20);
    name.setPadding(dp(10), 0, 0, 0);
    head.addView(name);
    box.addView(head);
    LinearLayout line = row();
    line.addView(label(getString(R.string.size), 16), new LinearLayout.LayoutParams(0, -2, 1));
    sizeLabel = button(R.string.size, 0);
    sizeLabel.setOnClickListener(v -> editSize());
    line.addView(sizeLabel);
    box.addView(line);
    size = slider(1, 1000, prefs.getInt("size", 64));
    sizeLabel.setText(getString(R.string.pixels, (int) size.getValue()));
    box.addView(size);
    LinearLayout alphaRow = row();
    alphaRow.addView(
        label(getString(R.string.opacity), 16), new LinearLayout.LayoutParams(0, -2, 1));
    opacity = slider(1, 100, Math.round(prefs.getFloat("alpha", 1) * 100));
    TextView percent = label((int) opacity.getValue() + "%", 16);
    percent.setTextColor(primary);
    alphaRow.addView(percent);
    box.addView(alphaRow);
    box.addView(opacity);
    for (Slider control : new Slider[] {size, opacity}) {
      control.addOnChangeListener(
          (s, val, fromUser) -> {
            sizeLabel.setText(getString(R.string.pixels, (int) size.getValue()));
            percent.setText(getString(R.string.percent, (int) opacity.getValue()));
            BallService.preview((int) size.getValue(), opacity.getValue() / 100);
            if (fromUser && !s.isPressed()) saveAppearance();
          });
      control.addOnSliderTouchListener(
          new Slider.OnSliderTouchListener() {
            public void onStartTrackingTouch(Slider slider) {}

            public void onStopTrackingTouch(Slider slider) {
              saveAppearance();
            }
          });
    }
    palette =
        menu(
            box,
            R.string.color,
            new int[] {
              R.string.system, R.string.purple, R.string.blue, R.string.teal, R.string.custom
            },
            0,
            i -> {
              if (i == 4) {
                hex.requestFocus();
                hex.selectAll();
                hex.getWindowInsetsController().show(WindowInsets.Type.ime());
                return;
              }
              SharedPreferences.Editor e = prefs.edit().putBoolean("color_system", i == 0);
              if (i > 0) e.putString("color_hex", AppPrefs.hex(COLORS[i - 1]));
              e.apply();
              syncColor();
            });
    LinearLayout colors = row();
    hexBox = new TextInputLayout(this);
    hexBox.setHint(R.string.hex);
    hex = new TextInputEditText(hexBox.getContext());
    hex.setSingleLine();
    hex.setSelectAllOnFocus(true);
    hex.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    hex.setImeOptions(EditorInfo.IME_ACTION_DONE);
    hexBox.addView(hex, match());
    colors.addView(hexBox, new LinearLayout.LayoutParams(0, -2, 1));
    swatch = new View(this);
    LinearLayout.LayoutParams sample = new LinearLayout.LayoutParams(dp(40), dp(40));
    sample.setMarginStart(dp(14));
    colors.addView(swatch, sample);
    box.addView(colors);
    hex.addTextChangedListener(
        new Changed() {
          public void afterTextChanged(Editable s) {
            if (updating) return;
            String value = s.toString().trim();
            if (!value.matches("#?[a-fA-F0-9]{6}")) {
              hexBox.setError(getString(R.string.invalid_hex));
              return;
            }
            hexBox.setError(null);
            int color = Color.parseColor(value.startsWith("#") ? value : "#" + value);
            prefs
                .edit()
                .putBoolean("color_system", false)
                .putString("color_hex", AppPrefs.hex(color))
                .apply();
            renderColor(color);
          }
        });
    hex.setOnFocusChangeListener(
        (v, focused) -> {
          if (!focused) syncColor();
        });
  }

  private void syncColor() {
    int color = AppPrefs.color(this);
    updating = true;
    hexBox.setError(null);
    hex.setText(AppPrefs.hex(color));
    updating = false;
    renderColor(color);
  }

  private void renderColor(int color) {
    int index = 4;
    for (int n = 0; n < COLORS.length; n++) if (COLORS[n] == color) index = n + 1;
    if (prefs.getBoolean("color_system", true)) index = 0;
    palette.setText(palette.getAdapter().getItem(index).toString(), false);
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(color);
    circle.setStroke(dp(1), secondary);
    swatch.setBackground(circle);
  }

  private void saveAppearance() {
    prefs
        .edit()
        .putInt("size", (int) size.getValue())
        .putFloat("alpha", opacity.getValue() / 100)
        .apply();
  }

  private void editSize() {
    LinearLayout box = column(24, 10);
    TextInputLayout field = new TextInputLayout(this);
    field.setHint("1 – 1000 px");
    TextInputEditText input = new TextInputEditText(field.getContext());
    input.setSingleLine();
    input.setInputType(InputType.TYPE_CLASS_NUMBER);
    input.setText(String.valueOf((int) size.getValue()));
    input.setSelectAllOnFocus(true);
    field.addView(input, match());
    box.addView(field);
    AlertDialog dialog =
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.size)
            .setView(box)
            .setPositiveButton(R.string.done, null)
            .setNegativeButton(R.string.cancel, null)
            .show();
    dialog
        .getButton(AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(
            v -> {
              String value = input.getText().toString();
              if (!value.matches("[0-9]{1,4}")
                  || Integer.parseInt(value) < 1
                  || Integer.parseInt(value) > 1000) {
                field.setError(getString(R.string.range));
                return;
              }
              size.setValue(Integer.parseInt(value));
              saveAppearance();
              dialog.dismiss();
            });
    input.requestFocus();
    dialog.getWindow().getInsetsController().show(WindowInsets.Type.ime());
  }

  private void positionDialog() {
    LinearLayout box = column(24, 12);
    box.addView(caption(R.string.drag));
    for (int i = 0; i < 2; i++) {
      String key = i == 0 ? "position_x" : "position_y";
      String axis = getString(i == 0 ? R.string.horizontal : R.string.vertical);
      int initial = Math.round(100 * prefs.getFloat(key, i == 0 ? .04f : .5f));
      TextView value = label(axis + "   " + initial + "%", 16);
      box.addView(value);
      Slider control = slider(0, 100, initial);
      control.addOnChangeListener(
          (s, v, user) -> {
            value.setText(getString(R.string.axis_value, axis, (int) v));
            if (user) prefs.edit().putFloat(key, v / 100).apply();
          });
      box.addView(control);
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.position)
        .setView(box)
        .setNeutralButton(
            R.string.reset,
            (d, i) -> prefs.edit().putFloat("position_x", .04f).putFloat("position_y", .5f).apply())
        .setPositiveButton(R.string.done, null)
        .show();
  }

  private void chooseApp() {
    LinearLayout box = column(18, 8);
    TextInputLayout search = new TextInputLayout(this);
    search.setHint(R.string.search);
    search.setStartIconDrawable(R.drawable.ic_search);
    TextInputEditText input = new TextInputEditText(search.getContext());
    input.setSingleLine();
    search.addView(input, match());
    box.addView(search);
    ListView list = new ListView(this);
    list.setDivider(null);
    TextView empty = caption(R.string.loading);
    box.addView(empty);
    box.addView(list, new LinearLayout.LayoutParams(-1, dp(360)));
    list.setEmptyView(empty);
    AlertDialog dialog =
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.target)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .show();
    PackageManager pm = getPackageManager();
    new Thread(
            () -> {
              Map<String, Entry> entries = new HashMap<>();
              for (String category :
                  new String[] {Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_INFO}) {
                Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
                for (ResolveInfo r :
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))) {
                  String pkg = r.activityInfo.packageName;
                  if (!r.activityInfo.exported || entries.containsKey(pkg)) continue;
                  entries.put(pkg, new Entry(r.loadLabel(pm).toString(), pkg));
                }
              }
              List<Entry> items = new ArrayList<>(entries.values());
              Collator collator =
                  Collator.getInstance(getResources().getConfiguration().getLocales().get(0));
              items.sort((a, b) -> collator.compare(a.label, b.label));
              items.add(0, new Entry(getString(R.string.home), ""));
              runOnUiThread(
                  () -> {
                    if (isDestroyed() || !dialog.isShowing()) return;
                    empty.setText(R.string.no_result);
                    ArrayAdapter<Entry> adapter =
                        new ArrayAdapter<>(this, android.R.layout.simple_list_item_1) {
                          @Override
                          public View getView(int pos, View convert, ViewGroup parent) {
                            Entry e = getItem(pos);
                            TextView t = (TextView) super.getView(pos, convert, parent);
                            t.setText(e.pkg.isEmpty() ? e.label : e.label + "\n" + e.pkg);
                            t.setTextSize(14);
                            t.setMinHeight(dp(58));
                            t.setPadding(dp(6), dp(8), dp(6), dp(8));
                            t.setTextColor(
                                e.pkg.equals(prefs.getString("target_package", ""))
                                    ? primary
                                    : secondary);
                            return t;
                          }
                        };
                    list.setAdapter(adapter);
                    list.setOnItemClickListener(
                        (p, v, pos, id) -> {
                          Entry e = adapter.getItem(pos);
                          prefs
                              .edit()
                              .putString("target_package", e.pkg)
                              .putString("target_label", e.label)
                              .apply();
                          showAction();
                          dialog.dismiss();
                        });
                    Changed filter =
                        new Changed() {
                          public void afterTextChanged(Editable s) {
                            String q = s.toString().trim().toLowerCase(Locale.ROOT);
                            adapter.setNotifyOnChange(false);
                            adapter.clear();
                            for (Entry e : items)
                              if ((e.label + " " + e.pkg).toLowerCase(Locale.ROOT).contains(q))
                                adapter.add(e);
                            adapter.notifyDataSetChanged();
                          }
                        };
                    input.addTextChangedListener(filter);
                    filter.afterTextChanged(input.getText());
                  });
            },
            "INS-apps")
        .start();
  }

  private record Entry(String label, String pkg) {}

  private abstract static class Changed implements TextWatcher {
    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {}
  }

  private MaterialAutoCompleteTextView menu(
      LinearLayout parent, int label, int[] options, int index, IntConsumer action) {
    TextInputLayout box =
        (TextInputLayout) getLayoutInflater().inflate(R.layout.menu, parent, false);
    box.setHint(label);
    MaterialAutoCompleteTextView menu = (MaterialAutoCompleteTextView) box.getEditText();
    String[] labels = Arrays.stream(options).mapToObj(this::getString).toArray(String[]::new);
    menu.setSimpleItems(labels);
    menu.setText(labels[index], false);
    menu.setOnItemClickListener((p, v, i, id) -> action.accept(i));
    parent.addView(box);
    return menu;
  }

  private Slider slider(int min, int max, int value) {
    Slider s = new Slider(this);
    s.setValueFrom(min);
    s.setValueTo(max);
    s.setStepSize(1);
    s.setTickVisible(false);
    s.setValue(Math.max(min, Math.min(value, max)));
    return s;
  }

  private int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private LinearLayout.LayoutParams match() {
    return new LinearLayout.LayoutParams(-1, -2);
  }

  private LinearLayout row() {
    LinearLayout r = new LinearLayout(this);
    r.setGravity(Gravity.CENTER_VERTICAL);
    return r;
  }

  private LinearLayout column(int x, int y) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setPadding(dp(x), dp(y), dp(x), dp(y));
    return c;
  }

  private LinearLayout card() {
    MaterialCardView card = new MaterialCardView(this);
    card.setCardElevation(0);
    card.setStrokeWidth(0);
    card.setRadius(dp(24));
    card.setCardBackgroundColor(
        MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceContainer));
    LinearLayout.LayoutParams lp = match();
    lp.bottomMargin = dp(12);
    content.addView(card, lp);
    LinearLayout box = column(20, 14);
    card.addView(box, new FrameLayout.LayoutParams(-1, -2));
    return box;
  }

  private TextView label(String text, int sp) {
    TextView t = new TextView(this);
    t.setText(text);
    t.setTextSize(sp);
    t.setTextColor(MaterialColors.getColor(t, com.google.android.material.R.attr.colorOnSurface));
    return t;
  }

  private TextView caption(int id) {
    TextView t = label(getString(id), 14);
    t.setTextColor(secondary);
    t.setPadding(0, dp(2), 0, dp(8));
    return t;
  }

  private MaterialButton button(int id, int icon) {
    MaterialButton b =
        new MaterialButton(
            this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
    b.setText(id);
    if (icon != 0) b.setIconResource(icon);
    b.setAllCaps(false);
    return b;
  }

  private ImageView icon(int id) {
    ImageView v = new ImageView(this);
    v.setImageResource(id);
    v.setColorFilter(primary);
    return v;
  }

  private void toast(int string) {
    Toast.makeText(this, string, Toast.LENGTH_LONG).show();
  }
}
