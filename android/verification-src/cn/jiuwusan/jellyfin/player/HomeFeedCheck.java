package cn.jiuwusan.jellyfin.player;
import java.util.*;
public final class HomeFeedCheck {
    static final class Source implements HomeFeed.Source<String> {
        List<String> resume=Collections.emptyList(), next=Collections.emptyList(), latest=Collections.emptyList();
        String failure=""; int resumeCalls,nextCalls,latestCalls;
        public List<String> resume() throws Exception {resumeCalls++;if(failure.equals("resume"))throw new Exception(failure);return resume;}
        public List<String> next() throws Exception {nextCalls++;if(failure.equals("next"))throw new Exception(failure);return next;}
        public List<String> latest() throws Exception {latestCalls++;if(failure.equals("latest"))throw new Exception(failure);return latest;}
    }
    public static void main(String[] args) throws Exception {
        Source source=new Source(); source.next=Arrays.asList("next-episode");source.latest=Arrays.asList("movie");
        HomeFeed.Result<String> result=HomeFeed.load(source);
        check(!result.resume&&result.items.equals(source.next),"Empty resume must prefer Next Up over latest");
        source.resume=Arrays.asList("resumable");result=HomeFeed.load(source);
        check(result.resume&&result.items.equals(source.resume),"Resume must have first priority");
        check(source.nextCalls==2&&source.latestCalls==2,"Shared snapshot must fetch all sections for standard mode");
        source.resume=Collections.emptyList();source.next=Collections.emptyList();result=HomeFeed.load(source);
        check(!result.resume&&result.items.equals(source.latest),"Latest must be the third fallback");
        source.latest=Collections.emptyList();check(HomeFeed.load(source).items.isEmpty(),"Only all-empty is empty state");
        List<String> movies=new ArrayList<>(Arrays.asList("movie-a","movie-b"));
        List<HomeFeed.LatestGroup<String>> groups=new ArrayList<>();
        groups.add(new HomeFeed.LatestGroup<>("movies","家庭电影",movies));
        groups.add(new HomeFeed.LatestGroup<>("empty","空库",Collections.emptyList()));
        groups.add(new HomeFeed.LatestGroup<>("shows","电视剧",Arrays.asList("grouped-show","episode","episode")));
        HomeFeed.Result<String> grouped=HomeFeed.grouped(Collections.emptyList(),Collections.emptyList(),groups);
        movies.clear();groups.clear();
        check(grouped.latestGroups.size()==2,"Empty libraries must not occupy home space");
        check(grouped.latestGroups.get(0).name.equals("家庭电影"),"Library label/order changed");
        check(grouped.latestItems.equals(Arrays.asList("movie-a","movie-b","grouped-show","episode","episode")),"Server entries were merged/reordered or snapshot was mutable");
        check(grouped.primary==HomeFeed.Section.LATEST,"Grouped latest must remain the last elder fallback");
        try{grouped.latestGroups.clear();throw new AssertionError("Groups must be immutable");}catch(UnsupportedOperationException expected){}
        for(String kind:Arrays.asList("boxsets","playlists","livetv","channels","folders","music","audiobooks","books","photos"))
            check(!HomeFeed.latestLibrary("id",kind,Collections.emptySet()),"Unsupported library: "+kind);
        check(!HomeFeed.latestLibrary("excluded","movies",Collections.singleton("excluded")),"LatestItemsExcludes ignored");
        check(HomeFeed.latestLibrary("id","movies",Collections.emptySet())&&HomeFeed.latestLibrary("id","tvshows",Collections.emptySet())&&HomeFeed.latestLibrary("id","",Collections.emptySet()),"Video/custom libraries must be eligible");
        for(String section:Arrays.asList("resume","next","latest")){
            source.failure=section;
            try{HomeFeed.load(source);throw new AssertionError("Network failure must propagate: "+section);}
            catch(Exception expected){check(section.equals(expected.getMessage()),"Failure source changed");}
        }
        System.out.println("HomeFeedCheck passed: shared snapshot / resume-next-latest / all empty / each failure propagates");
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
