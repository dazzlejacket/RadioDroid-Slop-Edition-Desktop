#!/usr/bin/env python3
"""Deterministic silent-stream server for the desktop playback validation.

The first connection plays a real MP3 stream for a few seconds and then keeps
its socket open without sending anything. Later connections play normally.
That is the failure mode which cannot be represented by simply closing a
connection: the player thinks it is playing while the listener hears silence.
"""

import math
import shutil
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent
AUDIO = ROOT / "stall-tone.mp3"
EVENT_LOG = ROOT / "stall-server-events.log"
METAINT = 16_000
# The generated file is 128 kbps, so real-time streaming is 16 kB/s.
BYTES_PER_SECOND = 16_000
CHUNK = 1024
TITLE = "Stall Test Artist - Stall Test Title"


def ensure_audio() -> bytes:
    if not AUDIO.exists():
        ffmpeg = shutil.which("ffmpeg")
        if not ffmpeg:
            raise RuntimeError("ffmpeg is required to generate the validation MP3")
        subprocess.run(
            [
                ffmpeg,
                "-hide_banner",
                "-loglevel",
                "error",
                "-f",
                "lavfi",
                "-i",
                "sine=frequency=660:sample_rate=44100",
                "-t",
                "90",
                "-codec:a",
                "libmp3lame",
                "-b:a",
                "128k",
                str(AUDIO),
            ],
            check=True,
        )
    return AUDIO.read_bytes()


def metadata_block(title: str) -> bytes:
    raw = ("StreamTitle='" + title + "';").encode("utf-8")
    padded_length = int(math.ceil(len(raw) / 16.0)) * 16
    return bytes([padded_length // 16]) + raw + (b"\0" * (padded_length - len(raw)))


class StallServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, address, handler):
        super().__init__(address, handler)
        self.connections = 0
        self.vlc_connections = 0
        self.vlc_data_connections = 0
        self.audio = ensure_audio()
        self.metadata = metadata_block(TITLE)


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        return

    def log_event(self, text):
        line = "%.3f %s\n" % (time.time(), text)
        with EVENT_LOG.open("a", encoding="utf-8") as out:
            out.write(line)

    def do_GET(self):
        self.server.connections += 1
        connection = self.server.connections
        user_agent = self.headers.get("User-Agent", "")
        is_player = "VLC" in user_agent or "Lavf" in user_agent
        if is_player:
            self.server.vlc_connections += 1
        # libVLC first probes the address with a byte-range request and closes
        # it immediately. The real playback request asks for ICY metadata. Only
        # that long-lived playback connection is the silent-stream victim.
        asks_icy = self.headers.get("Icy-MetaData", "") == "1"
        if is_player and asks_icy:
            self.server.vlc_data_connections += 1
        player_connection = self.server.vlc_data_connections if is_player and asks_icy else 0
        first_stalling_connection = is_player and asks_icy and player_connection == 1
        self.log_event("connection=%d player=%d stall=%s ua=%s range=%s icy=%s connectionhdr=%s accept=%s" % (
            connection, player_connection, first_stalling_connection, user_agent.replace(" ", "_"),
            self.headers.get("Range", "-"), self.headers.get("Icy-MetaData", "-"),
            self.headers.get("Connection", "-"), self.headers.get("Accept", "-")))
        try:
            self.send_response(200)
            self.send_header("Content-Type", "audio/mpeg")
            self.send_header("Cache-Control", "no-cache")
            self.send_header("icy-name", "Stall Test Radio")
            self.send_header("icy-metaint", str(METAINT))
            self.end_headers()
            self.stream_audio(first_stalling_connection)
        except (BrokenPipeError, ConnectionResetError, TimeoutError):
            self.log_event("connection=%d closed" % connection)

    def stream_audio(self, stall_after_seven_seconds: bool):
        audio = self.server.audio
        metadata = self.server.metadata
        position = 0
        in_block = 0
        started = time.monotonic()
        audio_started = started
        while True:
            now = time.monotonic()
            if stall_after_seven_seconds and now - audio_started >= 7.0:
                self.log_event("connection=1 silent-after=7s")
                # Keep the socket open. This is the silent-death mode.
                while time.monotonic() - started < 180.0:
                    time.sleep(1.0)
                return
            if position >= len(audio):
                position = 0
            amount = min(CHUNK, len(audio) - position, METAINT - in_block)
            self.wfile.write(audio[position:position + amount])
            self.wfile.flush()
            position += amount
            in_block += amount
            if in_block >= METAINT:
                self.wfile.write(metadata)
                self.wfile.flush()
                in_block = 0
            time.sleep(amount / float(BYTES_PER_SECOND))


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 18991
    EVENT_LOG.write_text("", encoding="utf-8")
    server = StallServer(("127.0.0.1", port), Handler)
    print("stall server listening on %d" % port, flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
