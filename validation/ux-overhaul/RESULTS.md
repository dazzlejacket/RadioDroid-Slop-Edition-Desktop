# RadioDroid Desktop usability, archives and metadata overhaul — results

Date: 2026-12-29  
Scope: Windows desktop only. The frozen top-level Android snapshot was not modified. Nothing was pushed.

## Result

The desktop application was used as a listener before and after the changes. The overhaul fixes the WFMU metadata contamination at its source, makes archive/live/podcast playback distinguishable, repairs archive dates and HTML text, makes archive playlist position and seeking understandable, removes live-only controls during archive playback, and fixes several playback-control failures found only by using the rebuilt application.

The final portable build is:

```text
composeApp/build/compose/binaries/main/RadioDroid-1.0.8-windows-x64-portable.zip
size:   171,725,216 bytes
sha256: 72f0ede49601f7c8fcdad2c5e8116a2ee45c331b12fb7c26f38bee754f17bdfb
built:  2026-12-29 11:53:16 local time
```

## What was wrong in real use

The `before-*` screenshots in `screenshots/` capture the original behaviour:

* WFMU's Best Available stream put programme text in the artist field, for example `Duffy x Uhlmann on Garbage Time on WFMU` as the artist. The lyrics/search dialog inherited the same contaminated query.
* Raw ICY metadata is a presentation sentence such as `StreamTitle='"Arpeggio" by Matt Gold & Dustin Laurenzi on Garbage Time on WFMU';`; it is not a cleanly separated artist/title record.
* WFMU archive browsing had dates and playlist information, but archive playback did not clearly expose the current playlist row or seek target.
* KEXP's currently airing slot was presented as if it were a completed playable archive row.
* Internet Archive items showed HTML entities and sometimes missing or timezone-shifted dates.
* Podcast episodes and archived broadcasts were visually ambiguous.
* Archive playback still exposed live-radio concepts and controls.
* The history contained duplicate/contaminated WFMU rows.
* Using the rebuilt application exposed two further real defects: archive pause was ignored because archive playback has no `currentStation`, and a seek in a very large archive file could keep the Compose thread inside libVLC.
* Internet Archive random discovery was unreliable for two independent reasons: deep search pages can fail with HTTP 507, and a mediatype-audio search hit can still have no playable derivative file.

## WFMU root cause and fix

WFMU's ICY title is a display sentence, not structured metadata. The authoritative `currentliveshows.php?c=1&json=1` endpoint separates programme, episode, artist, title, album, artwork, host-talk text and set-break state.

Captured comparison evidence:

* `wfmu-metadata-samples.jsonl` — raw ICY plus the older XML/playlist fields.
* `wfmu-json-samples.jsonl` and `wfmu-json-probe.log` — structured endpoint probes.
* `wfmu-after-live-samples.jsonl` — post-fix live structured samples.
* `wfmu-playlist-172095.html` — real playlist HTML fixture source.

Example:

```text
raw ICY:  "Arpeggio" by Matt Gold & Dustin Laurenzi on Garbage Time on WFMU
structured:
  artist: Matt Gold & Dustin Laurenzi
  title:  Arpeggio
  album:  Devotional Fade
  show:   Garbage Time with Cornelius Warwick
```

The implementation now:

* parses the structured WFMU endpoint instead of inferring fields from the presentation sentence;
* keeps programme title, host, artist, song and album in separate fields;
* treats host speech and missing segments as speech/missing rather than music;
* does not scrobble host speech as a song;
* prevents the first ambiguous ICY sentence from winning the race against the authoritative endpoint;
* avoids falling back to contaminated ICY during short endpoint failures;
* decodes HTML entities centrally without hardcoded suffix stripping.

Real post-fix scrobble evidence is in `wfmu-after-scrobble-evidence.json`. Last.fm and ListenBrainz accepted clean now-playing/scrobble submissions for:

```text
Fauna       — Frusen mossa
Khun Narin  — Phuthai JP
Eddie Hazel — I Want You (She's so Heavy)
```

The final host-talk sample had empty artist/title/album, `set_break=true`, and `Your host speaks`; it did not create a music history/scrobble row.

## Archive and interface fixes

