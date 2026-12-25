package net.programmierecke.radiodroid2.desktop.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Rules of the favourite folders, adapted from Android's FolderManager:
 * folders can nest, a folder can never move into itself or a descendant, and
 * deleting a folder moves its children and stations to the parent (nothing is
 * lost).
 */
public final class FolderManager {
    private FolderManager() {
    }

    public static FavoriteFolder create(List<FavoriteFolder> folders, String name,
                                        String parentId) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) return null;
        String parent = validParent(folders, parentId);
        int order = 0;
        for (FavoriteFolder f : folders) {
            if (equalsNullable(f.parentId, parent)) order = Math.max(order, f.sortOrder + 1);
        }
        FavoriteFolder folder = new FavoriteFolder(UUID.randomUUID().toString(), clean, parent,
                order, System.currentTimeMillis());
        folders.add(folder);
        return folder;
    }

    public static boolean rename(List<FavoriteFolder> folders, String id, String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) return false;
        for (FavoriteFolder f : folders) {
            if (f.id.equals(id)) {
                f.name = clean;
                return true;
            }
        }
        return false;
    }

    /** Moves a folder; returns false when that would create a cycle or parent is missing. */
    public static boolean move(List<FavoriteFolder> folders, String id, String newParentId) {
        if (id == null || id.equals(newParentId)) return false;
        FavoriteFolder folder = find(folders, id);
        if (folder == null) return false;
        if (newParentId != null && !newParentId.isEmpty()) {
            if (find(folders, newParentId) == null) return false;
            if (isDescendant(folders, newParentId, id)) return false;
        }
        folder.parentId = newParentId == null || newParentId.isEmpty() ? null : newParentId;
        int order = 0;
        for (FavoriteFolder f : folders) {
            if (!f.id.equals(id) && equalsNullable(f.parentId, folder.parentId)) {
                order = Math.max(order, f.sortOrder + 1);
            }
        }
        folder.sortOrder = order;
        return true;
    }

    /** Deletes a folder; child folders and stations move to its parent. */
    public static boolean delete(List<FavoriteFolder> folders, Map<String, String> assignments,
                                 String id) {
        FavoriteFolder folder = find(folders, id);
        if (folder == null) return false;
        String parent = folder.parentId;
        List<String> affectedKeys = new ArrayList<>();
        for (Map.Entry<String, String> e : assignments.entrySet()) {
            if (isThisOrDescendant(folders, e.getValue(), id)) affectedKeys.add(e.getKey());
        }
        for (FavoriteFolder child : folders) {
            if (id.equals(child.parentId)) {
                child.parentId = parent;
            }
        }
        for (String key : affectedKeys) {
            if (parent == null || parent.isEmpty()) assignments.remove(key);
            else assignments.put(key, parent);
        }
        folders.remove(folder);
        return true;
    }

    public static void assign(Map<String, String> assignments, String stationKey,
                              String folderId) {
        if (stationKey == null || stationKey.trim().isEmpty()) return;
        if (folderId == null || folderId.isEmpty()) assignments.remove(stationKey);
        else assignments.put(stationKey, folderId);
    }

    public static FavoriteFolder find(List<FavoriteFolder> folders, String id) {
        if (id == null) return null;
        for (FavoriteFolder f : folders) if (f.id.equals(id)) return f;
        return null;
    }

    public static List<FavoriteFolder> children(List<FavoriteFolder> folders, String parentId) {
        List<FavoriteFolder> result = new ArrayList<>();
        for (FavoriteFolder f : folders) {
            if (equalsNullable(f.parentId, parentId)) result.add(f);
        }
        result.sort((a, b) -> a.sortOrder != b.sortOrder
                ? Integer.compare(a.sortOrder, b.sortOrder) : a.name.compareToIgnoreCase(b.name));
        return result;
    }

    /** Full path of a folder ("Parent / Child"), for labels. */
    public static String path(List<FavoriteFolder> folders, String id) {
        List<String> parts = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        FavoriteFolder current = find(folders, id);
        while (current != null && seen.add(current.id)) {
            parts.add(0, current.name);
            current = find(folders, current.parentId);
        }
        return String.join(" / ", parts);
    }

    /**
     * True when a favourite with this assignment belongs to the root list.
     * A missing folder must never hide a station, so orphaned assignments are
     * treated as unfiled until the user moves them again.
     */
    public static boolean showsAtRoot(Set<String> existingFolderIds, String assignmentFolderId) {
        return assignmentFolderId == null || assignmentFolderId.isEmpty()
                || existingFolderIds == null || !existingFolderIds.contains(assignmentFolderId);
    }

    /** True when station folder assignment belongs to the folder branch. */
    public static boolean isInBranch(List<FavoriteFolder> folders, String assignmentFolderId,
                                     String branchFolderId) {
        if (branchFolderId == null || branchFolderId.isEmpty()) {
            return assignmentFolderId == null || assignmentFolderId.isEmpty();
        }
        if (assignmentFolderId == null || assignmentFolderId.isEmpty()) return false;
        return isThisOrDescendant(folders, assignmentFolderId, branchFolderId);
    }

    public static Map<String, String> copyAssignments(Map<String, String> source) {
        return source == null ? new LinkedHashMap<>() : new LinkedHashMap<>(source);
    }

    private static boolean isThisOrDescendant(List<FavoriteFolder> folders, String candidate,
                                             String ancestor) {
        if (candidate == null) return false;
        String current = candidate;
        Set<String> seen = new HashSet<>();
        while (current != null && seen.add(current)) {
            if (current.equals(ancestor)) return true;
            FavoriteFolder f = find(folders, current);
            current = f == null ? null : f.parentId;
        }
        return false;
    }

    private static boolean isDescendant(List<FavoriteFolder> folders, String candidate,
                                        String ancestor) {
        if (candidate == null || candidate.equals(ancestor)) return false;
        String current = candidate;
        Set<String> seen = new HashSet<>();
        while (current != null && seen.add(current)) {
            FavoriteFolder f = find(folders, current);
            if (f == null) return false;
            if (ancestor.equals(f.parentId)) return true;
            current = f.parentId;
        }
        return false;
    }

    private static String validParent(List<FavoriteFolder> folders, String parentId) {
        if (parentId == null || parentId.isEmpty()) return null;
        return find(folders, parentId) == null ? null : parentId;
    }

    private static boolean equalsNullable(String a, String b) {
        if (a == null || a.isEmpty()) return b == null || b.isEmpty();
        return b != null && a.equals(b);
    }
}
