SMALL = True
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
if SMALL: sh("wm size 720x1600; wm density 320"); time.sleep(3)
W, H = map(int, re.findall(r"\d+", sh("wm size"))[-2:])
log("tela", W, H)


def swipe(x1, y1, x2, y2, ms=400):
    """Takes parts of the screen, so that it works on any size."""
    sh(f"input swipe {int(W * x1)} {int(H * y1)} {int(W * x2)} {int(H * y2)} {ms}")


def swipe_up(wait=1.5):
    swipe(0.5, 0.71, 0.5, 0.29); time.sleep(wait)


def launch(wait=8):
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(wait)


def onboard():
    for label in ("Iniciar configuração", "Sim", "Continuar", "Continuar", "Finalizar"):
        if label == "Finalizar": shot("configuracao_fim"); note("configuracao_fim")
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
    raw = adb("exec-out", f"tar -C /data/data/{PKG} -cf - databases files no_backup shared_prefs 2>/dev/null", binary=True, timeout=120)
    lines = [f"== {name}"]
    lines += [l.strip()[:420] for l in sh(f"dumpsys activity services {PKG}").splitlines()
              if re.search(r"\* ServiceRecord|isForeground=|nfoAllowStart|allowStartForeground=", l)]
    lines += ["  acordado: " + l.strip()[:160] for l in sh("dumpsys power").splitlines() if "Metrolist:" in l and "PARTIAL" in l]
    lines += ["  aviso: " + l.strip()[:200] for l in sh("dumpsys notification --noredact").splitlines()
              if re.search(r"NotificationRecord\(.*" + PKG + r"|android\.(title|text)=", l)][:24]
    try:
        with tarfile.open(fileobj=io.BytesIO(raw)) as t:
            t.extractall("dados", filter="data")
        db = sqlite3.connect("dados/databases/song.db")
        for row in db.execute("SELECT p.id, p.name, p.isLocal, COUNT(m.songId) FROM playlist p LEFT JOIN playlist_song_map m ON m.playlistId = p.id GROUP BY p.id"):
            lines.append(f"  playlist: {row}")
        db.close()
        prefs, queue = "", []
        for folder, _, names in os.walk("dados"):
            for f in names:
                if f.startswith("song.db"): continue
                data = open(os.path.join(folder, f), "rb").read()
                if len(data) > 8_000_000: continue
                text = data.decode("utf-8", "replace")
                prefs += text if f.endswith("preferences_pb") else ""
                at = text.find('[{"song":')
                if at >= 0: queue = json.JSONDecoder().raw_decode(text[at:])[0]
        lines.append(f"  fila: {len(queue)} {dict(collections.Counter(q.get('state', 'QUEUED') for q in queue))}")
        for q in queue[:30]:
            s = q["song"]
            artists = ", ".join(a["name"] for a in s.get("artists", []))
            lines.append(f"    {q.get('state', 'QUEUED')} | {s['title'][:40]} | tentativas {q.get('attemptCount', 0)} | espera {q.get('retryAt')} | interrompida {q.get('interrupted')} | wifi {q.get('wifiOnly')} | {(q.get('lastError') or '')[:60]}")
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


def fake():
    print(subprocess.run(["bash", "fakespotify.sh"], capture_output=True, text=True))
    return subprocess.Popen(["python3", "-u", "fakespotify.py"], stdout=open(f"{OUT}/falso.txt", "w"), stderr=subprocess.STDOUT)


def offline(yes):
    sh(f"cmd connectivity airplane-mode {'enable' if yes else 'disable'}"); log("offline", yes, sh("cmd connectivity airplane-mode").strip())



def queue_page(name):
    leave(); nav("Biblioteca"); tap("Downloads", wait=4); shot(name); note(name)


def pid():
    return (sh(f"pidof {PKG}").split() or [""])[0]


def playing(name):
    """Writes down what the media session says."""
    text = sh("dumpsys media_session")
    states = [l.strip()[:200] for l in text.splitlines() if "state=PlaybackState" in l or "metadata:" in l]
    log("sessao", name, states[:4])
    return any("PLAYING" in l for l in states)


def plant(playlist, sound_file=None, liked=False):
    """Stands in for finished downloads, because YouTube gives no audio to this address."""
    home = f"/data/data/{PKG}"
    sh(f"am force-stop {PKG}"); time.sleep(2)
    os.makedirs("db", exist_ok=True)
    for f in sh(f"ls {home}/databases").split():
        if f.startswith("song.db"): adb("pull", f"{home}/databases/{f}", f"db/{f}")
    db = sqlite3.connect("db/song.db")
    rows = db.execute("SELECT s.id, s.title, s.thumbnailUrl, s.albumName, p.createdAt FROM playlist_song_map m JOIN song s ON s.id = m.songId "
                      "JOIN playlist p ON p.id = m.playlistId WHERE p.name = ? ORDER BY m.position", (playlist,)).fetchall()
    sh(f"mkdir -p {home}/files/downloads")
    now = int(time.time() * 1000)
    for i, (song, title, cover, album, date) in enumerate(rows):
        sound = sound_file or ("som/curta.opus" if i == 0 else "som/longa.m4a")
        target = f"{home}/files/downloads/teste{i}{os.path.splitext(sound)[1]}"
        adb("push", sound, target)
        artist = db.execute("SELECT a.name FROM song_artist_map m JOIN artist a ON a.id = m.artistId WHERE m.songId = ? ORDER BY m.position", (song,)).fetchone()
        db.execute("INSERT OR REPLACE INTO cached_audio (songId, title, artist, album, thumbnailUrl, filePath, mimeType, fileSize, cachedAt, lastAccessedAt, cacheLocation, kind) "
                   "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DOWNLOAD_INTERNAL', 'DOWNLOAD')",
                   (song, title, artist[0] if artist else "", album, cover, target, "audio/ogg" if sound.endswith("opus") else "audio/mp4", os.path.getsize(sound), now + i, now + i))
        db.execute("UPDATE song SET isDownloaded = 1, dateDownload = ? WHERE id = ?", (date, song))
        if liked: db.execute("UPDATE song SET liked = 1, likedDate = ? WHERE id = ?", (date, song))
    db.commit(); db.execute("PRAGMA wal_checkpoint(TRUNCATE)"); db.close()
    log("plantadas", len(rows), adb("push", "db/song.db", f"{home}/databases/song.db").strip()[-80:])
    sh(f"rm -f {home}/databases/song.db-wal {home}/databases/song.db-shm; chown -R $(stat -c %u:%g {home}/databases) {home}/databases {home}/files/downloads; restorecon -R {home}")


