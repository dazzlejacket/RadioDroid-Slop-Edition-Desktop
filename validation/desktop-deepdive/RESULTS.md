# RadioDroid Desktop deep-dive validation

Date: 2026-12-30  
Scope: Windows desktop only. The Android fork in `radiodroid-modern/` was used as the parity reference; no Android product code was changed.

## Verdict

The desktop application was exercised as a listener before and after the changes. The final build is not claimed to be perfect, but the major sources of “jank” found in this pass were fixed at their cause:

* archive playback, archive browsing and playlist seeking now behave coherently;
* timestamped archive playlists feed the scrobble engine, matching the Android archive behaviour;
* playback controls no longer restart in-flight streams, deadlock behind native VLC calls, or offer live-only actions for finite media;
* silent streams are detected from real byte/audio-output movement instead of the nominal player state;
* stations, archives, podcasts and recordings are visually distinct;
* crowded rows, transport controls and quality filters were reduced to smaller, consistent controls;
* artwork decoding no longer repeatedly blocks composition while scrolling;
* narrow windows use a compact navigation rail instead of clipping the content.

## Product changes validated here

### Archives and Android parity

* WFMU show/episode drill-down keeps explicit **Back** and **All archives** navigation and preserves browse scroll/filter state.
* Archive rows understand the active transport state: playing rows pause, paused rows resume, opening rows are disabled, ended rows replay, and rows for a KEXP slot still on air do not pretend to be completed recordings.
* Archived broadcasts, podcast episodes, recordings and live radio carry separate labels.
* Archive playback has a real pause/resume control, finite progress, drag seeking, resume-position saving and click-to-seek playlist rows.
* Playlist windows follow the current track, highlight it, expand to the complete list, and do not treat rows without timestamps as seek targets.
* Timestamped archive playlist entries now become scrobble candidates. The broadcast key includes the archive episode and playlist offset, so consecutive songs in one broadcast are distinct while seeking back cannot submit the same song twice.
* Internet Archive searches accept both `mediatype:audio` and the Live Music Archive’s `mediatype:etree`; fingerprint/checksum/log files such as `.ffp` are never selected as the playable audio file.
* Random Internet Archive playback rotates through several real collections/queries and skips unplayable items instead of failing because the first random query or item was empty.
* Internet Archive titles/descriptions decode entities and avoid inventing exact dates from a bare year.

### Playback robustness and responsiveness

* libVLC play/stop/pause/seek/volume/equalizer calls are serialized away from the Compose thread. In particular, archive pause and seek no longer freeze the click that invoked them.
* ICY metadata readers stop asynchronously during interactive playback changes; shutdown can still wait briefly for the worker.
* A startup watchdog treats a stream stuck in Connecting/Buffering as failed instead of leaving the user there indefinitely.
* The ported stall detector watches network-byte and playback-progress movement. A socket that stays open but stops delivering audio is treated as a silent stream and recovered.
* Scrobble listening time is gated by cumulative decoded/played audio counters, so silence and pre-roll decoding do not count as hearing a song.
* Reconnect countdowns update in place and a second click on a stream already connecting/buffering does not throw away the in-flight connection.
* History rows can resolve a missing Radio Browser station by UUID instead of becoming dead ends.
* Domain-led promotional messages such as `chillhouse-live.com/support - Buy us a coffee` are classified as non-music rather than scrobbled as a song.

### Interface cohesion and performance

* Station rows are compact: artwork, title, two lines of context, quality badge, favorite, play/pause and one details expander. Stream tuning/compare actions moved into the details area.
* The main transport row has one primary play/pause button. Stop, reconnect, details and mini-player actions live in one overflow menu; rewind is shown only for live radio where it applies.
* Codec/bitrate/sort filtering is still available, but as three labelled dropdown controls rather than a long clipped row of fifteen chips.
* Narrow windows switch the navigation rail to icons; wide windows keep labels.
* Scroll positions and filter text survive tab/recomposition boundaries where the user expects them to.
* The internal scrobble clock is published at meaningful thresholds rather than recomposing the whole UI every second.
* Decoded artwork is cached in a small bounded process cache and loaded off the composition thread.
* Programme/host/station context is preserved in compact now-playing text.

## Evidence

### Before-and-after visual evidence

Before, the wide Stations screen had a horizontally clipped filter row and every row exposed large redundant controls:

* `before/stations-maximized.png`

After, the same final portable build shows the compact quality dropdowns and reduced row/transport controls:

* `final-wide-stations.png`
* `final-narrow-stations.png` — the narrow responsive layout and icon-only navigation

The screenshots were captured from the extracted portable binary with `capture-window-dpi.ps1`. The DPI-aware capture matters on this 200%-scaled Windows display; an unscaled `PrintWindow` capture crops the upper-left logical window and is not valid evidence.

### Hands-on archive evidence

These captures came from coordinate-driven use of the real application, not only from tests:

