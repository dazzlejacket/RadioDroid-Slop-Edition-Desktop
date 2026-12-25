package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class FolderManagerTest {

    @Test
    void nestsRenamesMovesAndRejectsCycles() {
        List<FavoriteFolder> folders = new ArrayList<>();
        FavoriteFolder news = FolderManager.create(folders, "News", null);
        assertNotNull(news);
        FavoriteFolder jazz = FolderManager.create(folders, "Jazz", null);
        FavoriteFolder bop = FolderManager.create(folders, "Bebop", jazz.id);
        assertNotNull(bop);
        assertEquals("Jazz / Bebop", FolderManager.path(folders, bop.id));
        assertTrue(FolderManager.rename(folders, bop.id, "Hard Bop"));
        assertEquals("Jazz / Hard Bop", FolderManager.path(folders, bop.id));
        assertFalse(FolderManager.rename(folders, bop.id, "  "));

        // Moving a parent below its own child creates a cycle and is rejected.
        assertFalse(FolderManager.move(folders, jazz.id, bop.id));
        assertFalse(FolderManager.move(folders, jazz.id, jazz.id));
        assertTrue(FolderManager.move(folders, bop.id, news.id));
        assertEquals(news.id, FolderManager.find(folders, bop.id).parentId);

        Map<String, String> assignments = new LinkedHashMap<>();
        FolderManager.assign(assignments, "station-1", news.id);
        FolderManager.assign(assignments, "station-2", bop.id);
        assertTrue(FolderManager.isInBranch(folders, assignments.get("station-2"), news.id));
        assertFalse(FolderManager.isInBranch(folders, assignments.get("station-1"), "missing"));
        FolderManager.assign(assignments, "station-3", "");
        assertFalse(assignments.containsKey("station-3"));
    }

    @Test
    void deletingFolderMovesChildrenAndStationsToParent() {
        List<FavoriteFolder> folders = new ArrayList<>();
        FavoriteFolder parent = FolderManager.create(folders, "Parent", null);
        FavoriteFolder middle = FolderManager.create(folders, "Middle", parent.id);
        FavoriteFolder leaf = FolderManager.create(folders, "Leaf", middle.id);
        Map<String, String> assignments = new LinkedHashMap<>();
        FolderManager.assign(assignments, "a", middle.id);
        FolderManager.assign(assignments, "b", leaf.id);
        assertTrue(FolderManager.delete(folders, assignments, middle.id));
        assertNull(FolderManager.find(folders, middle.id));
        assertEquals(parent.id, FolderManager.find(folders, leaf.id).parentId);
        assertEquals(parent.id, assignments.get("a"));
        assertEquals(parent.id, assignments.get("b"));

        // Deleting a top-level folder moves its stations to the top level.
        assertTrue(FolderManager.delete(folders, assignments, parent.id));
        assertFalse(assignments.containsKey("a"));
        assertFalse(assignments.containsKey("b"));
        assertEquals(1, folders.size());
    }
    @Test
    void filedStationsAreNotDuplicatedAtTheRootAndOrphansStayVisible() {
        java.util.Set<String> folderIds = new java.util.HashSet<>();
        folderIds.add("music");

        assertTrue(FolderManager.showsAtRoot(folderIds, null));
        assertTrue(FolderManager.showsAtRoot(folderIds, ""));
        assertFalse(FolderManager.showsAtRoot(folderIds, "music"));
        assertTrue(FolderManager.showsAtRoot(folderIds, "missing"));
    }

}
