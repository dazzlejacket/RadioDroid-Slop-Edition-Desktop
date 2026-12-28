package net.programmierecke.radiodroid2.archives;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The breadth of the archive hub: stations, collections and genre entry points. */
class ArchiveDirectoryTest {

    @Test
    void theHubOffersTheWholePortedArchiveCatalog() {
        assertEquals(11, ArchiveDirectory.stations().size());
        assertEquals(4, ArchiveDirectory.collections().size());
        assertEquals(14, ArchiveDirectory.genres().size());
    }

    @Test
    void everyStationAndCollectionHasAUniqueRetrievableId() {
        List<ArchiveDirectory.Entry> all = new java.util.ArrayList<>(ArchiveDirectory.stations());
        all.addAll(ArchiveDirectory.collections());
        Set<String> ids = new HashSet<>();
        for (ArchiveDirectory.Entry entry : all) {
            assertTrue(ids.add(entry.id), "duplicate archive id: " + entry.id);
            assertNotNull(ArchiveDirectory.byId(entry.id));
        }
        assertEquals(all.size(), ids.size());
    }
}
