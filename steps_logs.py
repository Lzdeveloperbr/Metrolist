log("device", sh("getprop ro.product.cpu.abilist").strip())
adb("root"); time.sleep(4); adb("wait-for-device")
sh("setprop persist.sys.locale pt-BR; settings put system system_locales pt-BR; setprop persist.sys.timezone America/Sao_Paulo")
sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
sh("stop; sleep 2; start"); time.sleep(10)
for _ in range(90):
    if sh("getprop sys.boot_completed").strip() == "1" and "mCurrentFocus" in sh("dumpsys window | grep mCurrentFocus"):
        break
    time.sleep(2)
time.sleep(8)
sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent 82")
sh("setprop persist.sys.timezone America/Sao_Paulo")
sh("logcat -c")
LIVE = subprocess.Popen(["adb", "logcat", "-v", "time"], stdout=open(f"{OUT}/live.txt", "wb"), stderr=subprocess.STDOUT)
W, H = map(int, re.findall(r"\d+", sh("wm size"))[:2])


def launch(wait=8):
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(wait)


def onboard():
    for label in ("Iniciar configuração", "Sim", "Continuar", "Continuar", "Finalizar"):
        if not tap(label, wait=3, tries=3):
            note("parado"); shot("parado")
    time.sleep(12)




def nav(label, wait=3):
    """Taps the entry of the bottom bar, not a button with the same name higher up."""
    c = [center(n) for n in nodes() if label in ((n.get("text") or "").strip(), (n.get("content-desc") or "").strip())]
    c = [p for p in c if p[1] > H * 0.88]
    if not c: log("no nav", label); return False
    tap_xy(*max(c, key=lambda p: p[1]), wait=wait); return True



import collections, io, json, sqlite3, tarfile


def saved(name):
    """Writes down the services, notifications, playlists and download queue at this moment."""
    raw = adb("exec-out", f"tar -C /data/data/{PKG} -cf - databases files/datastore 2>/dev/null", binary=True, timeout=120)
    lines = [f"== {name}"]
    lines += [l.strip()[:420] for l in sh(f"dumpsys activity services {PKG}").splitlines()
              if re.search(r"\* ServiceRecord|isForeground=|nfoAllowStart|allowStartForeground=", l)]
    lines += ["  aviso: " + l.strip()[:200] for l in sh("dumpsys notification --noredact").splitlines()
              if re.search(r"NotificationRecord\(.*" + PKG + r"|android\.(title|text)=", l)][:24]
    try:
        with tarfile.open(fileobj=io.BytesIO(raw)) as t:
            t.extractall("dados", filter="data")
        db = sqlite3.connect("dados/databases/song.db")
        for row in db.execute("SELECT p.id, p.name, p.isLocal, COUNT(m.songId) FROM playlist p LEFT JOIN playlist_song_map m ON m.playlistId = p.id GROUP BY p.id"):
            lines.append(f"  playlist: {row}")
        db.close()
        prefs = open("dados/files/datastore/settings.preferences_pb", "rb").read().decode("utf-8", "replace")
        at = prefs.find('[{"song":')
        queue = json.JSONDecoder().raw_decode(prefs[at:])[0] if at >= 0 else []
        lines.append(f"  fila: {len(queue)} {dict(collections.Counter(q.get('state', 'QUEUED') for q in queue))}")
        for q in queue[:30]:
            s = q["song"]
            artists = ", ".join(a["name"] for a in s.get("artists", []))
            lines.append(f"    {q.get('state', 'QUEUED')} | {s['title']} | {artists} | {q.get('playlistIds')} | {q.get('requestedSeparately')} | {(q.get('lastError') or '')[:110]}")
        kept = re.search(r'\["(?:LP|PL)[^\]]*\]', prefs)
        lines.append(f"  playlists baixadas: {kept[0] if kept else None}")
    except Exception as e:
        lines.append(f"  erro ao ler: {e!r}")
    with open(f"{OUT}/estado.txt", "a", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    log("saved", name)


def field():
    return next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)


def wait_for(*labels, limit=60, exact=True):
    end = time.time() + limit
    while time.time() < end:
        if find(*labels, exact=exact) is not None: return True
        time.sleep(1.5)
    log("never came", labels); return False


def open_transfer(name):
    nav("Biblioteca"); tap("Nova playlist", wait=2, tries=3); shot(name + "_menu"); note(name + "_menu")
    tap("Transferir do Spotify", wait=4, tries=2)


