/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/station/AutoFolders.java — the folder
 * planner of the favourites. Upstream project:
 * https://github.com/morckx/RadioDroid (GPL-3.0). Desktop adaptation: no
 * Android dependency; the rules are shared word for word with the
 * Android build.
 */
package net.programmierecke.radiodroid2.station;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds folders for the favourites out of what the stations already say
 * about themselves: their genres, their country or their language.
 *
 * <p>The folders of the user are theirs: a station that the user has
 * filed by hand is never moved, and a station whose fact for the chosen
 * axis is empty stays where it is - an empty folder is never made. A
 * station with several genres lands in the folder of its first genre, in
 * the order the station lists them, so that the same station always lands
 * in the same folder. The proposals come back sorted by name, so two runs
 * over the same favourites propose the same folders in the same order.</p>
 *
 * <p>The planner is plain Java without any Android dependency, so both
 * the phone and the desktop run the same rules and the same tests.</p>
 */
public final class AutoFolders {

    private AutoFolders() {
    }

    /** The facts a folder can be built from. */
    public enum Axis {
        /** The tags of the station, one folder per genre. */
        GENRE,
        /** The country of the station, one folder per country. */
        LOCATION,
        /** The language of the station, one folder per language. */
        LANGUAGE
    }

    /** One favourite that is in no folder yet, with the facts of the station. */
    public static final class Favourite {
        /** The stable identifier of the station. */
        @NotNull
        public final String uuid;
        /** The genres of the station, comma separated. */
        @NotNull
        public final String tags;
        /** The country of the station. */
        @NotNull
        public final String country;
        /** The language of the station. */
        @NotNull
        public final String language;

        public Favourite(@NotNull String uuid, @NotNull String tags,
                         @NotNull String country, @NotNull String language) {
            this.uuid = uuid;
            this.tags = tags;
            this.country = country;
            this.language = language;
        }
    }

    /** One folder to create, and the stations that belong in it. */
    public static final class Proposal {
        /** The name of the folder, as the user reads it. */
        @NotNull
        public final String name;
        /** The stations that go into it, in the order of the input. */
        @NotNull
        public final List<String> uuids;

        Proposal(@NotNull String name, @NotNull List<String> uuids) {
            this.name = name;
            this.uuids = uuids;
        }
    }

    /**
     * Proposes the folders of one axis for the favourites that are in no
     * folder yet.
     *
     * @param unfiled the favourites without a folder, in the order of the
     *                screen; a favourite that already has a folder is not
     *                part of this list and is never moved
     * @param axis    what the folders are built from
     * @return one proposal per value, sorted by name
     */
    @NotNull
    public static List<Proposal> plan(@NotNull List<Favourite> unfiled, @NotNull Axis axis) {
        Map<String, Proposal> byName = new LinkedHashMap<>();
        for (Favourite favourite : unfiled) {
            List<String> values = valuesOf(favourite, axis);
            for (String value : values) {
                String name = value.trim();
                if (name.isEmpty()) {
                    continue;
                }
                String key = name.toLowerCase(Locale.US);
                Proposal existing = byName.get(key);
                if (existing == null) {
                    List<String> uuids = new ArrayList<>();
                    uuids.add(favourite.uuid);
                    byName.put(key, new Proposal(name, uuids));
                } else if (!contains(existing.uuids, favourite.uuid)) {
                    // The order of the input decides, so a station that
                    // is proposed twice keeps its first place.
                    existing.uuids.add(favourite.uuid);
                }
                // A station with several genres lands in the folder of
                // its first one; the later values are not added here.
                break;
            }
        }
        List<Proposal> proposals = new ArrayList<>(byName.values());
        // Collections.sort, not List.sort: minSdk 23 (List.sort is API 24).
        Collections.sort(proposals, (a, b) -> a.name.toLowerCase(Locale.US)
                .compareTo(b.name.toLowerCase(Locale.US)));
        return proposals;
    }

    /**
     * The id of the folder that an automatic run creates for a name.
     *
     * <p>The id carries the axis, the shape of the name and a hash of
     * the name, so a second run finds the folder again through
     * {@link #nameKey}, and two names that slug alike cannot share an
     * id.</p>
     */
    @NotNull
    public static String folderIdFor(@NotNull Axis axis, @NotNull String name) {
        String shape = name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "-");
        shape = shape.replaceAll("^-+", "").replaceAll("-+$", "");
        if (shape.isEmpty()) {
            shape = "folder";
        }
        return "auto-" + axis.name().toLowerCase(Locale.US) + "-" + shape + "-"
                + Integer.toHexString(name.hashCode());
    }

    /**
     * The key a folder name is found by: trimmed and lower case, so
     * "Rock" and "rock " name the same folder.
     */
    @NotNull
    public static String nameKey(@NotNull String name) {
        return name.trim().toLowerCase(Locale.US);
    }

    /** The value of the axis for one station; several genres are all returned. */
    @NotNull
    private static List<String> valuesOf(@NotNull Favourite favourite, @NotNull Axis axis) {
        List<String> values = new ArrayList<>();
        switch (axis) {
            case GENRE:
                for (String tag : favourite.tags.split(",")) {
                    String trimmed = tag.trim();
                    if (!trimmed.isEmpty()) {
                        values.add(trimmed);
                    }
                }
                break;
            case LOCATION:
                addIfNotEmpty(values, favourite.country);
                break;
            case LANGUAGE:
                addIfNotEmpty(values, favourite.language);
                break;
            default:
                break;
        }
        return values;
    }

    private static void addIfNotEmpty(@NotNull List<String> values, @Nullable String value) {
        if (value != null && !value.trim().isEmpty()) {
            values.add(value);
        }
    }

    private static boolean contains(@NotNull List<String> list, @NotNull String value) {
        for (String item : list) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }
}
