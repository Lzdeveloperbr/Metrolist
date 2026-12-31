SMALL = True
exec(open("steps_base.py").read())

MIDNIGHT = 1798772400  # 2027-01-01 00:00 in São Paulo
OFFSET = [0.0]


def clock(text):
    """Takes MMDDhhmmYYYY.ss on the clock of São Paulo."""
    sh("settings put global auto_time 0"); sh(f"date {text}")
    before = time.time(); device = float(sh("date +%s.%N").strip()); OFFSET[0] = device - (before + time.time()) / 2
    log("relogio", sh("date").strip())


def left():
    return MIDNIGHT - OFFSET[0] - time.time()


def until(second):
    """Waits for a second of the new year. The old one has negative seconds."""
    time.sleep(max(0.0, left() + second)); log("segundo", second, round(-left(), 2))


def motion(yes):
    """The page never rests while fireworks move, and then nothing can be read."""
    sh(f"settings put global animator_duration_scale {1 if yes else 0}"); time.sleep(1)


def position(name):
    """Which second of the song falls on midnight."""
    lines = sh("date +%s.%N; cat /proc/uptime; dumpsys media_session | grep 'state=PlaybackState'").splitlines()
    for line in lines[2:]:
        m = re.search(r"state=(\w+)\(?\d*\)?, position=(\d+).*?speed=([\d.]+), updated=(\d+)", line)
        if m:
            speed = float(m[3]) if "PLAYING" in m[1] else 0.0
            at = (int(m[2]) + (float(lines[1].split()[0]) * 1000 - int(m[4])) * speed) / 1000
            log("posicao", name, m[1], round(at, 2), "na meia-noite", round(at + (MIDNIGHT - float(lines[0])) * speed, 2)); return
    log("posicao", name, lines[2:4])


def transfer(turn):
    open_transfer(turn); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
    if not wait_for("Selecionar tudo", limit=60): shot(turn + "_sem_lista"); note(turn + "_sem_lista"); return
    time.sleep(2); tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); shot(turn + "_revisao")
    tap("Iniciar importação", wait=1); allow(turn + "_permissao")
    for _ in range(20):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
    saved(turn); leave()


def rows():
    db = sqlite3.connect("db/song.db"); r = db.execute("SELECT id, title FROM song").fetchall(); db.close(); return r


ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"


def invite(name, ids):
    """The same text that the app of someone else would send."""
    import base64
    data = bytes([1, len(name.encode())]) + name.encode() + bytes([len(ids)]) + b"".join(base64.urlsafe_b64decode(i + "=") for i in ids)
    low = high = 0
    for b in data: low = (low + b) % 255; high = (high + low) % 255
    data += bytes([high, low]); bits = "".join(f"{b:08b}" for b in data); bits += "0" * (-len(bits) % 5)
    return "LANFY" + "".join(ALPHABET[int(bits[i:i + 5], 2)] for i in range(0, len(bits), 5))


def crash(name):
    open(f"{OUT}/crash.txt", "a").write(f"== {name}\n" + sh("logcat -d -b crash", timeout=60)[-30000:]); sh("logcat -b crash -c")


assert invite("Alan", ["dQw4w9WgXcQ", "_-aZ09_-bYk", "kJQP7kiw5Fk"]) == "LANFYAECEC3DBNYBXKDBYYPK2AXOE77TJTU677ZWYTEEUB7XERMHELEGSA"

# 1. A library with songs that play, and one playlist with two songs twice
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
transfer("primeira"); server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])


def repeat():
    """Puts the first two songs of the playlist at its end again."""
    home = f"/data/data/{PKG}"; sh(f"am force-stop {PKG}"); time.sleep(2)
    for f in sh(f"ls {home}/databases").split():
        if f.startswith("song.db"): adb("pull", f"{home}/databases/{f}", f"db/{f}")
    db = sqlite3.connect("db/song.db"); p = db.execute("SELECT id FROM playlist WHERE name = 'Festa'").fetchone()[0]
    old = db.execute("SELECT songId FROM playlist_song_map WHERE playlistId = ? ORDER BY position", (p,)).fetchall()
    for n, (song,) in enumerate(old[:2]): db.execute("INSERT INTO playlist_song_map (playlistId, songId, position) VALUES (?, ?, ?)", (p, song, len(old) + n))
    db.commit(); db.execute("PRAGMA wal_checkpoint(TRUNCATE)"); db.close(); adb("push", "db/song.db", f"{home}/databases/song.db")
    sh(f"rm -f {home}/databases/song.db-wal {home}/databases/song.db-shm; chown -R $(stat -c %u:%g {home}/databases) {home}/databases; restorecon -R {home}/databases")


def menu(*labels, wait=3):
    """Taps an entry of an open sheet, further down if needed."""
    for _ in range(4):
        n = find(*labels)
        if n is not None and center(n)[1] < H * 0.97: tap_xy(*center(n), wait=wait); log("menu", labels[0]); return True
        swipe(0.5, 0.8, 0.5, 0.45); time.sleep(1.2)
    log("NOT IN MENU", labels); shot("menu_sem_" + labels[0].replace(" ", "_")); note("menu_sem_" + labels[0]); return False