log("install", adb("install", "-r", "-g", "app.apk", timeout=240).strip()); launch(12); onboard()
sh(f"pm revoke {PKG} android.permission.POST_NOTIFICATIONS"); time.sleep(2); launch(10)


def type_link(link):
    """Types into the field until it holds the whole link."""
    for _ in range(4):
        f = field()
        if f is None: return False
        if (f.get("text") or "") == link: return True
        tap_xy(*center(f), wait=1)
        sh("input keyevent 123; input keyevent --longpress " + " ".join(["67"] * 80))
        for at in range(0, len(link), 12): sh(f"input text '{link[at:at + 12]}'"); time.sleep(0.4)
        time.sleep(1.5)
    return (field().get("text") or "") == link


def leave():
    """Goes back until the bottom bar shows."""
    for _ in range(5):
        if any((n.get("text") or n.get("content-desc") or "").strip() == "Biblioteca" and center(n)[1] > H * 0.88 for n in nodes()): return
        back(wait=2)


def allow(name):
    if wait_for("Permitir", limit=12): shot(name); tap("Permitir", wait=1); return True
    note(name); shot(name + "_sem"); return False


def type_link(link):
    """Types into the field until it holds the whole link."""
    for _ in range(4):
        f = field()
        if f is None: return False
        if (f.get("text") or "") == link: return True
        tap_xy(*center(f), wait=1)
        sh("input keyevent 123; input keyevent --longpress " + " ".join(["67"] * 80))
        for at in range(0, len(link), 12): sh(f"input text '{link[at:at + 12]}'"); time.sleep(0.4)
        time.sleep(1.5)
    return (field().get("text") or "") == link


def leave():
    """Goes back until the bottom bar shows."""
    for _ in range(5):
        if any((n.get("text") or n.get("content-desc") or "").strip() == "Biblioteca" and center(n)[1] > H * 0.88 for n in nodes()): return
        back(wait=2)


def allow(name):
    if wait_for("Permitir", limit=12): shot(name); tap("Permitir", wait=1); return True
    note(name); shot(name + "_sem"); return False



def unlock_logs():
    """Turns on the developer page, which holds the log of failed requests."""
    sh(f"am force-stop {PKG}"); time.sleep(1)
    path = f"/data/data/{PKG}/files/datastore/settings.preferences_pb"
    key = b"devtoolsUnlocked"
    entry = b"\x0a" + bytes([len(key)]) + key + b"\x12\x02\x08\x01"
    data = adb("exec-out", "cat", path, binary=True) + b"\x0a" + bytes([len(entry)]) + entry
    open("prefs.pb", "wb").write(data)
    adb("push", "prefs.pb", "/data/local/tmp/prefs.pb"); sh(f"cat /data/local/tmp/prefs.pb > {path}")
    launch(10)


def logs(name):
    leave(); nav("Biblioteca")
    if not tap("Devtools", "Ferramentas do desenvolvedor", "Ferramentas de desenvolvedor", "Developer tools", wait=4, exact=False):
        note(name + "_sem_botao"); shot(name + "_sem_botao"); return
    seen = []
    for i in range(14):
        for x in texts():
            if x not in seen: seen.append(x)
        if i == 0: shot(name)
        sh("input swipe 540 1800 540 500 300"); time.sleep(1)
    shot(name + "_fim")
    with open(f"{OUT}/registro.txt", "a", encoding="utf-8") as f: f.write(f"== {name}\n" + "\n".join(seen) + "\n")
    leave()


unlock_logs()
for name, link in (("funk", "37i9dQZF1DWTkIwO2HDifB"), ("anos80", "37i9dQZF1DX4UtSsGT1Sbe")):
    nav("Biblioteca"); tap("Nova playlist", wait=2, tries=3); tap("Transferir do Spotify", wait=4, tries=2)
    log("typed", type_link("https://open.spotify.com/playlist/" + link))
    if "mInputShown=true" in sh("dumpsys input_method"): back(wait=2)
    tap("Iniciar importação", wait=3, tries=2); wait_for("Baixar para ouvir offline", limit=60)
    tap("Baixar para ouvir offline", wait=1)
    tap("Iniciar importação", wait=2)
    for i in range(40):
        time.sleep(4)
        if find("Procurando músicas", "Salvando na biblioteca", "Lendo a playlist", exact=False) is None: break
    shot(name + "_fim"); note(name + "_fim"); saved(name); logs(name)
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-300000:])
