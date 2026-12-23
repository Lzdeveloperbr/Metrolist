"""Drives the app with adb and saves a screenshot after each step."""
import re, subprocess, sys, time, os
import xml.etree.ElementTree as ET

PKG = "com.lzdeveloper.batuque"
OUT = "out"
os.makedirs(OUT, exist_ok=True)
T0 = time.time()


def log(*a):
    print(f"[{time.time() - T0:6.1f}]", *a, flush=True)


def adb(*args, timeout=60, binary=False):
    try:
        r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        log("timeout", args)
        return b"" if binary else ""
    return r.stdout if binary else r.stdout.decode(errors="replace")


def sh(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)


N = [0]


def shot(name):
    N[0] += 1
    data = adb("exec-out", "screencap", "-p", binary=True)
    with open(f"{OUT}/{N[0]:02d}_{name}.png", "wb") as f:
        f.write(data)
    log("shot", name, len(data))


def nodes():
    for _ in range(4):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", timeout=40)
        xml = adb("exec-out", "cat", "/sdcard/u.xml")
        if "<hierarchy" in xml:
            try:
                return list(ET.fromstring(xml[xml.index("<"):]).iter("node"))
            except ET.ParseError:
                pass
        time.sleep(1)
    log("no ui dump")
    return []


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(*labels, exact=True, ns=None):
    ns = nodes() if ns is None else ns
    for label in labels:
        for n in ns:
            for a in ("text", "content-desc"):
                v = (n.get(a) or "").strip()
                if v and (v == label if exact else label.lower() in v.lower()):
                    return n
    return None


def tap(*labels, exact=True, wait=2.0, tries=1):
    for i in range(tries):
        n = find(*labels, exact=exact)
        if n is not None:
            x, y = center(n)
            sh(f"input tap {x} {y}")
            log("tap", labels[0], x, y)
            time.sleep(wait)
            return True
        time.sleep(1.5)
    log("NOT FOUND", labels)
    return False


def tap_xy(x, y, wait=2.0):
    sh(f"input tap {x} {y}")
    time.sleep(wait)


def swipe_up(wait=1.5):
    sh("input swipe 540 1700 540 700 400")
    time.sleep(wait)


def back(wait=1.5):
    sh("input keyevent 4")
    time.sleep(wait)


def texts():
    seen = []
    for n in nodes():
        for a in ("text", "content-desc"):
            v = (n.get(a) or "").strip()
            if v and v not in seen:
                seen.append(v)
    return seen


def note(name):
    with open(f"{OUT}/texts.txt", "a") as f:
        f.write(f"== {name}\n" + "\n".join(texts()) + "\n")


exec(open("steps.py").read())