def finish():
    """Keeps the log lines of the app only."""
    LIVE.terminate(); time.sleep(1)
    lines = open(f"{OUT}/live.txt", encoding="utf-8", errors="replace").read().splitlines()
    pids = set(re.findall(r"Start proc (\d+):" + re.escape(PKG), "\n".join(lines))) | {pid()}
    kept = [l[:600] for l in lines if (m := re.search(r"\(\s*(\d+)\):", l)) and (m[1] in pids or PKG in l) and "uiautomator" not in l]
    open(f"{OUT}/live.txt", "w", encoding="utf-8").write("\n".join(kept)[-4_000_000:])


def bar(name):
    sh("cmd statusbar expand-notifications"); time.sleep(3); shot(name); note(name); sh("cmd statusbar collapse"); time.sleep(2)


def settings(page):
    leave(); nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=3)
    for _ in range(6):
        n = find(page)
        if n is not None and center(n)[1] < H * 0.86:
            tap_xy(*center(n), wait=4); return True
        swipe_up(wait=0.8)
    log("no page", page); return False



import threading


def ver(): return sh(f"dumpsys package {PKG} | grep -m1 versionName").strip()


def limit(name):
    r = subprocess.run("curl -sS -D - -o /dev/null 'https://api.github.com/repos/Lzdeveloperbr/Metrolist/releases?per_page=50'; curl -sS https://api.ipify.org", shell=True, capture_output=True, text=True).stdout
    log("github", name, re.findall(r"HTTP/2 \d+|x-ratelimit-(?:remaining|used): \d+", r), r.strip().splitlines()[-1][-20:] if r.strip() else "")
    log("ip do emulador", sh("toybox nc -w 5 api.ipify.org 80 < /dev/null; echo").strip()[:40])


def names(name):
    """Which servers the phone asked for, from the greeting of each connection."""
    sh("pkill tcpdump"); time.sleep(1); adb("pull", f"/data/local/tmp/{name}.pcap", f"{name}.pcap")
    try: d = open(f"{name}.pcap", "rb").read()
    except OSError as e: log("sem pcap", e); return
    log("servidores", name, collections.Counter(m.decode() for m in re.findall(rb"[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|org|net|io)\b", d) if b"github" in m or b"youtube" in m).most_common(12), len(d))


def watch(name):
    subprocess.Popen(["adb", "shell", f"tcpdump -i any -s 700 -w /data/local/tmp/{name}.pcap 'tcp port 443 or udp port 443 or udp port 53'"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1.5)


def updates(name):
    leave(); nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=3)
    for _ in range(8):
        n = find("Atualizações")
        if n is not None and center(n)[1] < H * 0.84: tap_xy(*center(n), wait=4); break
        swipe_up(wait=0.6)
    tap("Atualização do app", wait=5); shot(name); note(name)


def try_it(name, apk):
    watch(name); limit(name + " antes"); log("install", adb("install", "-r", "-g", apk, timeout=240).strip(), ver()); launch(12); onboard(); time.sleep(12); shot(name + "_inicio"); note(name + "_inicio")
    log(name, "aviso", find("está disponível", exact=False) is not None); limit(name + " depois do inicio")
    if find("Agora não") is not None: tap("Agora não", wait=2)
    updates(name + "_pagina")
    for turn in range(3):
        if find("Tentar novamente") is None: break
        tap("Tentar novamente", wait=9); shot(f"{name}_tentativa_{turn}"); log(name, "tentativa", turn, texts()[:3])
    limit(name + " no fim"); names(name)


log("tcpdump", sh("which tcpdump").strip())
try_it("nova", "app.apk")
leave(); nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=3); tap("Buscar configurações", exact=False, wait=3); f = field()
if f is not None: tap_xy(*center(f), wait=1); sh("input text registro"); time.sleep(3); shot("busca_registro"); note("busca_registro"); back(wait=1)
if tap("Registro de eventos", "Registro", exact=False, wait=5): shot("registro"); note("registro"); swipe_up(); shot("registro_2"); note("registro_2")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("uninstall", adb("uninstall", PKG).strip()); time.sleep(3); try_it("velha", "old/Batuque.apk")
finish(); log("done")
