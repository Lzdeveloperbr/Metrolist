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



def queue_page(name):
    """Opens the queue from the library and shows it with its notification."""
    if find("Downloads") is None or find("Biblioteca") is not None:
        leave(); nav("Biblioteca"); tap("Downloads", wait=4)
    shot(name); note(name)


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


# 1. What a share from Spotify opens, while YouTube Music still answers this address
shot("inicio"); note("inicio")
main = sh(f"cmd package resolve-activity --brief {PKG}").split()[-1]
sh(f"am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://open.spotify.com/track/7qiZfU4dY1lWllzX7mPBI3' -n {main}")
time.sleep(4); shot("link_1"); time.sleep(8); shot("link_2"); note("link_2")
if tap("Shape of You", exact=False, wait=4): shot("player"); note("player"); swipe_up(wait=3); shot("player_2"); back(); back()
leave(); nav("Pesquisar")
if type_link("https://open.spotify.com/album/2ANVost0y2y52ema1E9xAZ"):
    sh("input keyevent 66"); time.sleep(12); shot("link_album"); note("link_album")
leave(); nav("Pesquisar"); shot("pesquisar"); note("pesquisar"); f = field()
if f is not None: tap_xy(*center(f))
sh("input text 'anitta'"); time.sleep(3); shot("sugestoes"); note("sugestoes"); sh("input keyevent 66"); time.sleep(6); shot("resultados"); note("resultados")
if tap("Anitta", wait=6): shot("artista"); note("artista"); swipe_up(); shot("artista_2"); back()
back(); leave()

# 2. A Spotify account twice, with the local stand-in: the second time must not copy the playlists
sh(f"am force-stop {PKG}"); server = fake(); time.sleep(4); launch(12); leave()
for turn in ("primeira", "segunda"):
    open_transfer(turn); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
    if not wait_for("Selecionar tudo", limit=60): shot(turn + "_sem_lista"); note(turn + "_sem_lista"); break
    if turn == "primeira": tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3)
    else:
        for name in ("Festa", "Treino", "Thriller"): tap(name, wait=1)
        shot("segunda_escolha"); tap("Revisar (3)", wait=3)
    wait_for("Baixar para ouvir offline", limit=60); shot(turn + "_revisar"); note(turn + "_revisar")
    tap("Iniciar importação", wait=1)
    if turn == "primeira": allow("permissao")
    for i in range(40):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
        if i == 4 and turn == "primeira": queue_page("fila_no_inicio")
    saved(turn); leave(); nav("Biblioteca"); time.sleep(2); shot(turn + "_biblioteca"); note(turn + "_biblioteca")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])

# 3. YouTube refuses audio to this address, so the queue has to wait and try again
queue_page("fila_1"); bar("fila_1_aviso"); saved("fila_1")
for i in range(12):
    if find("O YouTube", exact=False) is not None: break
    time.sleep(10)
queue_page("fila_espera"); bar("fila_espera_aviso"); saved("fila_espera")
tap("Tentar novamente", wait=8); shot("fila_tentar"); saved("fila_tentar")

# 4. Android stops the queue in the background, and it goes on when the app opens
sh(f"am force-stop {PKG}"); time.sleep(2)
log("broadcast", sh(f"am broadcast -f 0x20 -n {PKG}/com.metrolist.android.playback.DownloadNotificationReceiver -a teste").strip()[-80:])
time.sleep(12); saved("fundo"); bar("fundo_aviso"); launch(10); saved("fundo_aberto"); queue_page("fila_aberto")

# 5. Downloads over Wi-Fi only
if settings("Armazenamento"):
    for _ in range(3):
        n = find("Baixar só no Wi-Fi")
        if n is not None and center(n)[1] < H * 0.85: break
        swipe_up(wait=1)
    shot("armazenamento"); note("armazenamento"); tap("Baixar só no Wi-Fi", wait=2); shot("armazenamento_ligado"); saved("so_wifi")
sh("svc wifi disable"); time.sleep(14); queue_page("fila_celular"); saved("fila_celular")

# 6. Without a connection
offline(True); leave(); nav("Início"); time.sleep(6); shot("sem_internet"); note("sem_internet")
tap("Você está sem internet", wait=4); shot("baixadas"); note("baixadas")
offline(False); sh("svc wifi enable"); time.sleep(15)

# 7. Icons, the page for links and the crash screen
if settings("Aparência"):
    for _ in range(4):
        if find("Ícone do aplicativo", "Ícone do app", exact=False) is not None: break
        swipe_up(wait=1)
    tap("Ícone do aplicativo", "Ícone do app", exact=False, wait=3); shot("icones")
    sh("input swipe 540 1500 540 1000 300"); time.sleep(1); shot("icones_2"); back()
sh("umount /system/etc/hosts"); adb("reverse", "--remove-all")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
sh(f"am crash {PKG}"); time.sleep(6); shot("falha"); note("falha"); swipe_up(); shot("falha_2")
tap("Reiniciar", wait=8); shot("reiniciado")
open(f"{OUT}/crash.txt", "a").write("\n==== depois do am crash\n" + sh("logcat -d -b crash", timeout=60)[-6000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-1800000:])
