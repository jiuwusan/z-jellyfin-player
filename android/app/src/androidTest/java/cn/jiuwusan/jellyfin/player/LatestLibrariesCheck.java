package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;
import org.json.*;

/** Read-only requests with a local HTTP interceptor and controlled UI; never saves fixture settings. */
final class LatestLibrariesCheck {
    private final Instrumentation test;
    private Activity activity;private LibraryUi style;private LinearLayout body;
    private final BrowseMemory memory=new BrowseMemory(40);
    private int details,plays;private String selectedLibrary="";
    LatestLibrariesCheck(Instrumentation test){this.test=test;}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private void ui(Runnable work){AtomicReference<Throwable> error=new AtomicReference<>();test.runOnMainSync(()->{try{work.run();}catch(Throwable t){error.set(t);}});if(error.get()!=null)throw new AssertionError(error.get());}
    private void settle(){test.waitForIdleSync();SystemClock.sleep(300);test.waitForIdleSync();}
    private JSONObject item(String id,String kind)throws Exception{return new JSONObject().put("Id",id).put("Name","示例 "+id).put("Type",kind).put("ProductionYear",2026);}
    private JSONObject library(String id,String kind)throws Exception{return item(id,"CollectionFolder").put("CollectionType",kind);}
    private List<View> all(View v,Class<?> kind){List<View> result=new ArrayList<>();if(kind.isInstance(v))result.add(v);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)result.addAll(all(((ViewGroup)v).getChildAt(i),kind));return result;}
    private HomeRail rail(String id){for(View v:all(body,HomeRail.class))if(((HomeRail)v).libraryId.equals(id))return (HomeRail)v;throw new AssertionError("Missing rail "+id);}
    private boolean label(String text){for(View v:all(body,TextView.class))if(text.contentEquals(((TextView)v).getText()))return true;return false;}
    private void render(boolean elder,HomeFeed.Result<JellyfinApi.Item> data){style.releasePictures(body);style.setLargeUi(elder);HomeContent.render(body,style,data,style.dp(350),memory,i->details++,i->plays++,()->{},id->selectedLibrary=id);}
    private Object field(Object target,String name){return RecycledListDriver.field(target,name);}
    private void home(){try{java.lang.reflect.Method method=MainActivity.class.getDeclaredMethod("homePage");method.setAccessible(true);method.invoke(activity);}catch(Exception e){throw new AssertionError(e);}}
    private void shot(String name)throws Exception{
        android.graphics.Bitmap screenshot=test.getUiAutomation().takeScreenshot();check(screenshot!=null,"Screenshot unavailable");
        java.io.File folder=new java.io.File(activity.getExternalFilesDir(null),"latest-libraries");check(folder.isDirectory()||folder.mkdirs(),"Screenshot folder unavailable");
        try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(folder,name+".png"))){check(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream),"Screenshot failed");}finally{screenshot.recycle();}
    }
    void runReal(){Bundle out=new Bundle();LibraryUi[] actual={null};boolean[] original={false};BrowseMemory[] cache={null};int[] oldY={0};BrowseMemory.Anchor[] oldAnchor={null};
        try{
            activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            HomeFeed.Result<JellyfinApi.Item>[] snapshot=new HomeFeed.Result[1];
            for(int i=0;i<180&&snapshot[0]==null;i++){
                ui(()->{cache[0]=(BrowseMemory)field(activity,"browseMemory");if(cache[0]!=null)snapshot[0]=cache[0].get("home");});SystemClock.sleep(200);
            }
            check(snapshot[0]!=null&&!snapshot[0].latestGroups.isEmpty(),"Real home did not load latest libraries");
            int series=0,episodes=0;for(HomeFeed.LatestGroup<JellyfinApi.Item> group:snapshot[0].latestGroups){
                check(!group.id.isEmpty()&&!group.name.isEmpty()&&group.items.size()<=16,"Real grouped snapshot invalid");
                for(JellyfinApi.Item item:group.items){if(item.series)series++;if("Episode".equals(item.type))episodes++;}
            }
            ui(()->{
                actual[0]=(LibraryUi)field(activity,"libraryUi");original[0]=actual[0].largeUi();oldY[0]=cache[0].position("home");oldAnchor[0]=cache[0].anchor("home");
                actual[0].setLargeUi(false);cache[0].position("home",0);home();
            });settle();
            String first=snapshot[0].latestGroups.get(0).id;String heading=snapshot[0].latestGroups.get(0).title();
            ui(()->{
                View root=activity.findViewById(android.R.id.content);TextView title=null;
                for(View v:all(root,TextView.class))if(heading.contentEquals(((TextView)v).getText())){title=(TextView)v;break;}
                check(title!=null,"Real standard home did not show grouped title");
                ScrollView scroll=(ScrollView)field(activity,"rememberedScroll");android.graphics.Rect area=new android.graphics.Rect();title.getDrawingRect(area);scroll.offsetDescendantRectToMyCoords(title,area);scroll.scrollTo(0,area.top);
            });settle();shot("standard-real");
            ui(()->{
                View root=activity.findViewById(android.R.id.content);boolean clicked=false;
                for(View v:all(root,View.class))if(v.getContentDescription()!=null&&v.getContentDescription().toString().equals("浏览"+snapshot[0].latestGroups.get(0).name+"媒体库")){check(v.getHeight()>=actual[0].dp(44),"More action lost touch height");v.performClick();clicked=true;break;}
                check(clicked,"Real library arrow unavailable");
            });
            boolean[] selected={false};
            for(int i=0;i<150&&!selected[0];i++){
                ui(()->{Object catalog=field(activity,"savedCatalog");if(catalog!=null){Object location=field(catalog,"selected");if(location!=null)selected[0]=first.equals(((JellyfinApi.Item)field(location,"folder")).id)&&Boolean.TRUE.equals(field(location,"loaded"));}});SystemClock.sleep(200);
            }
            check(selected[0],"Real heading did not open matching library");
            ui(this::home);settle();
            out.putString("result","ALL_PASS: real home libraries="+snapshot[0].latestGroups.size()+" latest="+snapshot[0].latestItems.size()+" groupedSeries="+series+" episodes="+episodes+" / per-library headings / matching library arrow / home return; saved display mode unchanged");
        }catch(Throwable error){out.putString("failure",android.util.Log.getStackTraceString(error));}
        finally{
            if(actual[0]!=null)ui(()->{actual[0].setLargeUi(original[0]);if(oldAnchor[0]!=null)cache[0].position("home",oldY[0],oldAnchor[0].id,oldAnchor[0].large);else cache[0].position("home",oldY[0]);home();});
        }
        test.finish(out.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,out);
    }
    void run(){Bundle out=new Bundle();try{
        List<String> queries=new ArrayList<>();boolean[] fail={false};
        JellyfinApi api=new JellyfinApi(new ConnectionSettings("http://fixture.invalid","",0,"","","fixture","fixture",1920,4_000_000),"latest-check");
        java.lang.reflect.Field user=JellyfinApi.class.getDeclaredField("userId");user.setAccessible(true);user.set(api,"fixture-user");
        java.lang.reflect.Field http=JellyfinApi.class.getDeclaredField("http");http.setAccessible(true);
        http.set(api,api.client().newBuilder().addInterceptor(chain->{
            HttpUrl url=chain.request().url();String payload;int status=200;
            try{
                check("GET".equals(chain.request().method()),"Latest queried with a write method");
                if(url.encodedPath().equals("/Users/fixture-user"))payload=new JSONObject().put("Configuration",new JSONObject().put("LatestItemsExcludes",new JSONArray().put("excluded"))).toString();
                else if(url.encodedPath().equals("/UserViews")){
                    JSONArray views=new JSONArray().put(library("movies","movies")).put(library("excluded","movies")).put(library("shows","tvshows"));
                    for(String kind:Arrays.asList("boxsets","playlists","livetv","channels","folders","music","audiobooks","books","photos"))views.put(library(kind,kind));
                    views.put(library("empty",""));payload=new JSONObject().put("Items",views).toString();
                }else if(url.encodedPath().equals("/Items/Latest")){
                    String id=url.queryParameter("parentId");queries.add(id);
                    check("16".equals(url.queryParameter("limit"))&&"true".equals(url.queryParameter("groupItems")),"Per-library limit/grouping changed");
                    check("fixture-user".equals(url.queryParameter("userId")),"Latest lost account scope");
                    check(url.queryParameter("IncludeItemTypes")==null&&url.queryParameter("SortBy")==null&&url.queryParameter("isPlayed")==null,"Client overrode server filtering/order");
                    JSONArray rows=new JSONArray();
                    if(id.equals("movies"))for(int i=0;i<16;i++)rows.put(item("film-"+i,"Movie"));
                    if(id.equals("shows")){
                        rows.put(item("show-group","Series").put("ChildCount",6));
                        for(int i=1;i<=2;i++)rows.put(item("episode-"+i,"Episode").put("SeriesId","show-group").put("SeriesName","分组剧集").put("IndexNumber",i).put("ParentIndexNumber",1));
                        if(fail[0])status=500;
                    }
                    payload=rows.toString();
                }else if(url.encodedPath().equals("/Items/show-group"))payload=item("show-group","Series").toString();
                else throw new AssertionError("Unexpected fixture request path");
            }catch(Exception e){throw new java.io.IOException(e);}
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("fixture").body(ResponseBody.create(payload,MediaType.get("application/json"))).build();
        }).build());
        List<HomeFeed.LatestGroup<JellyfinApi.Item>> groups=api.latestGroups();
        check(queries.equals(Arrays.asList("movies","shows","empty")),"Hidden/unsupported libraries were queried or order changed");
        HomeFeed.Result<JellyfinApi.Item> data=HomeFeed.grouped(Collections.emptyList(),Collections.emptyList(),groups);
        check(data.latestGroups.size()==2&&data.latestItems.size()==19,"Server grouping/episodes were locally merged or empty library visible");
        check(data.latestGroups.get(1).items.get(0).childCount==6,"Server ChildCount was replaced");
        fail[0]=true;try{api.latestGroups();throw new AssertionError("Library failure masqueraded as empty data");}catch(java.io.IOException expected){}fail[0]=false;
        activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        ui(()->{
            try{java.lang.reflect.Field page=MainActivity.class.getDeclaredField("page");page.setAccessible(true);page.setInt(activity,page.getInt(activity)+1);}catch(Exception e){throw new AssertionError(e);}
            style=new LibraryUi(activity,new Handler(Looper.getMainLooper()));body=style.column();ScrollView scroll=new ScrollView(activity);scroll.addView(body);activity.setContentView(scroll);render(false,data);
        });settle();
        ui(()->{
            check(all(body,HomeRail.class).size()==2&&label("最近添加 · 示例 movies")&&label("最近添加 · 示例 shows"),"Per-library headings/rails missing");
            check(label("更多"),"Library action has no visible label");
            for(View v:all(body,View.class))if(v.getContentDescription()!=null){String description=v.getContentDescription().toString();check(!description.startsWith("播放 ")&&!description.startsWith("继续观看 "),"Latest has quick playback");if(description.equals("浏览示例 shows媒体库"))v.performClick();}
            check(selectedLibrary.equals("shows"),"Library arrow selected wrong library");
            HomeRail movies=rail("movies");check(movies.getChildCount()<12,"Latest bound every poster");((LinearLayoutManager)movies.getLayoutManager()).scrollToPositionWithOffset(6,0);
        });settle();
        ui(()->{
            HomeRail.Position movies=memory.get("homeRail:LATEST:movies");check(movies!=null&&movies.id.equals("film-6"),"Movie rail anchor missing");
            HomeRail.Position shows=memory.get("homeRail:LATEST:shows");check(shows==null||shows.id.equals("show-group"),"Movie scroll affected TV rail");render(false,data);
        });settle();
        ui(()->{
            check(((LinearLayoutManager)rail("movies").getLayoutManager()).findFirstVisibleItemPosition()==6,"Independent rail position did not restore");
            JellyfinApi.Item grouped=data.latestGroups.get(1).items.get(0),episode=data.latestGroups.get(1).items.get(1);
            for(boolean elder:new boolean[]{false,true}){
                style.setLargeUi(elder);View card=style.feedCard(grouped,HomeFeed.Section.LATEST,style.dp(350),elder,i->details++,i->plays++);
                TextView badge=card.findViewWithTag("latest-count");check(badge!=null&&"6".contentEquals(badge.getText())&&badge.getCurrentTextColor()==Color.WHITE,"Count is missing, not numeric, or not white");
                FrameLayout.LayoutParams badgeBounds=(FrameLayout.LayoutParams)badge.getLayoutParams();check(badgeBounds.width==badgeBounds.height,"Count badge is not round");
                check((badgeBounds.gravity&(elder?Gravity.START:Gravity.END))==(elder?Gravity.START:Gravity.END),"Count badge on wrong side");
                if(elder){
                    TextView type=card.findViewWithTag("home-type");FrameLayout.LayoutParams bounds=(FrameLayout.LayoutParams)type.getLayoutParams();check((bounds.gravity&Gravity.END)==Gravity.END,"Elder type moved from top-right");
                    View episodeCard=style.feedCard(episode,HomeFeed.Section.LATEST,style.dp(350),true,i->details++,i->plays++);
                    TextView number=episodeCard.findViewWithTag("home-episode");check(((FrameLayout.LayoutParams)number.getLayoutParams()).bottomMargin==style.dp(12),"Latest episode label not lowered");
                    check(episodeCard.findViewWithTag("latest-count")==null,"Episode incorrectly shows a group count");
                }
                card.performClick();
            }
            check(details==2&&plays==0,"Latest card action changed");
            render(true,data);check(all(body,HomeRail.class).isEmpty()&&label("最近添加 · 示例 shows"),"Elder latest is not grouped vertical cards");
            render(true,HomeFeed.grouped(Arrays.asList(episode),Collections.emptyList(),groups));check(label("继续观看")&&!label("最近添加 · 示例 shows"),"Elder resume fallback changed");
            render(true,HomeFeed.grouped(Collections.emptyList(),Arrays.asList(episode),groups));check(label("接下来")&&!label("最近添加 · 示例 shows"),"Elder next fallback changed");
        });
        out.putString("result","ALL_PASS: latest per-library request/filter/order / server groups and duplicate episodes retained / failure propagation / independent rail restoration / bounded posters / white circular count / elder type and episode placement / fallback and actions");test.finish(Activity.RESULT_OK,out);
    }catch(Throwable error){out.putString("failure",android.util.Log.getStackTraceString(error));test.finish(Activity.RESULT_CANCELED,out);}}
}
