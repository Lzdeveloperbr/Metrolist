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



def plant_songs(titles, sound_file):
    """Like plant, for songs that are in no playlist."""
    home = f"/data/data/{PKG}"; sh(f"am force-stop {PKG}"); time.sleep(2); os.makedirs("db", exist_ok=True)
    for f in sh(f"ls {home}/databases").split():
        if f.startswith("song.db"): adb("pull", f"{home}/databases/{f}", f"db/{f}")
    db = sqlite3.connect("db/song.db"); sh(f"mkdir -p {home}/files/downloads"); now = int(time.time() * 1000); n = 0
    for i, title in enumerate(titles):
        for song, cover, album in db.execute("SELECT id, thumbnailUrl, albumName FROM song WHERE title = ?", (title,)).fetchall():
            target = f"{home}/files/downloads/curtida{i}.m4a"; adb("push", sound_file, target); n += 1
            artist = db.execute("SELECT a.name FROM song_artist_map m JOIN artist a ON a.id = m.artistId WHERE m.songId = ? ORDER BY m.position", (song,)).fetchone()
            db.execute("INSERT OR REPLACE INTO cached_audio (songId, title, artist, album, thumbnailUrl, filePath, mimeType, fileSize, cachedAt, lastAccessedAt, cacheLocation, kind) "
                       "VALUES (?, ?, ?, ?, ?, ?, 'audio/mp4', ?, ?, ?, 'DOWNLOAD_INTERNAL', 'DOWNLOAD')", (song, title, artist[0] if artist else "", album, cover, target, os.path.getsize(sound_file), now + i, now + i))
            db.execute("UPDATE song SET isDownloaded = 1, dateDownload = ? WHERE id = ?", (now + i, song))
    db.commit(); db.execute("PRAGMA wal_checkpoint(TRUNCATE)"); db.close(); adb("push", "db/song.db", f"{home}/databases/song.db"); log("curtidas plantadas", n)
    sh(f"rm -f {home}/databases/song.db-wal {home}/databases/song.db-shm; chown -R $(stat -c %u:%g {home}/databases) {home}/databases {home}/files/downloads; restorecon -R {home}")


def title():
    return [l.strip()[:120] for l in sh("dumpsys media_session").splitlines() if "description=" in l][:2]


# 1. The party playlists, before this address asks YouTube for anything else
motion(False); leave(); nav("Início"); time.sleep(4); shot("inicio")
if not tap("Contagem para 2027", wait=4): swipe_up(); tap("Contagem para 2027", wait=4)
wait_for("Playlists para a festa", limit=25); time.sleep(4); shot("festa_playlists"); note("festa_playlists")
row = find("Playlists para a festa")
if row is not None:
    y = center(row)[1]; swipe(0.5, 0.75, 0.5, 0.5); time.sleep(1.5); shot("festa_playlists_abaixo"); row = find("Playlists para a festa"); y = center(row)[1] if row is not None else y
    cards = [n for n in nodes() if (n.get("text") or "") and y < center(n)[1] < y + H * 0.24]; log("cartoes", [n.get("text") for n in cards][:8])
    sh(f"input swipe {int(W * 0.85)} {y + 200} {int(W * 0.15)} {y + 200} 400"); time.sleep(2); shot("festa_playlists_lado")
    tap_xy(int(W * 0.4), y + 200, wait=10); shot("festa_playlist_aberta"); note("festa_playlist_aberta"); back(wait=4); shot("festa_playlists_volta")
crash("playlists")

# 2. A library, whose liked songs play
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave(); transfer("primeira"); server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
plant("Festa", "som/voz.m4a"); plant_songs(["Evidências", "Blinding Lights"], "som/longa.m4a"); launch(14); leave(); nav("Início"); time.sleep(3)
if not tap("Contagem para 2027", wait=4): swipe_up(); tap("Contagem para 2027", wait=4)
if tap("Escolher a música da virada", wait=4):
    tap("Evidências", wait=4); shot("musica"); note("musica")
    if tap("Ouvir esta parte", wait=8): playing("ouvir esta parte"); position("ouvir esta parte"); shot("musica_ouvindo"); note("musica_ouvindo")
    sh("input keyevent 127"); time.sleep(2); playing("pausada")
crash("musica")

# 3. Midnight on the page, with that song paused in the player
motion(True); clock("123123582026.30"); time.sleep(3); shot("antes"); position("antes da hora")
until(-54); position("comecou"); log("titulo", title()); until(-20); position("meio"); shot("tocando"); until(-3.5); shot("quase"); until(1); shot("zero"); position("virou"); until(6); shot("mais6"); position("depois")
motion(False); time.sleep(3); note("feliz"); crash("meia-noite na pagina"); sh("input keyevent 127")

# 4. Midnight on another page, while a playlist plays
sh(f"am force-stop {PKG}"); clock("123123572026.40"); launch(12); leave(); nav("Início"); tap("Festa", wait=5); tap("Tocar tudo", wait=6); log("titulo", title()); position("festa"); motion(True); shot("festa_tocando")
until(-54); position("trocou"); log("titulo", title()); shot("trocou"); until(-10); position("quase"); until(1.5); shot("outra_pagina"); position("virou em outra pagina"); until(18); shot("outra_pagina_depois")
crash("meia-noite em outra pagina"); motion(False); until(44); position("ultima"); log("titulo", title()); player = tap_xy(int(W * 0.30), int(H * 0.835), wait=4); tap("Fila", wait=4); shot("fila"); note("fila")
sh("input keyevent 127"); sh("date -u " + time.strftime("%m%d%H%M%Y.%S", time.gmtime())); sh("settings put global auto_time 1"); log("relogio", sh("date").strip())
saved("fim"); crash("fim"); finish(); log("done")
