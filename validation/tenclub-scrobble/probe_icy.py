"""Read the first ICY StreamTitle from the public Ten Club stream without decoding audio."""
import re
import subprocess

URL = "https://radio.nugs.net/pearljam"
result = subprocess.run(
    [
        "curl", "-sS", "-L", "--max-time", "8",
        "-H", "Icy-MetaData: 1",
        "-H", "User-Agent: RadioDroidDesktop-metadata-check/1.0",
        URL,
    ],
    stdout=subprocess.PIPE,
    stderr=subprocess.PIPE,
    check=False,
)
match = re.search(rb"StreamTitle='([^']*)'", result.stdout)
if not match:
    raise SystemExit("no StreamTitle observed: " + result.stderr.decode("utf-8", "replace"))
print("url:", URL)
print("StreamTitle='" + match.group(1).decode("utf-8", "replace") + "';")
