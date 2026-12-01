package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;
import org.json.*;

/** List-response and recycling checks, with no account or service writes. */
final class SeriesCountCheck {
    private final Instrumentation test;
    private Activity activity;
    SeriesCountCheck(Instrumentation test){this.test=test;}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private void ui(Runnable work){AtomicReference<Throwable> failure=new AtomicReference<>();test.runOnMainSync(()->{try{work.run();}catch(Throwable error){failure.set(error);}});if(failure.get()!=null)throw new AssertionError(failure.get());}
    private JSONObject entry(String id,String type,Object count,boolean played)throws Exception{
        JSONObject user=new JSONObject().put("Played",played);if(count!=null)user.put("UnplayedItemCount",count);
        return new JSONObject().put("Id",id).put("Type",type).put("Name","示例剧集").put("ChildCount",2).put("UserData",user);
    }
    private Object field(Object target,String name){return RecycledListDriver.field(target,name);}
    private java.util.List<View> views(View root){java.util.List<View> result=new java.util.ArrayList<>();result.add(root);if(root instanceof android.view.ViewGroup)for(int i=0;i<((android.view.ViewGroup)root).getChildCount();i++)result.addAll(views(((android.view.ViewGroup)root).getChildAt(i)));return result;}
    private void home(){try{java.lang.reflect.Method method=MainActivity.class.getDeclaredMethod("homePage");method.setAccessible(true);method.invoke(activity);}catch(Exception error){throw new AssertionError(error);}}
    void runReal(){Bundle result=new Bundle();LibraryUi[] style={null};boolean[] original={false};Object[] previousCatalog={null},previousSelection={null};
        try{
            activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            JellyfinApi[] api={null};
            for(int i=0;i<180&&api[0]==null;i++){ui(()->{BrowseMemory memory=(BrowseMemory)field(activity,"browseMemory");if(memory!=null&&memory.get("home")!=null)api[0]=(JellyfinApi)field(activity,"api");});android.os.SystemClock.sleep(200);}
            check(api[0]!=null,"Existing subscription did not connect");
            JellyfinApi.Item library=null;for(JellyfinApi.Item item:api[0].libraries())if("tvshows".equals(item.collectionType)){library=item;break;}
            check(library!=null,"No visible series library");String libraryId=library.id;
            JellyfinApi.LibraryItemsPage response=api[0].libraryItems(library,true,0);int present=0,missing=0;
            for(JellyfinApi.Item item:response.items)if(item.series){if(item.unplayedItemCount>=0)present++;else missing++;}
            check(present>0,"Real server did not supply any UnplayedItemCount");
            ui(()->{
                style[0]=(LibraryUi)field(activity,"libraryUi");original[0]=style[0].largeUi();style[0].setLargeUi(false);
                previousCatalog[0]=field(activity,"savedCatalog");if(previousCatalog[0]!=null)previousSelection[0]=field(previousCatalog[0],"selected");
                try{java.lang.reflect.Method open=MainActivity.class.getDeclaredMethod("librariesPage",Class.forName(MainActivity.class.getName()+"$LibraryCatalog"),String.class);open.setAccessible(true);open.invoke(activity,previousCatalog[0],libraryId);}catch(Exception error){throw new AssertionError(error);}
            });
            boolean[] ready={false};
            for(int i=0;i<150&&!ready[0];i++){ui(()->{Object catalog=field(activity,"savedCatalog");if(catalog!=null){Object selected=field(catalog,"selected");ready[0]=selected!=null&&libraryId.equals(((JellyfinApi.Item)field(selected,"folder")).id)&&Boolean.TRUE.equals(field(selected,"loaded"))&&RecycledListDriver.find(activity.findViewById(android.R.id.content))!=null;}});android.os.SystemClock.sleep(200);}
            check(ready[0],"Real library did not load");test.waitForIdleSync();android.os.SystemClock.sleep(900);
            ui(()->{
                RecycledMediaGrid grid=RecycledListDriver.find(activity.findViewById(android.R.id.content));int checked=0;
                Object selected=field(field(activity,"savedCatalog"),"selected");java.util.List<JellyfinApi.Item> items=(java.util.List<JellyfinApi.Item>)field(selected,"items");
                for(View view:views(grid)){
                    Object id=view.getTag(R.id.browse_item_id);if(id==null)continue;JellyfinApi.Item item=null;for(JellyfinApi.Item candidate:items)if(candidate.id.equals(id)){item=candidate;break;}
                    if(item==null||!item.series)continue;View badge=view.findViewWithTag("poster-indicator");check(badge!=null,"Bound series has no badge view");
                    boolean visible=item.unplayedItemCount>0||item.unplayedItemCount==0&&item.played;
                    check((badge.getVisibility()==View.VISIBLE)==visible,"Real badge disagrees with server state");
                    if(item.unplayedItemCount>0){TextView number=badge.findViewWithTag("poster-count");check((item.unplayedItemCount>99?"99+":Integer.toString(item.unplayedItemCount)).contentEquals(number.getText()),"Real unread count changed");}
                    checked++;
                }
                check(checked>0,"No bound series cards to verify");
            });
            android.graphics.Bitmap bitmap=test.getUiAutomation().takeScreenshot();check(bitmap!=null,"Screenshot unavailable");
            java.io.File directory=new java.io.File(activity.getExternalFilesDir(null),"series-count");check(directory.isDirectory()||directory.mkdirs(),"Screenshot directory unavailable");
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(directory,"library-real.png"))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}
            result.putString("result","ALL_PASS: real series list unplayedFieldPresent="+present+" missing="+missing+" / visible card badges match list response / existing subscription and mode retained");
        }catch(Throwable error){result.putString("failure",android.util.Log.getStackTraceString(error));}
        finally{if(style[0]!=null)ui(()->{style[0].setLargeUi(original[0]);if(previousCatalog[0]!=null&&previousSelection[0]!=null)try{java.lang.reflect.Field selection=previousCatalog[0].getClass().getDeclaredField("selected");selection.setAccessible(true);selection.set(previousCatalog[0],previousSelection[0]);}catch(Exception error){throw new AssertionError(error);}home();});}
        test.finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
    void run(){Bundle result=new Bundle();try{
        JellyfinApi.Item partial=new JellyfinApi.Item(entry("partial","Series",12,false));
        JellyfinApi.Item done=new JellyfinApi.Item(entry("done","Series",0,true));
        JellyfinApi.Item missing=new JellyfinApi.Item(entry("missing","Series",null,true));
        JellyfinApi.Item nullValue=new JellyfinApi.Item(entry("null","Series",JSONObject.NULL,false));
        JellyfinApi.Item negative=new JellyfinApi.Item(entry("negative","Series",-1,false));
        JellyfinApi.Item large=new JellyfinApi.Item(entry("large","Series",100,false));
        JellyfinApi.Item movie=new JellyfinApi.Item(entry("movie","Movie",12,false));
        JellyfinApi.Item zero=new JellyfinApi.Item(entry("zero","Series",0,false));
        JellyfinApi.Item contradictory=new JellyfinApi.Item(entry("contradictory","Series",3,true));
        JSONObject collectionEntry=entry("collection","BoxSet",12,true).put("ChildCount",4);
        JellyfinApi.Item emptyCollection=new JellyfinApi.Item(entry("empty-collection","BoxSet",12,true).put("ChildCount",0));
        JSONObject unknownCollectionEntry=entry("unknown-collection","BoxSet",12,true);
        unknownCollectionEntry.remove("ChildCount");
        JellyfinApi.Item unknownCollection=new JellyfinApi.Item(unknownCollectionEntry);
        check(partial.unplayedItemCount==12&&done.unplayedItemCount==0&&missing.unplayedItemCount==-1&&nullValue.unplayedItemCount==-1&&negative.unplayedItemCount==-1,"Nullable unplayed count parsing changed");
        AtomicInteger requests=new AtomicInteger();
        JellyfinApi api=new JellyfinApi(new ConnectionSettings("http://fixture.invalid","",0,"","","fixture","fixture",1920,4_000_000),"series-count");
        java.lang.reflect.Field user=JellyfinApi.class.getDeclaredField("userId");user.setAccessible(true);user.set(api,"fixture-user");
        java.lang.reflect.Field http=JellyfinApi.class.getDeclaredField("http");http.setAccessible(true);
        String collectionResult=new JSONObject().put("Items",new JSONArray().put(collectionEntry)).put("TotalRecordCount",1).toString();
        http.set(api,api.client().newBuilder().addInterceptor(chain->{
            requests.incrementAndGet();HttpUrl url=chain.request().url();
            check(url.encodedPath().equals("/Items"),"Count added a detail/episode request");
            check("true".equals(url.queryParameter("EnableUserData")),"List did not request user data");
            boolean movies="movies".equals(url.queryParameter("ParentId"));
            check((movies?"Movie":"Series").equals(url.queryParameter("IncludeItemTypes")),"Library query types changed");
            if(movies)check("ItemCounts,ChildCount".equals(url.queryParameter("Fields")),"Movie list did not request collection counts");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body(ResponseBody.create(movies?collectionResult:"{\"Items\":[{\"Id\":\"show\",\"Name\":\"示例\",\"Type\":\"Series\",\"UserData\":{\"UnplayedItemCount\":12}}],\"TotalRecordCount\":1}",MediaType.get("application/json"))).build();
        }).build());
        JellyfinApi.Item library=new JellyfinApi.Item(new JSONObject().put("Id","library").put("Name","剧集").put("CollectionType","tvshows").put("Type","CollectionFolder"));
        check(api.libraryItems(library,true,0).items.get(0).unplayedItemCount==12&&requests.get()==1,"Count requires extra requests");
        JellyfinApi.Item movieLibrary=new JellyfinApi.Item(new JSONObject().put("Id","movies").put("Name","电影").put("CollectionType","movies").put("Type","CollectionFolder"));
        JellyfinApi.Item collection=api.libraryItems(movieLibrary,true,0).items.get(0);
        check(collection.collection&&collection.childCount==4&&requests.get()==2,"Collection count did not arrive in one movie list request");
        activity=test.startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(test.getTargetContext().getPackageName(),MainActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        ui(()->{
            try{java.lang.reflect.Field page=MainActivity.class.getDeclaredField("page");page.setAccessible(true);page.setInt(activity,page.getInt(activity)+1);}catch(Exception error){throw new AssertionError(error);}
            LibraryUi style=new LibraryUi(activity,new Handler(Looper.getMainLooper()));LinearLayout root=style.column();activity.setContentView(root);
            for(boolean elder:new boolean[]{false,true}){
                style.setLargeUi(elder);LibraryUi.PosterCard card=style.new PosterCard(style.dp(150));root.removeAllViews();root.addView(card.view);
                card.bind(partial,()->{});View badge=card.view.findViewWithTag("poster-indicator");
                check(badge!=null&&badge.getVisibility()==View.VISIBLE,"Library badge missing");
                TextView number=badge.findViewWithTag("poster-count");check("12".contentEquals(number.getText())&&number.getCurrentTextColor()==Color.WHITE,"Wrong count or color");
                check(badge.getLayoutParams().width==style.dp(elder?30:20),"Badge diameter not reduced");
                card.bind(large,()->{});check("99+".contentEquals(number.getText()),"Large count not bounded");
                card.bind(done,()->{});check(badge.getVisibility()==View.VISIBLE&&number.getVisibility()==View.GONE&&card.view.findViewWithTag("series-completed").getVisibility()==View.VISIBLE,"Fully watched series lacks vector tick");
                card.bind(movie,()->{});check(badge.getVisibility()==View.GONE,"Recycled movie retained series indicator");
                card.bind(missing,()->{});check(badge.getVisibility()==View.GONE,"Missing count treated as zero");
                card.bind(nullValue,()->{});check(badge.getVisibility()==View.GONE,"Null count not hidden");
                card.bind(negative,()->{});check(badge.getVisibility()==View.GONE,"Negative count not hidden");
                card.bind(zero,()->{});check(badge.getVisibility()==View.GONE,"Zero count alone marked watched");
                card.bind(contradictory,()->{});check("3".contentEquals(number.getText())&&number.getVisibility()==View.VISIBLE&&card.view.findViewWithTag("series-completed").getVisibility()==View.GONE,"Positive unread count must win over played flag");
                card.bind(collection,()->{});check(badge.getVisibility()==View.VISIBLE&&"4".contentEquals(number.getText())
                        &&"合集包含 4 项".contentEquals(badge.getContentDescription()),"Collection badge did not display direct members");
                card.bind(emptyCollection,()->{});check(badge.getVisibility()==View.VISIBLE&&"0".contentEquals(number.getText())
                        &&card.view.findViewWithTag("series-completed").getVisibility()==View.GONE,"Empty collection used a series completion mark");
                card.bind(unknownCollection,()->{});check(badge.getVisibility()==View.GONE,"Missing collection count retained a previous badge");
                card.bind(partial,()->{});card.unbind();check(badge.getVisibility()==View.GONE,"Unbound card retained badge");
                View latest=style.feedCard(large,HomeFeed.Section.LATEST,style.dp(200),elder,i->{},i->{});
                TextView group=latest.findViewWithTag("latest-count");check(group!=null&&"2".contentEquals(group.getText()),"Latest switched to unplayed count");
                check(group.getLayoutParams().width==style.dp(elder?30:20),"Latest circle size unchanged");
            }
        });
        result.putString("result","ALL_PASS: series unread and collection member counts / one request per list / 99+ / series completed tick / missing count hidden / recycled poster reset / latest retains group count");test.finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",android.util.Log.getStackTraceString(error));test.finish(Activity.RESULT_CANCELED,result);}}
}
