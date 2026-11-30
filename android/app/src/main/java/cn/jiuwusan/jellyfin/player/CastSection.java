package cn.jiuwusan.jellyfin.player;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

/** Informational cast rail; only visible portraits are bound by the shared artwork loader. */
final class CastSection {
    private CastSection() {}

    static LinearLayout create(LibraryUi style, JellyfinApi.Item item) {
        if ((!item.series && !"Movie".equals(item.type)) || item.people.isEmpty()) return null;
        LinearLayout section = style.column();
        section.setPadding(0, style.dp(style.size(36,30)), 0, 0);
        TextView heading = style.label("演职人员", style.size(24,18), LibraryUi.TEXT, true);
        heading.setGravity(Gravity.START);
        LinearLayout.LayoutParams titleBounds = new LinearLayout.LayoutParams(-1, -2);
        titleBounds.bottomMargin = style.dp(style.size(20,16));
        section.addView(heading, titleBounds);

        int width = style.dp(style.size(112,88));
        int portraitHeight = width * 5 / 4;
        TextView name = style.label("", style.size(20,14), LibraryUi.TEXT, true);
        TextView role = style.label("", style.size(17,12), LibraryUi.MUTED, false);
        int textHeight = (int)Math.ceil(name.getPaint().getFontSpacing())
                + (int)Math.ceil(role.getPaint().getFontSpacing());
        RecyclerView rail = new RecyclerView(style.context());
        rail.setLayoutManager(new LinearLayoutManager(style.context(), RecyclerView.HORIZONTAL, false));
        rail.setNestedScrollingEnabled(false);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rail.setItemAnimator(null);
        rail.setContentDescription("演职人员，可左右滑动");
        rail.setAdapter(new CastAdapter(style, item.people, width, portraitHeight));
        section.addView(rail, new LinearLayout.LayoutParams(-1,
                portraitHeight + textHeight + style.dp(style.size(28,19))));
        return section;
    }

    private static final class CastAdapter extends RecyclerView.Adapter<PersonHolder> {
        private final LibraryUi style;
        private final List<CastMember> people;
        private final int width, height;
        CastAdapter(LibraryUi style, List<CastMember> people, int width, int height) {
            this.style=style; this.people=people; this.width=width; this.height=height;
        }
        @Override public int getItemCount() { return people.size(); }
        @Override public PersonHolder onCreateViewHolder(ViewGroup parent, int type) {
            return new PersonHolder(style, width, height);
        }
        @Override public void onBindViewHolder(PersonHolder holder, int position) {
            CastMember member=people.get(position);
            holder.name.setText(member.name);
            holder.role.setText(member.credit());
            holder.itemView.setContentDescription(member.name + (member.credit().isEmpty() ? "" : "，" + member.credit()));
            RecyclerView.LayoutParams bounds=(RecyclerView.LayoutParams)holder.itemView.getLayoutParams();
            bounds.setMarginEnd(position == people.size()-1 ? 0 : style.dp(style.size(16,12)));
            holder.itemView.setLayoutParams(bounds);
            style.bindPersonPicture(holder.image,member);
        }
        @Override public void onViewRecycled(PersonHolder holder) { style.releasePictures(holder.image); }
    }

    private static final class PersonHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name, role;
        PersonHolder(LibraryUi style, int width, int height) {
            super(style.column());
            LinearLayout card=(LinearLayout)itemView;
            card.setLayoutParams(new RecyclerView.LayoutParams(width,-1));
            card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            FrameLayout portrait=new FrameLayout(style.context());
            portrait.setBackground(style.rounded(0xff25282c,LibraryUi.RADIUS_CONTROL));
            portrait.setClipToOutline(true);
            ImageView placeholder=new ImageView(style.context());
            placeholder.setImageResource(R.drawable.ic_person_placeholder);
            placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            portrait.addView(placeholder,new FrameLayout.LayoutParams(width/2,height*3/5,Gravity.CENTER));
            image=new ImageView(style.context());
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            portrait.addView(image,new FrameLayout.LayoutParams(-1,-1));
            card.addView(portrait,new LinearLayout.LayoutParams(-1,height));
            name=style.label("",style.size(20,14),LibraryUi.TEXT,true);
            role=style.label("",style.size(17,12),LibraryUi.MUTED,false);
            addLabel(card,name,style.dp(style.size(12,9)));
            addLabel(card,role,style.dp(style.size(4,2)));
        }
        private static void addLabel(LinearLayout card,TextView label,int topMargin) {
            label.setSingleLine();
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setIncludeFontPadding(false);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);
            bounds.topMargin=topMargin;
            card.addView(label,bounds);
        }
    }
}