def player(name=None):
    """Opens the player from the small one above the bottom bar."""
    for _ in range(3):
        if find("Recolher") is not None: break
        tap_xy(int(W * 0.30), int(H * 0.835 if find("Biblioteca") is not None else H * 0.905), wait=4)
    if name: shot(name); note(name)


def player_menu():
    player(); return tap("Mais opções", wait=3)


plant("Festa", "som/voz.m4a", liked=True); repeat(); motion(False); launch(14); leave(); nav("Início"); time.sleep(2); shot("inicio"); crash("biblioteca")

# 2. The same song twice in a playlist
tap("Festa", wait=5); shot("festa"); note("festa"); tap_xy(int(W * 0.932), int(H * 0.093), wait=3); shot("festa_menu"); note("festa_menu")
if menu("Remover repetidas"):
    shot("repetidas"); note("repetidas"); tap("Remover", "Remover repetidas", wait=4); shot("repetidas_depois"); note("repetidas_depois")
    tap_xy(int(W * 0.932), int(H * 0.093), wait=3)
    if menu("Remover repetidas"): shot("repetidas_nenhuma"); note("repetidas_nenhuma"); tap("OK", "Fechar", wait=2)
saved("sem repetidas"); crash("repetidas")

# 3. Sound effects and the car mode
leave(); nav("Início"); tap("Festa", wait=5); tap("Tocar tudo", wait=8); playing("festa"); shot("festa_tocando"); note("festa_tocando"); player("player")
if player_menu():
    shot("player_menu"); note("player_menu")
    if menu("Efeitos de som"):
        shot("efeitos"); note("efeitos")
        for label in ("Slowed + reverb", "Áudio 8D", "Show ao vivo", "Grave turbinado", "Acelerada (sped up)"):
            if tap(label, wait=4): playing(label); position(label)
        shot("efeitos_ligado"); note("efeitos_ligado"); tap("Original", wait=4); playing("original"); position("original")
    back(); back()
player()
if player_menu():
    shot("player_menu_2")
    if menu("Modo carro", wait=5):
        shot("carro"); note("carro"); tap("Próxima", "Próximo", wait=5); playing("carro proxima"); shot("carro_proxima")
        if tap("Locutor de rádio", exact=False, wait=3): shot("carro_locutor"); tap("Próxima", "Próximo", wait=8); playing("carro locutor"); shot("carro_locutor_2"); note("carro_locutor_2")
        sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(5); shot("carro_deitado"); note("carro_deitado")
        sh("settings put system user_rotation 0"); time.sleep(4); shot("carro_em_pe"); back(wait=3); shot("carro_voltar")
crash("efeitos e carro")
player()
if tap("Letras", "Letra", wait=6):
    shot("letra"); note("letra")
    if tap("Karaokê", exact=False, wait=3): shot("karaoke"); playing("karaoke"); time.sleep(4); playing("karaoke seguindo"); tap("Karaokê", exact=False, wait=2)
leave()

# 4. Mix and its editor
nav("Início"); tap("Festa", wait=5)
if tap("Mix", exact=False, wait=5): shot("mix"); note("mix")
if tap("Editar a transição", "Auto", "Automático", exact=False, wait=5): shot("mix_editor"); note("mix_editor"); back(); shot("mix_editor_voltar")
if tap("Tocar tudo", wait=8): playing("mix"); shot("mix_tocando")
crash("mix")

# 5. The quiz for two on a small phone
leave(); nav("Início"); tap("Perfil", wait=3)
if find("Qual é a música?") is None: swipe_up()
if tap("Qual é a música?", wait=4):
    tap("Em dupla", wait=2); shot("quiz_dupla"); tap("Jogar", wait=2)
    if wait_for("Que música é esta?", limit=40):
        time.sleep(2); shot("quiz_dupla_pergunta"); note("quiz_dupla_pergunta"); known = {t for _, t in rows()}
        options = [n for n in nodes() if (n.get("text") or "") in known and center(n)[1] > H * 0.4]
        if options: tap_xy(*center(options[0]), wait=3); shot("quiz_dupla_resposta"); note("quiz_dupla_resposta")
crash("quiz")

# 6. The new settings
for page in ("Acessibilidade", "Widgets", "Player e áudio", "Conteúdo e descobertas", "Aparência"):
    if settings(page): shot("config_" + page.split()[0].lower()); note("config_" + page)
if find("Miniplayer") is not None or (swipe_up() or find("Miniplayer")) is not None: tap("Miniplayer", wait=4); shot("config_miniplayer"); note("config_miniplayer"); swipe_up(); shot("config_miniplayer_2")
leave(); nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=3); shot("config"); note("config"); swipe_up(); shot("config_2"); note("config_2"); crash("configuracoes")

# 7. Without internet
leave(); offline(True); time.sleep(6); sh(f"am force-stop {PKG}"); launch(12); leave(); nav("Início"); time.sleep(3); shot("sem_internet"); note("sem_internet"); offline(False)
saved("fim"); crash("sem internet")
finish(); log("done")
