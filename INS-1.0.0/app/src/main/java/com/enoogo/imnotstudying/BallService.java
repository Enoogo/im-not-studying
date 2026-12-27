package com.enoogo.imnotstudying;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import androidx.core.content.ContextCompat;
import java.util.*;

public class BallService extends Service {
    private WindowManager wm; private BallView ball; private WindowManager.LayoutParams lp; private int ballSize; private float density;
    @Override public void onCreate(){super.onCreate();density=getResources().getDisplayMetrics().density;createChannel();startForeground(17,notification());if(!Settings.canDrawOverlays(this)){stopSelf();return;}showBall();}
    private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel("ins_ball","INS floating ball",NotificationManager.IMPORTANCE_LOW);c.setShowBadge(false);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
    private Notification notification(){boolean zh="zh".equals(AppPrefs.get(this).getString("language","system"));return new Notification.Builder(this,"ins_ball").setSmallIcon(R.drawable.ic_touch_app).setContentTitle("INS").setContentText(zh?"悬浮球正在运行":"Floating ball is active").setOngoing(true).setShowWhen(false).build();}
    private void showBall(){ballSize=Math.max(1,AppPrefs.get(this).getInt("size",64));ball=new BallView(this);lp=new WindowManager.LayoutParams(ballSize,ballSize,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.START;lp.x=clamp(AppPrefs.get(this).getInt("x",32),screenWidth()-ballSize);lp.y=clamp(AppPrefs.get(this).getInt("y",screenHeight()/2),screenHeight()-ballSize);wm=(WindowManager)getSystemService(WINDOW_SERVICE);wm.addView(ball,lp);ball.post(this::setCircleRegion);}
    private int screenWidth(){return getResources().getDisplayMetrics().widthPixels;}private int screenHeight(){return getResources().getDisplayMetrics().heightPixels;}private int clamp(int v,int max){return Math.max(0,Math.min(v,Math.max(0,max)));}
    private void setCircleRegion(){if(Build.VERSION.SDK_INT>=34&&ball.getRootSurfaceControl()!=null){Region r=new Region();Path p=new Path();p.addCircle(ballSize/2f,ballSize/2f,ballSize/2f,Path.Direction.CW);r.setPath(p,new Region(0,0,ballSize,ballSize));ball.getRootSurfaceControl().setTouchableRegion(r);}}
    private void launch(){String action=AppPrefs.get(this).getString("action",AppPrefs.ACTION_OPEN);if(AppPrefs.ACTION_PHOTO.equals(action)){if(Build.VERSION.SDK_INT<23||checkSelfPermission(android.Manifest.permission.CAMERA)==0)CameraCapture.take(this);return;}String pkg=AppPrefs.get(this).getString("target_package","");Intent i=pkg.isEmpty()?new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME):getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null){i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);startActivity(i);}}
    @Override public int onStartCommand(Intent i,int f,int id){return START_STICKY;}
    @Override public void onDestroy(){if(ball!=null){try{wm.removeView(ball);}catch(Exception ignored){}}super.onDestroy();}
    @Override public android.os.IBinder onBind(Intent i){return null;}
    private class BallView extends View{Paint paint=new Paint(3);float downX,downY;long downAt;float originX,originY;BallView(Context c){super(c);setLayerType(View.LAYER_TYPE_HARDWARE,null);paint.setColor(AppPrefs.isSystemColor(c)?getColor(android.R.color.system_accent1_600):AppPrefs.color(c));setAlpha(AppPrefs.get(c).getFloat("alpha",1));}
        protected void onDraw(Canvas c){super.onDraw(c);c.drawCircle(getWidth()/2f,getHeight()/2f,getWidth()/2f,paint);}
        public boolean onTouchEvent(android.view.MotionEvent e){float cx=getWidth()/2f,cy=getHeight()/2f;float dx=e.getX()-cx,dy=e.getY()-cy;if(dx*dx+dy*dy>(getWidth()/2f)*(getHeight()/2f))return false;switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:downX=e.getRawX();downY=e.getRawY();originX=lp.x;originY=lp.y;downAt=SystemClock.uptimeMillis();return true;case MotionEvent.ACTION_MOVE:lp.x=clamp((int)(originX+e.getRawX()-downX),screenWidth()-ballSize);lp.y=clamp((int)(originY+e.getRawY()-downY),screenHeight()-ballSize);wm.updateViewLayout(this,lp);return true;case MotionEvent.ACTION_UP:AppPrefs.get(BallService.this).edit().putInt("x",lp.x).putInt("y",lp.y).apply();if(Math.hypot(e.getRawX()-downX,e.getRawY()-downY)<dp(12)&&SystemClock.uptimeMillis()-downAt<500)launch();return true;}return true;}
    }
    private int dp(float v){return(int)(v*density+.5f);}
}