* `hands-on-wfmu-shows.png` — WFMU show directory
* `hands-on-wfmu-episodes.png` — episodes of one show
* `hands-on-wfmu-playing.png` — archive playback
* `hands-on-wfmu-playlist-seek.png` — timestamped playlist, current-row highlight and click-to-seek state
* `hands-on-wfmu-back.png` — back navigation restored the show directory
* `hands-on-archive-filter.png` — browse-level filtering
* `hands-on-archive-pause-plus.png` — archive pause plus the consolidated overflow menu
* `hands-on-random-archive-playing.png` — random real Internet Archive playback
* `hands-on-live-click-8s.png` — live playback after direct row use
* `hands-on-history-play.png` — replay from history
* `hands-on-timeout-restart.png` — startup-timeout recovery path

Compose Desktop exposes almost no useful Windows UIA tree, so hands-on validation used coordinate-driven mouse input plus high-DPI window captures. Windows later entered the screen-saver desktop during final packaging; the final extracted portable binary was therefore visually smoke-captured with `PrintWindow`, while the interactive archive/playback evidence above was captured before that point from the same application logic except for the final dropdown-arrow affordance and archive-scrobble addition.

### Live archive end-to-end run

Command:

```bash
LIVE_ARCHIVES_CHECK=1 LIVE_MIN_SCROBBLE_SECONDS=8 \
JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1' \
./gradlew.bat :composeApp:liveCheck -PexcludeLocalSecrets=true --console=plain
```

Result log: `live-archives-final2.log`

Important passing lines:

```text
LIVE_ARCHIVES wfmu_shows pass=true count=581 first=Wake error=null
LIVE_ARCHIVES wfmu_episodes pass=true count=21 first=Wake with Clay Pigeon from Dec 29, 2026
LIVE_ARCHIVES wfmu_back pass=true count=581 first=wfmu-show:WA title=The shows of WFMU
LIVE_ARCHIVES wfmu_episodes_after_back pass=true count=21 first=Wake with Clay Pigeon from Dec 29, 2026
LIVE_ARCHIVES wfmu_play pass=true positionMs=538
LIVE_ARCHIVES wfmu_seek pass=true targetMs=204000 positionMs=204848 song=Lie In The Gutter
LIVE_ARCHIVES wfmu_scrobble pass=true minimum=8s nowPlaying=true completed=true capture=[listenbrainz-nowplaying:1,listenbrainz-single:1]
LIVE_ARCHIVES wfmu_resume pass=true saved=212912 resumed=212912
LIVE_ARCHIVES kexp_shows pass=true count=112 pick=The Afternoon Show
LIVE_ARCHIVES kexp_tracks pass=true count=14 first=655s Dance With Me
LIVE_ARCHIVES koop_episodes pass=true count=40 first=WYD NYE? error=null
LIVE_ARCHIVES koop_play pass=true picked=WYD NYE? positionMs=1077
LIVE_ARCHIVES wwoz_episodes pass=true count=131 first=The Freaknologist Lunatique Show with David Kunian error=null
LIVE_ARCHIVES wwoz_play pass=true picked=The Freaknologist Lunatique Show with David Kunian positionMs=1118
LIVE_ARCHIVES kvrx_episodes pass=true count=88 first=They Might Be Giants duration=1120
LIVE_ARCHIVES kvrx_play pass=true picked=They Might Be Giants positionMs=1150
LIVE_ARCHIVES current_episodes pass=true count=5 first=Henry Coke - Out Of Time duration=228
LIVE_ARCHIVES current_play pass=true picked=Henry Coke - Out Of Time positionMs=804
LIVE_ARCHIVES current_seek pass=true targetMs=90000 positionMs=90805 durationMs=228730
LIVE_ARCHIVES ia_browse pass=true count=25 first=KALX 90.7 FM : November 19, 2019 09:00AM-10:00AM PST error=null
LIVE_ARCHIVES ia_search pass=true count=25 first=WWCR 25m. Two recordings, hour two is a fragment. Sat. 2026-12-19 12160.0kHz
LIVE_ARCHIVES ia_favorite pass=true savedId=internet-archive:wwcr-25m.-most-of-hour-one.-sat.-2026-12-19-t-16-50-34-z-12160.0k-hz
LIVE_ARCHIVES ia_etree_browse pass=true count=25 first=Blackberry Smoke Live at Stifel Theatre on 2026-11-13 error=null
LIVE_ARCHIVES ia_random pass=true picked=The Fred Allen Show Stoopnagle and Budd error=null
LIVE_ARCHIVES_RESULT ok=true
```

The WFMU scrobble line is significant: the capture server received both a ListenBrainz now-playing submission and a completed listen from a timestamped archive playlist. No real Last.fm/ListenBrainz account was contacted.

### Live-stream output gating and metadata hygiene

Logs:

* `live-chillhouse.log` — earlier behaviour: a domain-led support message reached the scrobble pipeline.
* `live-chillhouse-after-link-filter.log` — after the metadata fix: the same shape of message was classified as non-music; final result `ok=true`, `scrobbleRecords=0`.
* `live-chillhouse-output-gating.log` — healthy playback produced continuously increasing byte/decode/output counters; final result `ok=true`, `maxListened=40`, `maxInputBytes=1845200`, `maxDecodedAudio=3520`, `maxBuffersPlayed=1760`.

The regression in source health in `live-chillhouse-after-link-filter.log` is visible in the counters: the stream itself was not delivering healthy audio during that run, yet the player still claimed `Playing`. That is exactly the case the new output gate must not count as listening. It did not scrobble.

### Silent-stream recovery evidence

`stall_server.py` is a deterministic local ICY/MP3 server. Its first real VLC playback connection plays briefly and then keeps the socket open without sending anything; later playback connections serve normally. The generated tone is reproducible by the script and is intentionally not committed as a binary.

`stall-server-events.log` shows the first long-lived VLC/ICY connection marked `stall=True`, silence after seven seconds, and a later playback connection marked `stall=False`.

`live-silent-stall-recovery.log` ends with:

```text
LIVE_CHECK_RESULT ok=true ... reconnectObserved=true ... error=The stream went silent ... maxInputBytes=570240 maxDecodedAudio=2719 maxBuffersPlayed=1359 ... capture=[listenbrainz-nowplaying:1,listenbrainz-single:1]
```

The detector therefore observed the silent stream and later byte/audio counters resumed. The harness’s narrow `reconnectReturnedPlaying=false` flag remained false because it tracks a particular explicit reconnect-return observation rather than the later counter recovery; this is a reporting limitation of the harness, not evidence that audio stayed silent.

`live-chillhouse-stall-detector.log` shows the same class of behaviour on a real station: nominal state stayed `Playing`, but input/decode/output counters stopped moving and the run ended with `error=The stream went silent` plus `reconnectObserved=true`.

### Unit tests and package

Final command:

```bash
JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1' \
./gradlew.bat :core:test :composeApp:jvmTest :composeApp:packagePortableZip \
  -PexcludeLocalSecrets=true --console=plain
```

Result log: `full-final-test-package.log`

```text
BUILD SUCCESSFUL in 58s
core:       45 suites / 210 tests / 0 failures / 0 errors / 0 skipped
composeApp:  7 suites /  27 tests / 0 failures / 0 errors / 0 skipped
```

The tests cover, among other things:

* etree/search filtering and `.ffp` rejection;
* interactive ICY stop not waiting on a stuck socket;
* UUID resolution of stations missing from the loaded directory page;
* non-music link-led promotion filtering;
* playback startup timeout rules;
* audio-output activity gating;
* stall-detector thresholds;
* compact navigation breakpoints;
* now-playing secondary text and publication throttling;
* archive row transport state, playlist positioning, windowing and scrobble broadcast keys;
* bounded artwork-cache behaviour.

### Portable package evidence

Final zip:

```text
composeApp/build/compose/binaries/main/RadioDroid-1.0.8-windows-x64-portable.zip
size:   171,784,719 bytes
sha256: 22323cc2cf2d33d5359cea58b92d5a3551a50aaf091b5de4735c6f71cdd7b1ad
```

The zip was extracted to a temporary directory and run with:

```text
RadioDroid.exe --verify-bundle --data-dir <disposable-profile>
```

Result log: `final-bundle-selftest.log`

```text
vlc.available=true backend='VLCJ / libVLC (bundled: ...\RadioDroid\vlc)' error=null
app.iconPresent=true
=== Bundle Self-Test PASSED ===
selftest_exit=0
```

The same extracted binary launched successfully in a second disposable profile and produced `final-wide-stations.png` and `final-narrow-stations.png`.

## Remaining limitations

* Android can use SRM audio recognition for archive audio when no playlist exists. Desktop does **not** yet implement archive-audio recognition. This pass implements the timestamped-playlist scrobbling half of Android parity; untracked archives still do not identify songs by listening.
* Archive playlist timing is only as accurate as the station’s published offsets. WFMU/KEXP offsets were sane in live evidence, but they are not sample-accurate chapter boundaries.
* Internet Archive random discovery remains constrained to the searchable early window because very deep archive pages can fail upstream with HTTP 507.
* The portable self-test reports `lastfm.configured=false` because this local build environment had no Last.fm API key/secret. ListenBrainz protocol capture was validated; Last.fm application credentials were not present to validate in the bundle.
* The random Internet Archive stream produced a native mpg123 `dequantization failed` warning on stderr while the end-to-end archive run still passed. No claim is made that every historical encoding in the archive is clean.
* Windows was validated. macOS and Linux were not.
* Final post-package interaction was limited by the Windows screen-saver desktop; final package evidence is launch/visual/bundle validation, while detailed click-through evidence came from the immediately preceding build iteration as described above.
