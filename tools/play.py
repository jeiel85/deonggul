"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The vines drawn are read back from the app's own save, so a drag that only looks right does not pass.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.deonggul.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False):
    r = subprocess.run(["adb", *a], capture_output=True, check=True).stdout
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def vines(): m = re.search(r'name="log">([^<]*)<', save()); return [[int(c) for c in v.split(",") if c] for v in m[1].split(";")] if m and m[1] else []
def number(): m = re.search(r'name="trellis" value="(\d+)"', save()); return int(m[1]) if m else 1
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what):
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok: shot("failed"); raise SystemExit(what)
BULB = "한 줄기 이어 주기"; W = 1080; bar, gap = 60 * D, 20 * D; top, low = 128, 63
def measure(xml):
    """Where things are is taken from the game's own screen: the bars of the emulator are not always there, and then everything lies a little lower."""
    global top, low, H, bulb, again
    b = re.search(rf'content-desc="{BULB}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml); t = re.search(r'text="\d+번째 [^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if b and t and abs((int(b[1]) + int(b[3])) / 2 - (W - 40 * D)) < 4:
        low = round(2400 - 30 * D - (int(b[2]) + int(b[4])) / 2); top = round((int(t[2]) + int(t[4])) / 2 - 30 * D)
    H = 2400 - top - low; bulb = (W - 16 * D - 24 * D, 2400 - low - 30 * D); again = (bulb[0] - 48 * D, bulb[1])
    print("bars", top, low, flush=True)
def start(trellis=None):
    sh(f"am force-stop {PKG}")
    if trellis:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><int name="trellis" value="{trellis}" /></map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.deonggul.ui.MainActivity"); began = time.time()
    while "번째 울타리" not in screen():
        if time.time() - began > 40: check(False, "the game came up")
    time.sleep(1); measure(screen())

adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
start()

WIDE, TALL = 5, 5   # the first trellises
def cell(c):
    """The middle of a cell of the first trellises: the same arithmetic as the screen's."""
    y0, y1 = bar + gap, H - 210 * D; side = min((W - 2 * gap) / WIDE, (y1 - y0) / TALL, 80 * D)
    return W / 2 + (c % WIDE - (WIDE - 1) / 2) * side, top + (y0 + y1) / 2 + (c // WIDE - (TALL - 1) / 2) * side
def corners(cells):
    """The cells where a vine starts, turns and ends."""
    return [cells[0]] + [b for a, b, c in zip(cells, cells[1:], cells[2:]) if b - a != c - b] + [cells[-1]]
def lead(cells):
    """Draws a vine through [cells] with one stroke for every straight run: each begins on the tip the last one left."""
    turns = corners(cells)
    for a, b in zip(turns, turns[1:]): drag(cell(a), cell(b), 160 + 110 * (abs(a - b) // WIDE + abs(a - b) % WIDE))
def beside(a, b): return abs(a - b) == WIDE or (abs(a - b) == 1 and a // WIDE == b // WIDE)

shot("1-start")
tap(bulb); first = vines(); drawn = [i for i, v in enumerate(first) if v]
check(len(drawn) == 1 and len(first[drawn[0]]) >= 3, "help drew one vine from flower to flower")
k = drawn[0]; stem = first[k]
tap(again); check(vines() == first, "one tap on the button to clear only asks")
tap(again); check(not any(vines()), "a second tap cleared the trellis")
lead(stem); check(vines()[k] == stem and sum(map(len, vines())) == len(stem), f"the same vine was drawn by dragging, round {len(corners(stem)) - 2} corners")
shot("2-drawing")
tap(cell(stem[1])); check(vines()[k] == stem[:2], "a tap on a vine cut it back to there")
drag(cell(stem[1]), cell(stem[0])); check(vines()[k] == stem[:1], "dragged back along itself, it was taken back")
drag(cell(stem[1]), cell(stem[2])); check(vines()[k] == stem[:1], "a drag that starts on a bare cell draws nothing")
lead(stem); mine = vines(); check(mine[k] == stem, "and it was drawn again")
start(); check(vines() == mine, "the vines are still there after a restart")
for _ in range(14):
    if "다음 울타리로" in screen(): break
    tap(bulb)  # never a tap more: the button to the next trellis comes up under the bulb
check("다음 울타리로" in screen(), "help covered the whole first trellis")
right = vines(); check(sorted(c for v in right for c in v) == list(range(WIDE * TALL)), "every cell lies on a vine")
time.sleep(3); shot("3-done")

# A vine drawn across another cuts it off: a flower beside the middle of another pair's vine, if this trellis has one.
start(1)
cross = next(((a, b, f, n) for a, va in enumerate(right) for b, vb in enumerate(right) if a != b for f in (vb[0], vb[-1]) for n in va[1:-1] if beside(f, n)), None)
if cross:
    a, b, f, n = cross; lead(right[a]); drag(cell(f), cell(n)); now = vines()
    check(now[b] == [f, n] and now[a] == right[a][:right[a].index(n)], "a vine drawn across another cut that one off there")
    shot("crossing"); tap(again); tap(again); check(not any(vines()), "the trellis was cleared again")
else: print("no flower lies beside another vine on this trellis: crossing is left to the unit tests", flush=True)
# The whole trellis by dragging alone.
for v in right: lead(v)
check(vines() == right and "다음 울타리로" in screen(), f"the first trellis was covered by dragging {len(right)} vines")
tap((540, 2400 - low - 24 * D - 28 * D)); time.sleep(1.5); check(number() == 2, "the next trellis came")

for n in (2, 7, 12, 16, 22, 28):
    start(n)
    for _ in range(3): tap(bulb)
    shot(f"trellis-{n:02d}")
start(14); tap((1080 - 8 * D - 24 * D, top + 30 * D)); time.sleep(6); shot("4-album")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(21); shot(f"size-{size}")
    w, h = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5)): drag((x * w, y * h), (.3 * w, .4 * h))
sh("wm size reset"); time.sleep(3); start(23)
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 45 --pct-motion 45 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
sh("cmd statusbar collapse")  # the monkey sometimes leaves the shade of the system open over the game
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Deonggul:W")[-300:])
adb("install", "-r", RELEASE); sh("am start -W -n com.jeiel85.deonggul/.ui.MainActivity"); time.sleep(4)
check("com.jeiel85.deonggul/" in sh("dumpsys activity activities | grep topResumed"), "the shrunk release build runs"); shot("5-release")
