RadioDroid Desktop 1.0.0 - Windows x64 portable package
======================================================

Run:
  Double-click RadioDroid.exe in this folder.

Requirements:
  - Windows 10 or 11, 64-bit.
  - No separate VLC installation is required: libVLC 3.0.24 and its
    plugins are bundled in the "vlc" folder next to this file.

Data:
  Settings, favourites, history, scrobble log and cached artwork are stored
  under %APPDATA%\RadioDroidDesktop.
  Last.fm session keys and ListenBrainz tokens are encrypted with Windows
  DPAPI (current-user scope) in credentials.dat.

Audio:
  Playback uses libVLC (VLCJ). Stream recovery uses the ported RadioDroid
  ReconnectController; metadata uses the ported RadioDroid TrackMetadataNormalizer,
  TrackEventTracker, IcyMetadataParser and CustomMetadataParser; scrobbling uses
  the ported LfmScrobblePolicy, LfmApiClient and ListenBrainzApiClient.

Optional:
  To point the app at a different VLC folder, set RADIODROID_VLC_DIR to the
  folder containing libvlc.dll.

Licence:
  GPL-3.0. See LICENCE in this folder. The bundled VLC runtime is distributed
  under its own licence (see vlc/COPYING.txt).