* Archive entries, episodes and playback rows distinguish live radio, archived broadcasts, podcasts and recordings.
* Podcast rows are labelled as podcasts rather than masquerading as full broadcast archives.
* KEXP slots that are still on air are labelled as in-progress/recording and do not offer a fake completed-archive play action.
* Internet Archive titles, creators and descriptions are HTML-decoded.
* Internet Archive item `date` metadata is used when the identifier does not encode a date; a bare year is not expanded into a fake January 1 broadcast date.
* Internet Archive dates are displayed in UTC where the published timestamp is date-based, avoiding local-timezone day shifts.
* Archive playlists highlight the current row, mark it `Now`, keep the collapsed window near it, and expose row-based seeking where offsets are published.
* Archive now-playing information follows the current archive track and falls back to show/host when no track is active.
* Archive resume/favourite state is preserved without duplicating rows.
* Live-only actions are hidden or disabled for archive/recording playback. The menu bar now disables Reconnect and Refresh song info as well as the in-app player controls.
* Archive pause/resume now works: the control no longer returns early merely because archive playback has no live `currentStation`.
* Archive seeking and pause commands are serialised off the Compose thread, so a large HTTP MP3 cannot freeze the interface while libVLC repositions its input.
* Internet Archive random discovery stays inside the archive's searchable 10,000-result window and tries several real candidates rather than presenting the first unplayable item as available. If none are playable, the error is honest.

## Before/after evidence

Key screenshots (cropped to the RadioDroid window so unrelated desktop and browser content is not evidence):

| Evidence | What it shows |
|---|---|
| `before-05-wfmu-song-dialog-contaminated-artist.png` | Original contaminated WFMU artist/programme mixture |
| `before-06-wfmu-lyrics-contaminated-query.png` | Contamination propagated into lyrics/search |
| `before-11-archive-kexp-live-in-progress-confusing.png` | In-progress KEXP slot presented misleadingly |
| `before-13-archive-internet-search-missing-dates.png` | Internet Archive date/display problems |
| `before-15-history-wfmu-contaminated-duplicates.png` | Contaminated duplicate history |
| `before-16-podcast-indistinguishable-archive-player.png` | Podcast/archive ambiguity |
| `after-01-wfmu-live-clean-metadata.png` | Clean live WFMU music metadata |
| `after-02-wfmu-expanded-clean-fields.png` | Separated artist/title/album/show/host fields |
| `after-03-wfmu-lyrics-clean-query.png` | Lyrics/search receives the clean song query |
| `after-05-wfmu-archive-episodes-dates-navigation.png` | WFMU episodes, dates and navigation |
| `after-06-wfmu-second-track-clean-transition.png` | Clean transition to another real track |
| `after-07-internet-archive-search-dates.png` | Internet Archive dates in search/browse |
| `after-08-internet-archive-playing-decoded-resume.png` | Decoded archive playback/resume text |
| `after-11-wfmu-archive-current-playlist.png` | Current playlist position in a WFMU archive |
| `after-12-wfmu-archive-playlist-seek.png` | WFMU archive playlist seeking |
| `after-13-kexp-archive-playlist-seek.png` | KEXP archive playlist seeking |
| `after-14-podcast-clearly-distinguished.png` | Podcast media kind is explicit |
| `after-15-wfmu-host-talk-graceful.png` | Host talk does not become fake music metadata |
| `after-17-history-clean-new-entries.png` | New history entries are clean |
| `final-01-wfmu-live-hosttalk.png` | Final binary: WFMU host talk stays speech, not music |
| `final-02-wfmu-hosttalk-expanded.png` | Final binary: separated show/host fields during host talk |
| `final-03-archives-home-podcast-label.png` | Final binary: podcast row labelled on archive home |
| `final-04-kexp-in-progress-no-fake-archive.png` | Final binary: in-progress KEXP row has no fake play button |
| `final-05-kexp-archive-playlist-media-kind.png` | Final binary: archive label, playlist and no live-only controls |
| `final-06-archive-track-seek-responsive.png` | Final binary: playlist row seek updates position/track responsively |
| `final-07-archive-pause-responsive.png` | Final binary: archive pause works |
| `final-08-archive-menu-live-actions-disabled.png` | Final binary: menu Reconnect disabled for archive playback |
| `final-09-archive-stop-returns-to-browser.png` | Final binary: stop returns cleanly to archive browsing |
| `final-10-random-archive-real-playable.png` | Final binary: random archive picks a real playable broadcast |

The `after-*` series documents the intermediate rebuilt application used for most of the long listener passes. The `final-*` series is from the final portable zip after the last KEXP, pause, seek-threading and random-archive fixes.

## Automated verification

Final unit/build verification with JDK 17:

```text
gradlew.bat :core:test :composeApp:jvmTest :composeApp:packagePortableZip --console=plain
BUILD SUCCESSFUL
core:       42 suites / 172 tests / 0 failures / 0 errors
composeApp:  3 suites /  11 tests / 0 failures / 0 errors
```

Final live archive verification:

```text
LIVE_ARCHIVES_CHECK=1 gradlew.bat :composeApp:liveCheck --console=plain
LIVE_ARCHIVES wfmu_shows pass=true count=581 first=Wake error=null
LIVE_ARCHIVES wfmu_episodes pass=true count=21 first=Wake with Clay Pigeon from Dec 29, 2026
LIVE_ARCHIVES wfmu_back pass=true count=581 first=wfmu-show:WA title=The shows of WFMU
LIVE_ARCHIVES wfmu_episodes_after_back pass=true count=21 first=Wake with Clay Pigeon from Dec 29, 2026
LIVE_ARCHIVES wfmu_play pass=true positionMs=272
LIVE_ARCHIVES wfmu_seek pass=true targetMs=204000 positionMs=204825 song=Lie In The Gutter
LIVE_ARCHIVES wfmu_resume pass=true saved=204825 resumed=204825
LIVE_ARCHIVES kexp_shows pass=true count=112 pick=The Afternoon Show
LIVE_ARCHIVES kexp_tracks pass=true count=14 first=655s Slime
LIVE_ARCHIVES koop_episodes pass=true count=40 first=Local Music Mix error=null
LIVE_ARCHIVES koop_play pass=true picked=Local Music Mix positionMs=1034
LIVE_ARCHIVES wwoz_episodes pass=true count=131 first=The Morning Set with Mark LaMaire error=null
LIVE_ARCHIVES wwoz_play pass=true picked=The Morning Set with Mark LaMaire positionMs=804
LIVE_ARCHIVES kvrx_episodes pass=true count=88 first=They Might Be Giants duration=1120
LIVE_ARCHIVES kvrx_play pass=true picked=They Might Be Giants positionMs=1150
LIVE_ARCHIVES current_episodes pass=true count=4 first=Fat Dog - Call It What You Want duration=171
LIVE_ARCHIVES current_play pass=true picked=Fat Dog - Call It What You Want positionMs=229
LIVE_ARCHIVES current_seek pass=true targetMs=90000 positionMs=90805 durationMs=171208
LIVE_ARCHIVES ia_browse pass=true count=25 first=KALX 90.7 FM : November 19, 2019 09:00AM-10:00AM PST error=null
LIVE_ARCHIVES ia_search pass=true count=25 first=Qmusic (NL) - zondag 22 februari 2026
LIVE_ARCHIVES ia_favorite pass=true savedId=internet-archive:nl-radio_qmusic_20260222_w1npqcnvv1
LIVE_ARCHIVES ia_random pass=true picked=The Couple Next Door Source of Poetic Quotation error=null
LIVE_ARCHIVES_RESULT ok=true
BUILD SUCCESSFUL in 1m 37s
```

The random-discovery failure was reproduced before the fix. Direct probes showed Internet Archive page 400 still answering while deeper pages returned HTTP 507; the implementation now stays within the searchable window and skips real but unplayable candidates.

## Final hands-on pass in the final portable binary

The final extracted portable application was used directly. In that binary:

1. WFMU live host talk displayed as `Garbage Time`, with host `Cornelius Warwick`, `Live` media kind, and `Your host speaks`; no artist/title was invented.
2. The archive home labelled the podcast row as `Podcast`.
3. KEXP's currently airing show was shown as `On air now`/`Recording` with no play button.
4. A completed KEXP archive played with `Archive` media kind, current playlist row, seek position and no live-only player controls.
5. Clicking the `Introit` playlist row moved the position to 3:23:44 and updated the current track to Boards of Canada without freezing the UI.
6. Pause and resume worked during archive playback.
7. The Playback menu showed Reconnect disabled during archive playback.
8. Stop returned cleanly to archive browsing.
9. Random broadcast selected and played a real Internet Archive recording, `Mitschnitt Charly 2000 vom 11.6.1999`, with position advancing.

## Remaining limitations

1. Compose Desktop exposes almost no useful Windows UIA tree beyond window chrome on this host. The hands-on validation therefore used coordinate-driven mouse input plus screenshots. That is a testing limitation and may also be an accessibility limitation of the current Compose desktop runtime/application.
2. A full WFMU programme-boundary transition was not observed: the structured endpoint remained in a long host-talk/set-break state through the end of the final validation window. Multiple music tracks, music-to-host-talk behaviour, missing fields and host-talk suppression were observed directly; the exact clock transition into the next programme was not.
3. Internet Archive random discovery is necessarily limited to the first 10,000 results of a search ordering because deeper archive search pages can fail with HTTP 507. It still chooses only real playable recordings and reports failure honestly if a page has none.
4. Playback position advancement and real network streams were verified, but no laboratory measurement of audible latency or audio quality is claimed.
5. macOS and Linux were not verified in this overhaul.
