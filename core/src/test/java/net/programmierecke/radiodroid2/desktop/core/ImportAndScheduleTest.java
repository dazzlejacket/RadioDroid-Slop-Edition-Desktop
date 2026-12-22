package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.TimeZone;

import net.programmierecke.radiodroid2.importing.ImportStation;
import net.programmierecke.radiodroid2.importing.M3uImportParser;
import net.programmierecke.radiodroid2.importing.OpmlImportParser;
import net.programmierecke.radiodroid2.importing.PlaylistFormat;
import net.programmierecke.radiodroid2.importing.PlaylistFormatDetector;
import net.programmierecke.radiodroid2.importing.PlsImportParser;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;

import org.junit.jupiter.api.Test;

class ImportAndScheduleTest {

    @Test
    void detectsAndParsesM3uPlsAndOpml() {
        String m3u = "#EXTM3U\n#EXTINF:-1 tvg-logo=\"https://example.invalid/logo.png\" group-title=\"Jazz\",Jazz FM\nhttps://example.invalid/jazz.mp3\n#EXTINF:-1,Second\nhttps://example.invalid/second.aac\n";
        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect(m3u));
        List<ImportStation> m3uStations = M3uImportParser.parse(m3u, null);
        assertEquals(2, m3uStations.size());
        assertEquals("Jazz FM", m3uStations.get(0).name);
        assertEquals("https://example.invalid/logo.png", m3uStations.get(0).logoUrl);
        assertEquals("https://example.invalid/jazz.mp3", m3uStations.get(0).streamUrl);
        assertTrue(m3uStations.get(0).isUsable());

        m3uStations.get(0).ensureUuid();
        String firstUuid = m3uStations.get(0).stationUuid;
        ImportStation again = M3uImportParser.parse(m3u, null).get(0);
        again.ensureUuid();
        assertEquals(firstUuid, again.stationUuid, "import identity is stable per stream URL");

