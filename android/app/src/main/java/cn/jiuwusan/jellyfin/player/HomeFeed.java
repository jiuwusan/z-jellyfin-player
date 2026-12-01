package cn.jiuwusan.jellyfin.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One complete home snapshot; failed queries never masquerade as empty history. */
final class HomeFeed {
    enum Section { RESUME, NEXT, LATEST }
    interface Source<T> {
        List<T> resume() throws Exception;
        List<T> next() throws Exception;
        default List<T> latest() throws Exception { return Collections.emptyList(); }
        default List<LatestGroup<T>> latestGroups() throws Exception {
            return Collections.singletonList(new LatestGroup<>("", "", latest()));
        }
    }
    static final class LatestGroup<T> {
        final String id, name;
        final List<T> items;
        LatestGroup(String id,String name,List<T> items) {
            this.id=id;this.name=name;this.items=Collections.unmodifiableList(new ArrayList<>(items));
        }
        String title(){return name.isEmpty()?"最近添加":"最近添加 · "+name;}
    }
    static boolean latestLibrary(String id,String type,java.util.Set<String> excluded) {
        return !id.isEmpty()&&!excluded.contains(id)&&!type.matches("playlists|livetv|boxsets|channels|folders|music|audiobooks|books|photos");
    }
    static final class Result<T> {
        final List<T> resumeItems, nextItems, latestItems;
        final List<LatestGroup<T>> latestGroups;
        final Section primary;
        // The primary elder feed is also useful to existing browse/return checks.
        final boolean resume;
        final List<T> items;
        Result(List<T> resumeItems,List<T> nextItems,List<T> latestItems) {
            this(resumeItems,nextItems,latestItems,latestItems.isEmpty()?Collections.emptyList():Collections.singletonList(new LatestGroup<>("","",latestItems)));
        }
        private Result(List<T> resumeItems,List<T> nextItems,List<T> latestItems,List<LatestGroup<T>> groups) {
            this.resumeItems=copy(resumeItems);this.nextItems=copy(nextItems);this.latestItems=copy(latestItems);
            latestGroups=Collections.unmodifiableList(new ArrayList<>(groups));
            primary=!this.resumeItems.isEmpty()?Section.RESUME:!this.nextItems.isEmpty()?Section.NEXT:Section.LATEST;
            resume=primary==Section.RESUME;items=list(primary);
        }
        List<T> list(Section section) {
            switch(section){case RESUME:return resumeItems;case NEXT:return nextItems;default:return latestItems;}
        }
        private static <T> List<T> copy(List<T> items){return Collections.unmodifiableList(new ArrayList<>(items));}
    }
    static <T> Result<T> grouped(List<T> resume,List<T> next,List<LatestGroup<T>> groups) {
        List<LatestGroup<T>> visible=new ArrayList<>();List<T> flat=new ArrayList<>();
        for(LatestGroup<T> group:groups)if(!group.items.isEmpty()){visible.add(group);flat.addAll(group.items);}
        return new Result<>(resume,next,flat,visible);
    }
    static <T> Result<T> load(Source<T> source) throws Exception {
        List<T> resume=source.resume(),next=source.next();
        return grouped(resume,next,source.latestGroups());
    }
}
