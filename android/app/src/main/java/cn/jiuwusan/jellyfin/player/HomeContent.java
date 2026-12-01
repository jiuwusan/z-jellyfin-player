package cn.jiuwusan.jellyfin.player;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Both local display modes share data and actions; only section composition differs. */
final class HomeContent {
    interface LibraryAction { void open(String id); }
    static String title(HomeFeed.Section section){
        switch(section){case RESUME:return "继续观看";case NEXT:return "接下来";default:return "最近添加";}
    }
    static void render(LinearLayout target,LibraryUi style,HomeFeed.Result<JellyfinApi.Item> data,int width,
                       BrowseMemory memory,LibraryUi.ItemAction details,LibraryUi.ItemAction play,Runnable library){
        render(target,style,data,width,memory,details,play,library,id->library.run());
    }
    static void render(LinearLayout target,LibraryUi style,HomeFeed.Result<JellyfinApi.Item> data,int width,
                       BrowseMemory memory,LibraryUi.ItemAction details,LibraryUi.ItemAction play,Runnable library,LibraryAction openLibrary){
        target.removeAllViews();
        boolean shown=false;
        for(HomeFeed.Section section:HomeFeed.Section.values()){
            java.util.List<JellyfinApi.Item> items=data.list(section);
            if(items.isEmpty()||style.largeUi()&&section!=data.primary)continue;
            if(section==HomeFeed.Section.LATEST){
                for(HomeFeed.LatestGroup<JellyfinApi.Item> group:data.latestGroups){
                    addSection(target,style,group.title(),group.items,section,width,memory,details,play,shown,group.id,openLibrary);
                    shown=true;
                }
            }else addSection(target,style,title(section),items,section,width,memory,details,play,shown,"",openLibrary);
            shown=true;
        }
        if(!shown){
            LoadingUi.empty(target,style,"暂无可观看的影片","继续观看、接下来和最近添加均为空。");
            TextView button=style.label("前往媒体库",style.size(22,14),LibraryUi.ACCENT_LIGHT,true);
            button.setMinHeight(style.dp(56));style.scrollActionable(button,library);target.addView(button);
        }
    }
    private static void addSection(LinearLayout target,LibraryUi style,String title,java.util.List<JellyfinApi.Item> items,
                                   HomeFeed.Section section,int width,BrowseMemory memory,LibraryUi.ItemAction details,
                                   LibraryUi.ItemAction play,boolean shown,String libraryId,LibraryAction openLibrary){
        LinearLayout row=new LinearLayout(style.context());row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0,shown?style.dp(28):0,0,style.dp(16));
        TextView heading=style.label(title,style.size(26,22),LibraryUi.TEXT,true);
        row.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        if(!style.largeUi()&&!libraryId.isEmpty()){
            LinearLayout more=new LinearLayout(style.context());more.setGravity(android.view.Gravity.CENTER_VERTICAL);
            more.setPadding(style.dp(8),0,style.dp(12),0);
            TextView caption=style.label("更多",14,LibraryUi.MUTED,false);
            more.addView(caption);
            android.widget.ImageView arrow=new android.widget.ImageView(style.context());
            arrow.setImageResource(R.drawable.ic_chevron_right);arrow.setColorFilter(0xffadb0b6);
            LinearLayout.LayoutParams arrowBounds=new LinearLayout.LayoutParams(style.dp(16),style.dp(16));
            arrowBounds.setMarginStart(style.dp(1));more.addView(arrow,arrowBounds);
            more.setContentDescription("浏览"+title.replace("最近添加 · ","")+"媒体库");
            style.scrollActionable(more,()->openLibrary.open(libraryId));
            LinearLayout.LayoutParams moreBounds=new LinearLayout.LayoutParams(-2,style.dp(44));
            moreBounds.setMarginEnd(-style.dp(4));more.setMinimumWidth(style.dp(44));
            row.addView(more,moreBounds);
            // Extend the heading into its gutter instead of clipping the arrow outside the row.
            LinearLayout.LayoutParams rowBounds=new LinearLayout.LayoutParams(-1,-2);
            rowBounds.setMarginEnd(-Math.min(style.dp(20),target.getPaddingEnd()));
            row.setLayoutParams(rowBounds);target.setClipToPadding(false);
        }
        target.addView(row);
        if(style.largeUi()){
            LinearLayout stack=style.column();
            for(JellyfinApi.Item item:items){
                LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);
                if(stack.getChildCount()>0)bounds.topMargin=style.dp(20);
                stack.addView(style.feedCard(item,section,width,true,details,play),bounds);
            }
            target.addView(stack);
        }else {
            HomeRail rail=new HomeRail(style,items,section,width,memory,details,play,libraryId);
            rail.setContentDescription(title+"，横向滑动浏览");
            target.addView(rail,new LinearLayout.LayoutParams(-1,-2));
        }
    }
}
