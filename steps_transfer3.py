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


def fake():
    print(subprocess.run(["bash", "fakespotify.sh"], capture_output=True, text=True))
    return subprocess.Popen(["python3", "-u", "fakespotify.py"], stdout=open(f"{OUT}/falso.txt", "w"), stderr=subprocess.STDOUT)


def offline(yes):
    sh(f"cmd connectivity airplane-mode {'enable' if yes else 'disable'}"); log("offline", yes, sh("cmd connectivity airplane-mode").strip())


# 1. A whole account, with the local stand-in, while the app is in the background
sh(f"am force-stop {PKG}"); server = fake(); time.sleep(4); launch(12); leave()
open_transfer("conta"); shot("transferir"); note("transferir"); tap("Entrar na minha conta do Spotify", wait=4)
if wait_for("Selecionar tudo", limit=60):
    tap("Selecionar tudo", wait=2); shot("escolher_tudo"); note("escolher_tudo")
    tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); shot("revisar"); note("revisar")
    tap("Iniciar importação", wait=1); allow("permissao"); sh("input keyevent 3"); time.sleep(1); shot("inicio")
    for i in range(8):
        saved(f"fundo_{i}"); time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
    launch(6); shot("volta"); saved("volta"); leave()
else:
    shot("sem_lista"); note("sem_lista")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])


def network():
    return " | ".join(l.strip()[:150] for l in sh("dumpsys connectivity").splitlines() if "Active default network" in l or ("NetworkAgentInfo" in l and "CONNECTED" in l))


def look(name):
    """The queue, the page and the notification at one moment."""
    log(name, network()); saved(name)
    if find("Downloads") is None or find("Biblioteca") is not None:
        leave(); nav("Biblioteca"); tap("Downloads", wait=4)
    shot(name); note(name)
    sh("cmd statusbar expand-notifications"); time.sleep(3); shot(name + "_aviso"); note(name + "_aviso"); sh("cmd statusbar collapse"); time.sleep(2)


# 2. The queue on mobile data, without a connection and back on Wi-Fi
look("fila_wifi")
sh("svc wifi disable"); time.sleep(14); look("fila_celular")
time.sleep(10); saved("fila_celular_depois")
offline(True); time.sleep(8); look("fila_sem_rede")
time.sleep(10); saved("fila_sem_rede_depois")
offline(False); sh("svc wifi enable"); time.sleep(25); look("fila_volta")
time.sleep(10); saved("fila_volta_depois")
sh("umount /system/etc/hosts"); adb("reverse", "--remove-all"); sh(f"am force-stop {PKG}")
for pid in ["1"] + sh("pidof zygote").split() + sh("pidof zygote64").split() + sh("pidof netd").split():
    sh(f"nsenter --mount=/proc/{pid}/ns/mnt -- umount /system/etc/hosts")
time.sleep(3); launch(12); leave()

# 3. A public link while YouTube Music refuses this address, until it answers again
open_transfer("link")
link = "https://open.spotify.com/playlist/37i9dQZF1DWTkIwO2HDifB"
log("typed", type_link(link))
if "mInputShown=true" in sh("dumpsys input_method"): back(wait=2)
tap("Iniciar importação", wait=3, tries=2)
if wait_for("Baixar para ouvir offline", limit=60):
    tap("Baixar para ouvir offline", wait=1); shot("destino"); tap("Iniciar importação", wait=1); time.sleep(20); shot("importando"); note("importando")
    start = time.time()
    while time.time() - start < 1320:
        time.sleep(20)
        bar = sh("dumpsys notification --noredact")
        texts_now = re.findall(r"android\.text=String \((.*?)\)\n", bar)
        log("import", int(time.time() - start), [t for t in texts_now if "Procurando" in t or "Aguardando o" in t or "importadas" in t or "Salvando" in t])
        if "channel=playlist_import " in bar: break
        if int(time.time() - start) in range(60, 85): shot("esperando"); note("esperando")
    saved("link_fim"); shot("link_depois"); note("link_depois"); leave(); nav("Biblioteca"); shot("biblioteca"); note("biblioteca")
else:
    shot("sem_destino"); note("sem_destino")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-1500000:])
