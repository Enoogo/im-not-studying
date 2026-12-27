package com.enoogo.imnotstudying;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.*;

public class MainActivity extends AppCompatActivity {
    private android.content.SharedPreferences prefs;
    private LinearLayout root, cameraOptions;
    private TextView appSummary, sizeSummary, alphaSummary, colorPreview, permissionHint;
    private MaterialSwitch overlaySwitch;
    private AutoCompleteTextView actionMenu, languageMenu, facingMenu, qualityMenu;
    private TextInputEditText hexInput;
    private final ArrayList<AppEntry> apps = new ArrayList<>();
    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this, "Camera permission is required for photo actions.", Toast.LENGTH_LONG).show();
            });

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(localized(base));
    }
    private static Context localized(Context base) {
        String lang = base.getSharedPreferences(AppPrefs.PREFS, MODE_PRIVATE).getString("language", "system");
        if ("system".equals(lang)) return base;
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.setLocale("en".equals(lang) ? Locale.US : Locale.SIMPLIFIED_CHINESE);
        return base.createConfigurationContext(c);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = AppPrefs.get(this);
        buildUi();
    }

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + .5f); }
    private boolean chinese() { return "zh".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()); }
    private String tr(String en, String zh) { return chinese() ? zh : en; }
    private TextView text(String value, float sp) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(sp); t.setTextColor(com.google.android.material.color.MaterialColors.getColor(t, com.google.android.material.R.attr.colorOnSurface));
        t.setPadding(0, dp(4), 0, dp(4)); return t;
    }
    private ImageView icon(int res) {
        ImageView v = new ImageView(this); v.setImageResource(res);
        v.setColorFilter(com.google.android.material.color.MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnSurface));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24))); return v;
    }
    private MaterialCardView card() {
        MaterialCardView c = new MaterialCardView(this);
        c.setRadius(dp(20)); c.setCardElevation(0); c.setStrokeWidth(dp(1));
        c.setUseCompatPadding(false);
        c.setLayoutParams(new LinearLayout.LayoutParams(-1, -2) {{ setMargins(0, dp(8), 0, dp(8)); }});
        return c;
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(16), dp(20), dp(16)); return l;
    }
    private TextView heading(String s) {
        TextView t = text(s, 18); t.setTypeface(null, android.graphics.Typeface.BOLD); return t;
    }
    private void addTitle(LinearLayout box, String title, String subtitle, int iconRes) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icon(iconRes)); LinearLayout words = column(); words.setPadding(dp(12),0,0,0);
        words.addView(heading(title)); TextView sub=text(subtitle,14); sub.setAlpha(.72f); words.addView(sub);
        row.addView(words, new LinearLayout.LayoutParams(0,-2,1)); box.addView(row);
    }
    private ArrayAdapter<String> dropdown(String[] values) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, values);
        return a;
    }
    private AutoCompleteTextView menu(LinearLayout box, String label, String[] values) {
        TextInputLayout til = new TextInputLayout(this); til.setHint(label); til.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        AutoCompleteTextView v = new AutoCompleteTextView(this); v.setAdapter(dropdown(values)); v.setInputType(0); v.setPadding(dp(16),0,dp(12),0);
        til.addView(v, new LinearLayout.LayoutParams(-1, dp(56))); box.addView(til);
        v.setOnClickListener(x -> v.showDropDown()); return v;
    }
    private void buildUi() {
        ScrollView scroll = new ScrollView(this); root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), 0, dp(16), dp(24)); scroll.addView(root); setContentView(scroll);
        MaterialToolbar bar = new MaterialToolbar(this); bar.setTitle("INS"); bar.setSubtitle(tr("Instant shortcut","即时快捷操作")); bar.setNavigationIcon(R.drawable.ic_touch_app); root.addView(bar, new LinearLayout.LayoutParams(-1, dp(72)));
        MaterialCardView overlay = card(); LinearLayout ob=column(); addTitle(ob, tr("Floating ball","悬浮球"), tr("Fast, low-power global shortcut","快速、低功耗的全局快捷操作"), R.drawable.ic_touch_app);
        overlaySwitch = new MaterialSwitch(this); overlaySwitch.setText(tr("Show floating ball","显示悬浮球")); overlaySwitch.setChecked(prefs.getBoolean("enabled", false));
        overlaySwitch.setOnCheckedChangeListener((b, checked) -> toggleOverlay(checked)); ob.addView(overlaySwitch);
        permissionHint=text("",13); permissionHint.setAlpha(.72f); ob.addView(permissionHint); overlay.addView(ob); root.addView(overlay);

        MaterialCardView target=card(); LinearLayout tb=column(); addTitle(tb,tr("Target application","目标应用"),tr("Tap the ball to open the selected app","点击悬浮球打开选中的应用"),R.drawable.ic_apps);
        Button appButton=new Button(this); appButton.setAllCaps(false); appButton.setGravity(Gravity.CENTER_VERTICAL|Gravity.START); appButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_android,0, R.drawable.ic_chevron_right,0); appButton.setCompoundDrawablePadding(dp(12));
        appSummary=appButton; appButton.setText(tr("Choose an app","选择应用")); appButton.setOnClickListener(v -> chooseApp()); tb.addView(appButton); target.addView(tb); root.addView(target); refreshAppSummary();

        MaterialCardView behavior=card(); LinearLayout bb=column(); addTitle(bb,tr("Button behavior","按钮行为"),tr("Choose what happens when the ball is pressed","选择按下悬浮球时执行的操作"),R.drawable.ic_adjust);
        String[] actionValues={tr("Open selected app","打开选中的应用"),tr("Take a photo","拍照")};
        actionMenu=menu(bb,tr("Action","操作"),actionValues); actionMenu.setText(prefs.getString("action",AppPrefs.ACTION_OPEN).equals(AppPrefs.ACTION_PHOTO)?actionValues[1]:actionValues[0],false);
        actionMenu.setOnItemClickListener((p,v,pos,id) -> { prefs.edit().putString("action",pos==1?AppPrefs.ACTION_PHOTO:AppPrefs.ACTION_OPEN).apply(); cameraOptions.setVisibility(pos==1?View.VISIBLE:View.GONE); if(pos==1) ensureCameraPermission(); });
        cameraOptions=new LinearLayout(this); cameraOptions.setOrientation(LinearLayout.VERTICAL); cameraOptions.setPadding(0,dp(12),0,0);
        actionMenu.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){if(s.toString().equals(actionValues[1])){prefs.edit().putString("action",AppPrefs.ACTION_PHOTO).apply();cameraOptions.setVisibility(View.VISIBLE);}else if(s.toString().equals(actionValues[0])){prefs.edit().putString("action",AppPrefs.ACTION_OPEN).apply();cameraOptions.setVisibility(View.GONE);}}public void afterTextChanged(Editable e){}});
        facingMenu=menu(cameraOptions,tr("Camera","摄像头"),new String[]{tr("Rear camera","后摄"),tr("Front camera","前摄")}); facingMenu.setText(prefs.getBoolean("front_camera",false)?tr("Front camera","前摄"):tr("Rear camera","后摄"),false);
        facingMenu.setOnItemClickListener((p,v,pos,id)->prefs.edit().putBoolean("front_camera",pos==1).apply());
        qualityMenu=menu(cameraOptions,tr("Photo quality","照片画质"),new String[]{tr("Maximum original size","最大原图尺寸"),tr("High","高"),tr("Standard","标准")}); qualityMenu.setText(prefs.getString("quality","max").equals("standard")?tr("Standard","标准"):prefs.getString("quality","max").equals("high")?tr("High","高"):tr("Maximum original size","最大原图尺寸"),false);
        qualityMenu.setOnItemClickListener((p,v,pos,id)->prefs.edit().putString("quality",pos==0?"max":pos==1?"high":"standard").apply());
        bb.addView(cameraOptions); behavior.addView(bb); root.addView(behavior); cameraOptions.setVisibility(AppPrefs.ACTION_PHOTO.equals(prefs.getString("action",AppPrefs.ACTION_OPEN))?View.VISIBLE:View.GONE);

        MaterialCardView appearance=card(); LinearLayout ab=column(); addTitle(ab,tr("Appearance","外观"),tr("Size, transparency and color","大小、透明度和颜色"),R.drawable.ic_palette);
        sizeSummary=text("",14); ab.addView(sizeSummary); Slider size=new Slider(this, null, com.google.android.material.R.attr.sliderStyle); size.setValueFrom(1); size.setValueTo(1000); size.setStepSize(1); size.setValue(prefs.getInt("size",64)); size.addOnChangeListener((s,val,from)->{prefs.edit().putInt("size",(int)val).apply(); sizeSummary.setText(tr("Diameter  ","直径  ")+(int)val+" px");}); ab.addView(size); sizeSummary.setText(tr("Diameter  ","直径  ")+prefs.getInt("size",64)+" px");
        alphaSummary=text("",14); ab.addView(alphaSummary); Slider alpha=new Slider(this,null,com.google.android.material.R.attr.sliderStyle); alpha.setValueFrom(.1f);alpha.setValueTo(1);alpha.setStepSize(.01f);alpha.setValue(prefs.getFloat("alpha",1)); alpha.addOnChangeListener((s,val,from)->{prefs.edit().putFloat("alpha",val).apply();alphaSummary.setText(tr("Opacity  ","透明度  ")+Math.round(val*100)+"%");}); ab.addView(alpha);alphaSummary.setText(tr("Opacity  ","透明度  ")+Math.round(prefs.getFloat("alpha",1)*100)+"%");
        AutoCompleteTextView colorMenu=menu(ab,tr("Ball color","悬浮球颜色"),new String[]{tr("Follow system","跟随系统"),tr("Material purple","Material 紫"),tr("Material blue","Material 蓝"),tr("Material teal","Material 青"),tr("Custom HEX","自定义 HEX")}); String cm=prefs.getBoolean("color_system",true)?tr("Follow system","跟随系统"):prefs.getString("color_choice","Material purple");colorMenu.setText(cm,false); 
        colorMenu.setOnItemClickListener((p,v,pos,id)->{ if(pos==0){prefs.edit().putBoolean("color_system",true).apply();hexInput.setEnabled(false);colorPreview.setBackgroundColor(systemColor());}else{prefs.edit().putBoolean("color_system",false).putString("color_choice",colorMenu.getText().toString()).apply();hexInput.setEnabled(pos==4); if(pos<4){String[] colors={"#6750A4","#3F51B5","#008577"};prefs.edit().putString("color_hex",colors[pos-1]).apply();} colorPreview.setBackgroundColor(AppPrefs.color(this));}});
        hexInput=new TextInputEditText(this); TextInputLayout hexLayout=new TextInputLayout(this);hexLayout.setHint(tr("Hex color","十六进制颜色"));hexLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);hexInput.setText(prefs.getString("color_hex","#6750A4"));hexInput.setSingleLine();hexInput.setEnabled(!prefs.getBoolean("color_system",true));hexLayout.addView(hexInput,new LinearLayout.LayoutParams(-1,dp(56)));ab.addView(hexLayout);
        hexInput.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){try{Color.parseColor(s.toString());prefs.edit().putString("color_hex",s.toString()).putBoolean("color_system",false).apply();colorPreview.setBackgroundColor(Color.parseColor(s.toString()));}catch(Exception ignored){}}public void afterTextChanged(Editable e){}});
        colorPreview=new TextView(this);colorPreview.setText("  "+tr("Current color","当前颜色")+"  ");colorPreview.setTextColor(Color.WHITE);colorPreview.setGravity(Gravity.CENTER_VERTICAL);colorPreview.setBackgroundColor(AppPrefs.isSystemColor(this)?systemColor():AppPrefs.color(this));ab.addView(colorPreview,new LinearLayout.LayoutParams(-1,dp(40))); appearance.addView(ab);root.addView(appearance);

        MaterialCardView language=card();LinearLayout lb=column();addTitle(lb,tr("Language","语言"),tr("Follow your device or choose a language","跟随设备或选择语言"),R.drawable.ic_info);
        languageMenu=menu(lb,tr("Interface language","界面语言"),new String[]{tr("Follow system","跟随系统"),"English","中文"});String lv=prefs.getString("language","system");languageMenu.setText("en".equals(lv)?"English":"zh".equals(lv)?"中文":tr("Follow system","跟随系统"),false);languageMenu.setOnItemClickListener((p,v,pos,id)->{prefs.edit().putString("language",pos==1?"en":pos==2?"zh":"system").apply();recreate();});language.addView(lb);root.addView(language);
        refreshPermission(); 
    }
    private int systemColor(){return getResources().getColor(android.R.color.system_accent1_600,getTheme());}
    private void refreshPermission(){permissionHint.setText(Settings.canDrawOverlays(this)?"":tr("Allow “display over other apps” to show the ball.","允许“显示在其他应用上层”以显示悬浮球。"));}
    private void toggleOverlay(boolean enabled){prefs.edit().putBoolean("enabled",enabled).apply();if(enabled){if(!Settings.canDrawOverlays(this)){overlaySwitch.setChecked(false);startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName())));return;}ContextCompat.startForegroundService(this,new Intent(this,BallService.class));}else stopService(new Intent(this,BallService.class));refreshPermission();}
    private void ensureCameraPermission(){if(Build.VERSION.SDK_INT>=23&&checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)cameraPermission.launch(Manifest.permission.CAMERA);}
    private void refreshAppSummary(){String p=prefs.getString("target_package","");appSummary.setText(p.isEmpty()?tr("No app selected","未选择应用"):prefs.getString("target_label",p));}
    private void chooseApp(){apps.clear();PackageManager pm=getPackageManager();Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);for(android.content.pm.ResolveInfo r:pm.queryIntentActivities(i,PackageManager.ResolveInfoFlags.of(0))){if(r.activityInfo.packageName.equals(getPackageName()))continue;apps.add(new AppEntry(r.activityInfo.loadLabel(pm).toString(),r.activityInfo.packageName));}apps.sort(Comparator.comparing(a->a.label.toLowerCase(Locale.ROOT)));String[] names=new String[apps.size()+1];names[0]=tr("Home screen","桌面");for(int n=0;n<apps.size();n++)names[n+1]=apps.get(n).label;new AlertDialog.Builder(this).setTitle(tr("Target application","目标应用")).setSingleChoiceItems(names, selectedIndex(),(d,w)->{if(w==0)prefs.edit().remove("target_package").remove("target_label").apply();else{AppEntry a=apps.get(w-1);prefs.edit().putString("target_package",a.pkg).putString("target_label",a.label).apply();}refreshAppSummary();d.dismiss();}).setNegativeButton(tr("Cancel","取消"),null).show();}
    private int selectedIndex(){String p=prefs.getString("target_package","");if(p.isEmpty())return 0;for(int i=0;i<apps.size();i++)if(apps.get(i).pkg.equals(p))return i+1;return 0;}
    static class AppEntry{String label,pkg;AppEntry(String l,String p){label=l;pkg=p;}}
}
