package cn.jiuwusan.jellyfin.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** One server-provided credit, in the same order as the item's People array. */
final class CastMember {
    final String id, name, type, role, imageTag;

    private CastMember(JSONObject person) {
        id = text(person, "Id");
        name = text(person, "Name");
        type = text(person, "Type");
        role = text(person, "Role");
        imageTag = text(person, "PrimaryImageTag");
    }

    private static String text(JSONObject json, String key) {
        return json.isNull(key) ? "" : json.optString(key, "").trim();
    }

    static List<CastMember> parse(JSONArray source) {
        if (source == null) return Collections.emptyList();
        List<CastMember> result = new ArrayList<>();
        for (int i = 0; i < source.length(); i++) {
            JSONObject json = source.optJSONObject(i);
            if (json == null) continue;
            CastMember member = new CastMember(json);
            if (!member.name.isEmpty()) result.add(member);
        }
        return Collections.unmodifiableList(result);
    }

    boolean hasPortrait() { return !id.isEmpty() && !imageTag.isEmpty(); }

    String credit() {
        if (("Actor".equalsIgnoreCase(type) || "GuestStar".equalsIgnoreCase(type)) && !role.isEmpty())
            return role.startsWith("饰 ") || role.startsWith("饰演") ? role : "饰 " + role;
        switch (type) {
            case "Actor": return "演员";
            case "GuestStar": return "特邀演员";
            case "Director": return "导演";
            case "Writer": return "编剧";
            case "Producer": return "制片人";
            case "ExecutiveProducer": return "监制";
            case "Composer": return "作曲";
            case "Lyricist": return "作词";
            case "Conductor": return "指挥";
            case "Cinematographer": return "摄影指导";
            case "Editor": return "剪辑";
            default: return !role.isEmpty() ? role : "Unknown".equalsIgnoreCase(type) ? "" : type;
        }
    }
}
