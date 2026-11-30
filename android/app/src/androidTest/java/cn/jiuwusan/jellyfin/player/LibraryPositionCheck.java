package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.Bitmap;
import androidx.recyclerview.widget.GridLayoutManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.io.File;
import java.io.FileOutputStream;
import org.json.JSONObject;

/** Reproduces the placeholder-footer anchor race without a server or preference writes. */
final class LibraryPositionCheck {
    private final Instrumentation test;
    private Activity activity;
    private LibraryUi style;
    private RecycledMediaGrid grid;
    LibraryPositionCheck(Instrumentation test) { this.test=test; }
    private void check(boolean ok,String why) { if(!ok)throw new AssertionError(why); }
    private void ui(Runnable action) {
        AtomicReference<Throwable> failure=new AtomicReference<>();
        test.runOnMainSync(()->{try{action.run();}catch(Throwable error){failure.set(error);}});
        if(failure.get()!=null)throw new AssertionError(failure.get());
    }
    private void settle() { test.waitForIdleSync();SystemClock.sleep(160);test.waitForIdleSync(); }
    private RecycledMediaGrid create(boolean skeleton) {
        LinearLayout status=style.column(),footer=style.column();
        footer.setMinimumHeight(style.dp(64));
        if(skeleton)status.setMinimumHeight(style.dp(1000));
        return new RecycledMediaGrid(style,activity.getResources().getDisplayMetrics().widthPixels-style.dp(40),style.dp(20),null,status,footer,item->{});
    }
    private void top(String label) {
        GridLayoutManager layout=(GridLayoutManager)grid.getLayoutManager();
        check(layout.findFirstVisibleItemPosition()==0,label+": first item is "+layout.findFirstVisibleItemPosition());
        check(!grid.canScrollVertically(-1),label+": partial scroll offset remains");
    }
    private View label(View root,String name) {
        if(root instanceof TextView && name.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){View found=label(((ViewGroup)root).getChildAt(i),name);if(found!=null)return found;}
        return null;
    }
    private void click(String name) {
        ui(()->{View target=label(activity.findViewById(android.R.id.content),name);while(target!=null&&!target.isClickable())target=target.getParent() instanceof View?(View)target.getParent():null;check(target!=null,"Missing control "+name);target.performClick();});
    }
    private void realTop(String name) throws Exception {
        boolean[] ready={false};
        for(int i=0;i<200&&!ready[0];i++){
            ui(()->{grid=RecycledListDriver.find(activity.findViewById(android.R.id.content));ready[0]=grid!=null&&grid.getAdapter().getItemCount()>2;});
            if(!ready[0])SystemClock.sleep(50);
        }
        check(ready[0],"Real library did not load: "+name);settle();ui(()->top(name));
        Bitmap screenshot=test.getUiAutomation().takeScreenshot();
        if(screenshot!=null){try(FileOutputStream file=new FileOutputStream(new File(activity.getExternalFilesDir(null),"library-position-"+name+".png"))){screenshot.compress(Bitmap.CompressFormat.PNG,100,file);}finally{screenshot.recycle();}}
        Bundle evidence=new Bundle();evidence.putString("position",name+": first=0, canScrollUp=false");test.sendStatus(0,evidence);
    }
    /** Reads real libraries using the already saved subscription; no refresh or account writes. */
    void runReal() {
        Bundle result=new Bundle();
        try {
            activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            boolean[] ready={false};
            for(int i=0;i<240&&!ready[0];i++){ui(()->ready[0]=activity.findViewById(R.id.home_refresh)!=null);if(!ready[0])SystemClock.sleep(50);}
            check(ready[0],"Saved account did not open home");
            click("媒体库");SystemClock.sleep(2300);
            click("剧集");SystemClock.sleep(2300);realTop("series");
            click("电影");SystemClock.sleep(2300);realTop("movies");
            result.putString("result","ALL_PASS: real cold activity -> library -> series -> movies, 2300ms intervals, both first=0 and exact top");test.finish(Activity.RESULT_OK,result);
        }catch(Throwable error){result.putString("failure",android.util.Log.getStackTraceString(error));test.finish(Activity.RESULT_CANCELED,result);}
    }
    void run() {
        Bundle result=new Bundle();
        try {
            activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            List<JellyfinApi.Item> items=new ArrayList<>();
            for(int i=0;i<72;i++)items.add(new JellyfinApi.Item(new JSONObject().put("Id","position-"+i).put("Name","影片 "+i).put("Type","Movie")));
            ui(()->{
                try{java.lang.reflect.Field page=MainActivity.class.getDeclaredField("page");page.setAccessible(true);page.setInt(activity,page.getInt(activity)+1);}catch(Exception error){throw new AssertionError(error);}
                style=new LibraryUi(activity,new Handler(Looper.getMainLooper()));
            });
            for(boolean large:new boolean[]{false,true}) {
                for(boolean skeleton:new boolean[]{false,true}) {
                    ui(()->{style.setLargeUi(large);grid=create(skeleton);grid.display(Collections.emptyList(),false,false);activity.setContentView(grid);});
                    settle();
                    // The original footer anchor incorrectly takes this first load to the end.
                    ui(()->grid.display(items.subList(0,36),false,true));settle();
                    ui(()->top("First load large="+large+" skeleton="+skeleton));
                }
                ui(()->((GridLayoutManager)grid.getLayoutManager()).scrollToPositionWithOffset(12,-17));settle();
                RecycledMediaGrid.Anchor[] before={null};
                ui(()->{before[0]=grid.anchor();grid.display(items,false,true);});settle();
                ui(()->RecycledListDriver.same(grid,before[0]));
                // Returning from details and switching back to a cached tab use the same ID+offset.
                ui(()->{grid=create(false);grid.display(items,false,false);grid.restore(before[0]);activity.setContentView(grid);});settle();
                ui(()->RecycledListDriver.same(grid,before[0]));
                ui(()->grid.display(items.subList(0,36),false,false));settle();
                ui(()->top("Refresh large="+large));
            }
            result.putString("result","ALL_PASS: first load without/with skeleton / standard+elder / refresh exact top / pagination anchor / cached tab+detail return anchor");
            test.finish(Activity.RESULT_OK,result);
        } catch(Throwable error){result.putString("failure",android.util.Log.getStackTraceString(error));test.finish(Activity.RESULT_CANCELED,result);}
        finally {if(style!=null)ui(style::close);}
    }
}
