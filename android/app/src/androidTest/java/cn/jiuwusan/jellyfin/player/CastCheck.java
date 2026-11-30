package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.ByteArrayOutputStream;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

/** Controlled fixtures: no real account, server or saved preference writes. */
final class CastCheck {
    private final Instrumentation test;
    CastCheck(Instrumentation test) { this.test = test; }
    private void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private void ui(Runnable action) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        test.runOnMainSync(() -> { try { action.run(); } catch (Throwable error) { failure.set(error); } });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
    private void centered(View view) {
        if (view instanceof TextView) {
            TextView label = (TextView)view;
            if (!"演职人员".contentEquals(label.getText())) check((label.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL, "Card text must be centered");
        }
        if (view instanceof ViewGroup) for (int i=0;i<((ViewGroup)view).getChildCount();i++) centered(((ViewGroup)view).getChildAt(i));
    }
    private void portraitChecks(Activity activity, LibraryUi style, CastMember member) throws Exception {
        AtomicInteger requests=new AtomicInteger();
        Bitmap bitmap=Bitmap.createBitmap(120,150,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.GREEN);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes);bitmap.recycle();
        byte[] png=bytes.toByteArray();
        JellyfinApi api=new JellyfinApi(new ConnectionSettings("http://fixture.invalid","127.0.0.1",9,"","","fixture","fixture",1920,4_000_000),"cast-check");
        java.lang.reflect.Field http=JellyfinApi.class.getDeclaredField("http");http.setAccessible(true);
        http.set(api,api.client().newBuilder().addInterceptor(chain -> {
            check(chain.request().url().encodedPath().endsWith("/Images/Primary"),"Unexpected person metadata request");
            check("420".equals(chain.request().url().queryParameter("maxWidth")),"Photo sizing");
            check(chain.request().url().queryParameter("tag")!=null,"Photo revision tag");
            check(chain.request().header("Authorization")!=null,"Photo must use authenticated client");
            requests.incrementAndGet();
            boolean missing=chain.request().url().encodedPath().contains("/missing/");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(missing?404:200).message("fixture")
                    .body(ResponseBody.create(missing?new byte[0]:png,MediaType.get("image/png"))).build();
        }).build());
        ImageView[] target={null};
        ui(() -> {
            style.useConnection(api);
            LinearLayout root=style.column();
            target[0]=new ImageView(activity);root.addView(target[0],new LinearLayout.LayoutParams(style.dp(112),style.dp(140)));
            activity.setContentView(root);style.bindPersonPicture(target[0],member);
        });
        boolean[] loaded={false};
        for(int i=0;i<100&&!loaded[0];i++){ui(() -> loaded[0]=target[0].getDrawable() instanceof BitmapDrawable);android.os.SystemClock.sleep(30);}
        check(loaded[0]&&requests.get()==1,"Photo did not load through shared client");
        ui(() -> style.bindPersonPicture(target[0],member));test.waitForIdleSync();
        check(requests.get()==1,"Rebinding the same photo missed the cache");
        CastMember revised=CastMember.parse(new JSONArray().put(new JSONObject().put("Id",member.id).put("Name",member.name).put("PrimaryImageTag","revised"))).get(0);
        ui(() -> style.bindPersonPicture(target[0],revised));
        for(int i=0;i<100&&requests.get()<2;i++)android.os.SystemClock.sleep(30);
        check(requests.get()==2,"Changed portrait tag did not invalidate cache");
        CastMember absent=CastMember.parse(new JSONArray().put(new JSONObject().put("Id","missing").put("Name","Missing").put("PrimaryImageTag","absent"))).get(0);
        ui(() -> style.bindPersonPicture(target[0],absent));
        for(int i=0;i<100&&requests.get()<3;i++)android.os.SystemClock.sleep(30);
        test.waitForIdleSync();
        ui(() -> check(target[0].getDrawable()==null,"404 photo retained a previous person's image"));
        ui(() -> style.releasePictures(target[0]));
    }
    void run() {
        Bundle result = new Bundle();
        Activity activity = null;
        LibraryUi[] style = {null};
        try {
            JSONArray source = new JSONArray().put(new JSONObject().put("Id","b").put("Name","乙演员").put("Type","Actor").put("Role","林远").put("PrimaryImageTag","tag-b"))
                    .put(JSONObject.NULL).put(new JSONObject().put("Name"," "))
                    .put(new JSONObject().put("Name","甲导演").put("Type","Director").put("Role","Director"))
                    .put(new JSONObject().put("Name","无角色演员").put("Type","GuestStar").put("Role",JSONObject.NULL))
                    .put(new JSONObject().put("Name","未知职务").put("Type","Unknown"));
            JSONObject itemJson = new JSONObject().put("Id","movie").put("Name","Fixture").put("Type","Movie").put("People",source);
            JellyfinApi.Item item = new JellyfinApi.Item(itemJson);
            List<CastMember> people = item.people;
            check(people.size()==4, "Invalid people must be skipped");
            check("乙演员".equals(people.get(0).name) && "甲导演".equals(people.get(1).name), "Server order must be retained");
            check("饰 林远".equals(people.get(0).credit()), "Actor role label");
            check("导演".equals(people.get(1).credit()), "Director label");
            check("特邀演员".equals(people.get(2).credit()), "Missing role fallback");
            check(people.get(3).credit().isEmpty(), "Unknown role must not be invented");
            check(people.get(0).hasPortrait() && !people.get(1).hasPortrait(), "Missing ID or tag should not request a photo");
            check(new JellyfinApi.Item(new JSONObject().put("Id","empty").put("Name","Empty")).people.isEmpty(), "Absent People");
            activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            final Activity screen=activity;
            for(boolean large:new boolean[]{false,true}) {
                ui(() -> {
                    if(style[0]!=null) style[0].close();
                    style[0]=new LibraryUi(screen,new Handler(Looper.getMainLooper())); style[0].setLargeUi(large);
                    try {
                        java.lang.reflect.Field page=MainActivity.class.getDeclaredField("page");page.setAccessible(true);page.setInt(screen,page.getInt(screen)+1);
                        LinearLayout section=CastSection.create(style[0],item);
                        check(section!=null,"Movie cast is missing");
                        screen.setContentView(section);
                        TextView heading=(TextView)section.getChildAt(0);
                        check((heading.getGravity() & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK)==Gravity.START,"Heading must align left");
                        check(CastSection.create(style[0],new JellyfinApi.Item(new JSONObject().put("Id","empty").put("Name","Empty").put("Type","Movie")))==null,"Empty cast must be hidden");
                        check(CastSection.create(style[0],new JellyfinApi.Item(new JSONObject(itemJson.toString()).put("Type","BoxSet")))==null,"Collection must not aggregate people");
                        check(CastSection.create(style[0],new JellyfinApi.Item(new JSONObject(itemJson.toString()).put("Type","Series")))!=null,"Series cast is missing");
                    } catch(Exception error) { throw new AssertionError(error); }
                });
                test.waitForIdleSync();
                ui(() -> {
                    ViewGroup root=(ViewGroup)screen.findViewById(android.R.id.content);
                    RecyclerView rail=(RecyclerView)((ViewGroup)root.getChildAt(0)).getChildAt(1);
                    check(rail.getAdapter().getItemCount()==4,"Cast adapter count");
                    check(rail.getChildCount()>0,"Cards did not render");
                    for(int i=0;i<rail.getChildCount();i++)centered(rail.getChildAt(i));
                    check(rail.getLayoutManager().canScrollHorizontally()&&!rail.getLayoutManager().canScrollVertically(),"Rail direction");
                });
            }
            portraitChecks(activity,style[0],people.get(0));
            result.putString("result","ALL_PASS: parsing/order/null fields/labels/no-photo/empty/collection/series/standard+elder/centered text/left heading/horizontal rail/authenticated photo/cache/tag invalidation/404/recycle");
            test.finish(Activity.RESULT_OK,result);
        } catch(Throwable error) { result.putString("failure",android.util.Log.getStackTraceString(error));test.finish(Activity.RESULT_CANCELED,result); }
        finally { if(style[0]!=null)ui(style[0]::close); }
    }
}
