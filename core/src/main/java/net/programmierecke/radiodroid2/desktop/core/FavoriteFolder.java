package net.programmierecke.radiodroid2.desktop.core;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONObject;

/** A folder that groups favourites; nested through parentId like Android's StationFolder. */
public final class FavoriteFolder {
    public final String id;
    public String name;
    public String parentId;
    public int sortOrder;
    public long createdAt;

    public FavoriteFolder(String id, String name, String parentId, int sortOrder, long createdAt) {
        this.id = id == null ? "" : id;
        this.name = name == null ? "" : name.trim();
        this.parentId = parentId == null || parentId.isEmpty() ? null : parentId;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    @NotNull
    public JSONObject toJson() {
        return new JSONObject()
                .put("id", id)
                .put("name", name)
                .put("parentId", parentId == null ? JSONObject.NULL : parentId)
                .put("sortOrder", sortOrder)
                .put("createdAt", createdAt);
    }

    @Nullable
    public static FavoriteFolder fromJson(JSONObject o) {
        if (o == null) return null;
        String id = o.optString("id", "").trim();
        String name = o.optString("name", "").trim();
        if (id.isEmpty() || name.isEmpty()) return null;
        String parent = o.isNull("parentId") ? null : o.optString("parentId", null);
        return new FavoriteFolder(id, name, parent, o.optInt("sortOrder", 0),
                o.optLong("createdAt", 0L));
    }
}