        String pls = "[playlist]\nNumberOfEntries=2\nFile1=http://example.invalid/one\nTitle1=One\nFile2=http://example.invalid/two\nTitle2=Two\n";
        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(pls));
        List<ImportStation> plsStations = PlsImportParser.parse(pls, null);
        assertEquals(2, plsStations.size());
        assertEquals("One", plsStations.get(0).name);
        assertEquals("Two", plsStations.get(1).name);

        String opml = "<?xml version=\"1.0\"?><opml version=\"1.0\"><body><outline text=\"News\">" +
                "<outline type=\"rss\" title=\"News Radio\" xmlUrl=\"https://example.invalid/news\"/>" +
                "</outline></body></opml>";
        assertEquals(PlaylistFormat.OPML, PlaylistFormatDetector.detect(opml));
        List<ImportStation> opmlStations = OpmlImportParser.parse(opml, null);
        assertEquals(1, opmlStations.size());
        assertEquals("News Radio", opmlStations.get(0).name);
        assertEquals("News", opmlStations.get(0).group);
        assertEquals("https://example.invalid/news", opmlStations.get(0).streamUrl);
    }

    @Test
    void scheduleOccurrenceAndAlarmNextFire() {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        long now = java.time.Instant.parse("2026-12-21T07:00:00Z").toEpochMilli();
        // Daily at 08:00 -> today 08:00.
        long daily = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 8 * 60, 0, 0L, now, utc);
        assertEquals(java.time.Instant.parse("2026-12-21T08:00:00Z").toEpochMilli(), daily);
        // Daily at 06:00 -> tomorrow 06:00.
        long past = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 6 * 60, 0, 0L, now, utc);
        assertEquals(java.time.Instant.parse("2026-12-22T06:00:00Z").toEpochMilli(), past);
        // Weekly Monday only; 2026-12-21 is a Monday; after 08:00 the next is next Monday.
        long mondayAfter = ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, 8 * 60, ScheduleOccurrence.MONDAY,
                0L, java.time.Instant.parse("2026-12-21T09:00:00Z").toEpochMilli(), utc);
        assertEquals(java.time.Instant.parse("2026-12-28T08:00:00Z").toEpochMilli(), mondayAfter);
        // No weekday selected cannot fire.
        assertEquals(ScheduleOccurrence.NONE, ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, 8 * 60, 0, 0L, now, utc));
        // One-time in the past is over.
        assertEquals(ScheduleOccurrence.NONE, ScheduleOccurrence.nextFireAt(ScheduleKind.ONE_TIME, 0, 0, now - 1, now, utc));

        ScheduledRecording schedule = new ScheduledRecording();
        schedule.stationUuid = "uuid-1";
        schedule.stationName = "Station";
        schedule.streamUrl = "https://example.invalid/s";
        schedule.setKind(ScheduleKind.WEEKLY);
        schedule.startMinuteOfDay = 8 * 60;
        schedule.durationMinutes = 90;
        schedule.daysOfWeek = ScheduleOccurrence.MONDAY | ScheduleOccurrence.WEDNESDAY;
        assertTrue(schedule.isUsable());
        ScheduledRecording copy = ScheduledRecording.fromJson(schedule.toJson());
        assertEquals(schedule.getKind(), copy.getKind());
        assertEquals(schedule.startMinuteOfDay, copy.startMinuteOfDay);
        assertEquals(schedule.durationMinutes, copy.durationMinutes);
        schedule.daysOfWeek = 0;
        assertFalse(schedule.isUsable());

        DesktopAlarm alarm = new DesktopAlarm();
        alarm.stationKey = "uuid-1";
        alarm.stationName = "Station";
        alarm.streamUrl = "https://example.invalid/s";
        alarm.hour = 8;
        alarm.minute = 15;
        alarm.repeating = true;
        alarm.weekDays = ScheduleOccurrence.EVERY_DAY;
        assertEquals(java.time.Instant.parse("2026-12-21T08:15:00Z").toEpochMilli(), alarm.nextFireAt(now, utc));
        DesktopAlarm alarmCopy = DesktopAlarm.fromJson(alarm.toJson());
        assertEquals(8, alarmCopy.hour);
        assertEquals(15, alarmCopy.minute);
        assertNotNull(alarmCopy.toJson());
    }

    @Test
    void appStorePersistsFoldersRecordingsSchedulesAndAlarms() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("radiodroid-store-extra-");
        try {
            AppStore store = new AppStore(dir.toFile());
            FavoriteFolder folder = new FavoriteFolder("f1", "Jazz", null, 0, 1L);
            store.saveFolders(java.util.Collections.singletonList(folder));
            store.saveFolderAssignments(java.util.Collections.singletonMap("station-1", "f1"));
            assertEquals("Jazz", store.loadFolders().get(0).name);
            assertEquals("f1", store.loadFolderAssignments().get("station-1"));

            RecordingRecord record = new RecordingRecord();
            record.id = "r1";
            record.fileName = "show.mp3";
            record.status = "RECORDED";
            record.sizeBytes = 1234L;
            store.saveRecordings(java.util.Collections.singletonList(record));
            assertEquals("show.mp3", store.loadRecordings().get(0).fileName);

            ScheduledRecording schedule = new ScheduledRecording();
            schedule.uid = 4;
            schedule.stationUuid = "s1";
            schedule.streamUrl = "https://example.invalid/s";
            store.saveSchedules(java.util.Collections.singletonList(schedule));
            assertEquals(4, store.loadSchedules().get(0).uid);

            DesktopAlarm alarm = new DesktopAlarm();
            alarm.id = 2;
            alarm.stationKey = "s1";
            alarm.stationName = "My Station";
            alarm.hour = 6;
            alarm.minute = 30;
            store.saveAlarms(java.util.Collections.singletonList(alarm));
            assertEquals(6, store.loadAlarms().get(0).hour);
            assertEquals(30, store.loadAlarms().get(0).minute);
        } finally {
            try {
                java.nio.file.Files.deleteIfExists(dir);
            } catch (Exception ignored) {
            }
        }
    }
}
