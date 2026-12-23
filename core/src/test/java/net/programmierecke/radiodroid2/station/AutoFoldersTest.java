package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The folders that the favourites can be filed into by themselves. */
class AutoFoldersTest {

    private static AutoFolders.Favourite favourite(String uuid, String tags,
                                                   String country, String language) {
        return new AutoFolders.Favourite(uuid, tags, country, language);
    }

    @Test
    void aGenreFolderHoldsTheStationsOfThatGenre() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("a", "jazz, experimental", "United States", "english"));
        unfiled.add(favourite("b", "jazz", "France", "french"));
        unfiled.add(favourite("c", "rock", "United States", "english"));

        List<AutoFolders.Proposal> proposals = AutoFolders.plan(unfiled, AutoFolders.Axis.GENRE);

        assertEquals(2, proposals.size());
        assertEquals("jazz", proposals.get(0).name);
        assertEquals(List.of("a", "b"), proposals.get(0).uuids,
                "the stations keep the order of the screen");
        assertEquals("rock", proposals.get(1).name);
        assertEquals(List.of("c"), proposals.get(1).uuids);
    }

    @Test
    void aStationWithSeveralGenresLandsInItsFirstOne() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("a", "Rock, Jazz, Soul", "", ""));

        List<AutoFolders.Proposal> proposals = AutoFolders.plan(unfiled, AutoFolders.Axis.GENRE);

        assertEquals(1, proposals.size());
        assertEquals("Rock", proposals.get(0).name);
        assertEquals(List.of("a"), proposals.get(0).uuids);
    }

    @Test
    void theSameGenreWithDifferentSpellingsIsOneFolder() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("a", "Rock", "", ""));
        unfiled.add(favourite("b", "rock", "", ""));
        unfiled.add(favourite("c", "ROCK", "", ""));

        List<AutoFolders.Proposal> proposals = AutoFolders.plan(unfiled, AutoFolders.Axis.GENRE);

        assertEquals(1, proposals.size());
        assertEquals("Rock", proposals.get(0).name, "the first spelling names the folder");
        assertEquals(3, proposals.get(0).uuids.size());
    }

    @Test
    void aStationWithoutTheValueStaysUnfiled() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("a", "", "United States", ""));
        unfiled.add(favourite("b", "", "", ""));

        List<AutoFolders.Proposal> country = AutoFolders.plan(unfiled, AutoFolders.Axis.LOCATION);
        assertEquals(1, country.size());
        assertEquals("United States", country.get(0).name);
        assertEquals(List.of("a"), country.get(0).uuids,
                "a station without a country is never filed into an empty folder");

        List<AutoFolders.Proposal> language = AutoFolders.plan(unfiled, AutoFolders.Axis.LANGUAGE);
        assertTrue(language.isEmpty(), "no language, no folder");
    }

    @Test
    void locationAndLanguageAreTheSingleValueOfTheStation() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("a", "", "  Netherlands ", "Dutch"));
        unfiled.add(favourite("b", "", "Netherlands", "english"));

        List<AutoFolders.Proposal> location = AutoFolders.plan(unfiled, AutoFolders.Axis.LOCATION);
        assertEquals(1, location.size());
        assertEquals("Netherlands", location.get(0).name,
                "the value is trimmed, the first spelling names the folder");
        assertEquals(2, location.get(0).uuids.size());

        List<AutoFolders.Proposal> language = AutoFolders.plan(unfiled, AutoFolders.Axis.LANGUAGE);
        assertEquals(2, language.size());
        assertEquals("Dutch", language.get(0).name);
        assertEquals("english", language.get(1).name);
    }

    @Test
    void theProposalsComeBackSortedByName() {
        List<AutoFolders.Favourite> unfiled = new ArrayList<>();
        unfiled.add(favourite("z", "Rock", "", ""));
        unfiled.add(favourite("a", "Jazz", "", ""));
        unfiled.add(favourite("m", "Blues", "", ""));

        List<AutoFolders.Proposal> proposals = AutoFolders.plan(unfiled, AutoFolders.Axis.GENRE);

        assertEquals(List.of("Blues", "Jazz", "Rock"),
                proposals.stream().map(p -> p.name).toList());
    }

    @Test
    void noFavouritesMeansNoFolders() {
        assertTrue(AutoFolders.plan(new ArrayList<>(), AutoFolders.Axis.GENRE).isEmpty());
    }

    @Test
    void theFolderIdIsStableForTheSameName() {
        String id = AutoFolders.folderIdFor(AutoFolders.Axis.GENRE, "Rock & Roll");
        assertEquals(id, AutoFolders.folderIdFor(AutoFolders.Axis.GENRE, "Rock & Roll"),
                "a second run finds the folder again");
        assertNotEquals(id, AutoFolders.folderIdFor(AutoFolders.Axis.LOCATION, "Rock & Roll"),
                "the axis is part of the id");
        assertNotEquals(AutoFolders.folderIdFor(AutoFolders.Axis.GENRE, "Rock!"),
                AutoFolders.folderIdFor(AutoFolders.Axis.GENRE, "Rock?"),
                "two names that slug alike cannot share an id");
        assertTrue(AutoFolders.folderIdFor(AutoFolders.Axis.GENRE, "!!!").contains("folder"),
                "a name without letters still gets an id");
    }

    @Test
    void theNameKeyIgnoresCaseAndSurroundingSpaces() {
        assertEquals(AutoFolders.nameKey(" Rock "), AutoFolders.nameKey("rock"));
        assertEquals("rock & roll", AutoFolders.nameKey("Rock & Roll"));
    }
}
