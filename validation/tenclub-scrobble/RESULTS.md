# Ten Club Radio metadata and per-station scrobble opt-out validation

Date: 2026-12-29
Scope: RadioDroid Desktop only. No real Last.fm or ListenBrainz account was contacted by the harness; both services were pointed at a local capture server. Committed `.txt` logs have API keys, session keys and signatures redacted.

## User-facing answer

The safest way to listen without filling Last.fm or ListenBrainz with Ten Club live-show tags is:

1. Keep global scrobbling enabled for normal stations.
2. Find **Pearl Jam Ten Club Radio** in Stations.
3. Open the station's tuning/song-information control.
4. Turn off **Scrobble this station**.
5. Press **Save**.

Local playback, normalized now-playing text and local history still work. The setting is per station and defaults to on for every station that does not have it explicitly disabled.

## Real metadata shape observed

The public stream is `https://radio.nugs.net/pearljam`. A direct ICY probe ([`probe_icy.py`](probe_icy.py), [`icy-probe.txt`](icy-probe.txt)) observed:

```text
StreamTitle='In Hiding - Yield - Pearl Jam';
```

Other live probes during the same session observed the same reversed shape:

```text
StreamTitle='Save You > Once - Mexico City, MX 12/09/05 - Pearl Jam';
StreamTitle='Habit - San Diego, CA  11/6/95 - Pearl Jam';
```

So the stream commonly sends `Song - album-or-venue/date - Pearl Jam` in one ICY title, rather than sending normal `Artist - Title` metadata.

## Implementation validated

* `Ten Club Radio` and `Pearl Jam Ten Club Radio` are recognised as Pearl Jam artist-radio aliases.
* The normalizer reads `Song - context - Pearl Jam` only when the trailing artist matches the station identity. It does not strip arbitrary trailing text on unrelated stations.
* Venue-then-date context such as `San Diego, CA 11/6/95` becomes concert information; album context such as `Yield` remains album/context text.
* Ambiguous text with extra separators is deliberately left unparsed rather than risking corruption of a legitimate title.
* `scrobbleEnabled` is persisted in `custom_metadata.json`, included in portable backups, and defaults to true for old configs/backup formats.
* Disabling scrobbling for the currently playing station resets the pending scrobble/listen state, so a partially listened track is not completed later.

## Commands and results

### Automated tests

Command:

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
./gradlew.bat :core:test :composeApp:jvmTest --console=plain
```

Result: `BUILD SUCCESSFUL` ([`unit-tests.txt`](unit-tests.txt)). XML result count at the time of validation:

```text
core:       43 suites / 188 tests / 0 failures / 0 errors / 0 skipped
composeApp:  3 suites /  11 tests / 0 failures / 0 errors / 0 skipped
```

### Control run: scrobbling enabled

Command shape (all values were environment variables on the real run):

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
export LIVE_DURATION_SECONDS=55
export LIVE_SEARCH='ten club radio'
export LIVE_STATION_MATCH='Ten Club'
export LIVE_MIN_SCROBBLE_SECONDS=20
export LIVE_CAPTURE_SCROBBLE=1
./gradlew.bat :composeApp:liveCheck --console=plain
```

Evidence: [`livecheck-normal.txt`](livecheck-normal.txt)

Observed result:

```text
station='Pearl Jam Ten Club Radio'
artist='Pearl Jam'
title='Given To Fly (5/11/25 Raleigh, NC)'
rule='track_context_artist'
LIVE_SCROBBLE_OPTOUT_RESULT active=false ok=true nowPlayingSubmissions=2 completedSubmissions=2
LIVE_CHECK_RESULT ok=true ... scrobbleRecords=4 ... capture=[listenbrainz-nowplaying:1,lastfm-nowplaying:1,lastfm-scrobble:1,listenbrainz-single:1]
```

This proves the control path still submits when the station is enabled, and that the submitted artist/title are normalized rather than the raw reversed ICY string.

### Opt-out saved before playback

