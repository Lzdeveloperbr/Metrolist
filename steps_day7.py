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

# 1. A library with songs that play
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave(); shot("inicio_vazio")
transfer("primeira"); server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
plant("Festa", "som/voz.m4a", liked=True)
db = sqlite3.connect("db/song.db"); known = {t for (t,) in db.execute("SELECT s.title FROM playlist_song_map m JOIN song s ON s.id = m.songId JOIN playlist p ON p.id = m.playlistId WHERE p.name = 'Festa'")}; db.close(); log("tocam", known)
motion(False); launch(14); leave(); nav("Início"); time.sleep(3); shot("inicio"); note("inicio"); crash("biblioteca")

# 2. The page about the New Year
if not tap("Contagem para 2027", wait=4): swipe_up(); tap("Contagem para 2027", wait=4)
shot("virada"); note("virada")
if tap("Mandar cartão de Ano Novo", wait=6):
    shot("cartao"); note("cartao"); f = field()
    if f is not None: tap_xy(*center(f), wait=1); sh("input text Alan"); time.sleep(3); sh("input keyevent 111"); time.sleep(3); shot("cartao_nome")
    if tap("Compartilhar", wait=6): shot("cartao_mandar"); note("cartao_mandar"); back(wait=3)
    shot("cartao_depois"); tap("Cancelar", wait=2)
if tap("Escolher a música da virada", wait=4):
    shot("virada_escolher"); note("virada_escolher"); tap("Pesquisar", wait=3); shot("virada_pesquisar"); tap("Curtidas", wait=4); shot("virada_curtidas")
    for _ in range(4):
        songs = [n for n in nodes() if (n.get("text") or "").strip() in known and H * 0.35 < center(n)[1] < H * 0.95]
        log("musicas", [n.get("text") for n in songs])
        if songs: tap_xy(*center(songs[0]), wait=4); break
        swipe(0.5, 0.85, 0.5, 0.6); time.sleep(1)
    shot("virada_musica"); note("virada_musica")
    if tap("Ouvir esta parte", wait=6): playing("ouvir esta parte"); position("ouvir esta parte"); shot("virada_ouvindo")
    sh("input keyevent 127"); time.sleep(2); playing("pausada")
swipe_up(); shot("virada_playlists"); note("virada_playlists"); swipe(0.8, 0.62, 0.3, 0.62); time.sleep(1); shot("virada_playlists_lado")
crash("virada")

# 3. Midnight on that page
motion(True); clock("123123582026.20"); time.sleep(4); shot("virada_fogos"); position("antes da hora")
until(-52); playing("comecou sozinha"); position("comecou"); shot("virada_tocando")
until(-30); position("meio")
for second in (-9.4, -6.4, -3.4, -0.8): until(second); shot(f"virada_{abs(int(second))}")
until(0.6); shot("virada_zero"); until(3); shot("virada_mais3"); until(7); shot("virada_mais7"); position("depois"); until(20); shot("virada_mais20")
motion(False); time.sleep(2); swipe(0.5, 0.4, 0.5, 0.8); time.sleep(1)
crash("meia-noite na pagina"); time.sleep(2); note("virada_feliz"); leave(); nav("Início"); time.sleep(3); shot("inicio_2027"); note("inicio_2027")

# 4. Midnight on another page, with the app opened only half a minute before
sh(f"am force-stop {PKG}"); motion(True); clock("123123592026.05"); launch(10); shot("aberto_antes"); until(-28); position("aberto tarde")
for second in (-2, 0.8, 3.5, 9, 13, 17): until(second); shot(f"tela_{'menos' if second < 0 else 'mais'}{abs(int(second))}")
position("outra pagina"); crash("meia-noite em outra pagina")
sh("input keyevent 127"); sh("date -u " + time.strftime("%m%d%H%M%Y.%S", time.gmtime())); sh("settings put global auto_time 1"); log("relogio", sh("date").strip())

# 5. The taste of two people
motion(False); sh(f"am force-stop {PKG}"); launch(12); leave(); nav("Início"); tap("Perfil", wait=3); shot("conta"); note("conta"); swipe_up(); shot("conta_2"); note("conta_2")
if tap("Combinação", wait=4):
    shot("combinacao"); note("combinacao")
    if tap("Enviar meu convite", wait=5): shot("combinacao_enviar"); note("combinacao_enviar"); back(wait=3)
    shot("combinacao_depois")
leave(); mine = [i for i, _ in rows() if len(i) == 11 and i[-1] in "AEIMQUYcgkosw048"]
code = invite("Ana", mine[:4] + ["dQw4w9WgXcQ", "kJQP7kiw5Fk", "9bZkp7q19f0", "fJ9rUzIMcZQ", "JGwWNGJdvx8", "hTWKbfoikeg"]); log("convite", len(code), code)
nav("Pesquisar"); tap("Pesquisar", exact=False, wait=3); f = field()
if f is not None:
    log("digitado", type_link(code)); sh("input keycombination 113 29"); time.sleep(1); sh("input keycombination 113 31"); time.sleep(1); shot("convite_copiado")
back(); leave(); nav("Início"); tap("Perfil", wait=3)
if find("Combinação") is None: swipe_up()
if tap("Combinação", wait=4) and tap("Colar o convite que recebi", wait=8):
    wait_for("Artistas em comum", limit=40, exact=False); time.sleep(3); shot("combinacao_resultado"); note("combinacao_resultado"); swipe_up(); shot("combinacao_resultado_2"); note("combinacao_resultado_2")
    if tap("Ouvir a mistura", wait=8): playing("mistura"); shot("combinacao_tocando")
    if tap("Salvar playlist", wait=4): shot("combinacao_salva"); note("combinacao_salva")
leave(); nav("Biblioteca"); shot("biblioteca"); saved("fim"); crash("combinacao")
finish(); log("done")