Command shape:

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
export LIVE_DURATION_SECONDS=45
export LIVE_SEARCH='ten club radio'
export LIVE_STATION_MATCH='Ten Club'
export LIVE_MIN_SCROBBLE_SECONDS=20
export LIVE_CAPTURE_SCROBBLE=1
export LIVE_SCROBBLE_OPT_OUT=1
./gradlew.bat :composeApp:liveCheck --console=plain
```

Evidence: [`livecheck-optout-final.txt`](livecheck-optout-final.txt)

Observed result:

```text
LIVE_CHECK scrobble opt-out saved before playback configured=true scrobbleEnabled=false
station='Pearl Jam Ten Club Radio'
artist='Pearl Jam'
title='Sometimes (6/25/00 Berlin, DE)'
rule='track_context_artist'
LIVE_CHECK capturedScrobbles=[]
LIVE_CHECK scrobbleRecords=0
LIVE_SCROBBLE_OPTOUT_RESULT active=true ok=true nowPlayingSubmissions=0 completedSubmissions=0
LIVE_CHECK_RESULT ok=true ... maxHistory=1 maxListened=44 ... scrobbleOptOutOk=true ... capture=[] duration=45s
```

This is the important listener workflow result: playback and local history continued, but neither a now-playing submission nor a completed listen was sent.

### Opt-out during a track

Command shape:

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
export LIVE_DURATION_SECONDS=45
export LIVE_SEARCH='ten club radio'
export LIVE_STATION_MATCH='Ten Club'
export LIVE_MIN_SCROBBLE_SECONDS=20
export LIVE_CAPTURE_SCROBBLE=1
export LIVE_SCROBBLE_DISABLE_AT_SECONDS=12
./gradlew.bat :composeApp:liveCheck --console=plain
```

Evidence: [`livecheck-midtrack-optout.txt`](livecheck-midtrack-optout.txt)

Observed result:

```text
LIVE_CHECK scrobble disabled mid-track t=12s capture=[listenbrainz-nowplaying:1,lastfm-nowplaying:1]
LIVE_SCROBBLE_OPTOUT_RESULT active=true ok=true nowPlayingSubmissions=2 completedSubmissions=0
LIVE_CHECK_RESULT ok=true ... scrobbleRecords=2 scrobbleOptOutOk=true ... capture=[listenbrainz-nowplaying:1,lastfm-nowplaying:1]
```

The two now-playing submissions happened before the switch was turned off; they are expected and cannot be unsent. The pending completed listen was reset and never submitted.

### Hands-on UI persistence validation

Command used for the disposable-profile desktop run:

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
./gradlew :composeApp:run --args='--data-dir C:/Users/grego/AppData/Local/Temp/radiodroid-ui-optout-test' --console=plain
```

Hands-on steps performed in the running desktop window:

1. Searched for `ten club radio`.
2. Opened **Song information - Pearl Jam Ten Club Radio** from the station row.
3. Confirmed **Scrobble this station** was initially on.
4. Turned it off and pressed **Save**.
5. Reopened the same dialog and confirmed the switch came back off.
6. Inspected the disposable profile's `custom_metadata.json` directly.

Persisted evidence: [`ui-custom-metadata-after-save.json`](ui-custom-metadata-after-save.json)

```json
{
  "mode": "AUTOMATIC",
  "scrobbleEnabled": false
}
```

Screenshots:

* [initial enabled control](screenshot-scrobble-toggle.png)
* [persisted disabled control after reopening](screenshot-scrobble-toggle-off.png)

Compose Desktop exposes almost no useful Windows accessibility tree, so the hands-on validation used coordinate-driven mouse input and screenshots.


### Final release build and portable bundle smoke test

Command:

```bash
export JAVA_HOME='C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
./gradlew.bat :core:test :composeApp:jvmTest :composeApp:packagePortableZip --console=plain
```

Result: `BUILD SUCCESSFUL` ([`final-build.txt`](final-build.txt)):

```text
core:       43 suites / 188 tests / 0 failures / 0 errors / 0 skipped
composeApp:  3 suites /  11 tests / 0 failures / 0 errors / 0 skipped
package:    composeApp/build/compose/binaries/main/RadioDroid-1.0.8-windows-x64-portable.zip
size:       171,730,451 bytes
sha256:     6d35ef6dd3203aebe0240d58fa1e1f6fed1d934280465e007132925f5569d419
```

The zip was extracted to a temporary directory and its executable was run with `--verify-bundle`. Result: `=== Bundle Self-Test PASSED ===`, bundled libVLC initialised, the application icon resource was present, and the bundled Last.fm credential fields were present without printing their values ([`portable-verify.txt`](portable-verify.txt)).

## Limitations and honest boundaries

* The feature prevents future submissions. It cannot delete or retroactively correct scrobbles already sent to Last.fm/ListenBrainz.
* If the switch is turned off in the middle of a track, a now-playing submission already sent before that point remains visible until it expires; the pending completed listen is not sent.
* If scrobbling is left enabled for Ten Club, tags are cleaner than the raw stream but live tracks may still intentionally carry concert suffixes such as `(11/6/95 San Diego, CA)`. They may not match canonical studio-track pages perfectly. This is why the per-station opt-out is the recommended workflow.
* Recognition depends on the station identity aliases. A differently named Radio Browser entry for the same stream may not activate Ten Club parsing unless its alias is added.
* The parser intentionally refuses unusually dashed/ambiguous title-context combinations rather than guessing.
* The live windows were 45-55 seconds and each observed one real track, so they did not observe a natural song-to-song transition. The mid-track run did validate the important pending-listen reset behaviour.
* Windows desktop was validated. macOS and Linux were not.
