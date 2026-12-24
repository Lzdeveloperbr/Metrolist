SMALL = True  # a phone of 360 dp, as cheap ones have
exec(open("steps_base.py").read())


def transfer(turn, names=()):
    open_transfer(turn); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
    if not wait_for("Selecionar tudo", limit=60): shot(turn + "_sem_lista"); note(turn + "_sem_lista"); return
    time.sleep(2); shot(turn + "_escolha"); note(turn + "_escolha")
    if names:
        for name in names: tap(name, wait=1)
    else: tap("Selecionar tudo", wait=2)
    tap(f"Revisar ({len(names) or 5})", wait=3); wait_for("Baixar para ouvir offline", limit=60)
    if names: shot(turn + "_revisao")
    tap("Iniciar importação", wait=1)
    if not names: allow(turn + "_permissao")
    for _ in range(16):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
    saved(turn); leave()


def open_player():
    sh(f"am start -n {PKG}/com.metrolist.android.MainActivity -a action_open_player"); time.sleep(5)


def lyrics_rows(name):
    """Which songs have lyrics by now, and from where."""
    os.makedirs("db2", exist_ok=True)
    for f in sh(f"ls /data/data/{PKG}/databases").split():
        if f.startswith("song.db"): adb("pull", f"/data/data/{PKG}/databases/{f}", f"db2/{f}")
    db = sqlite3.connect("db2/song.db")
    rows = db.execute("SELECT l.id, s.title, l.provider, length(l.lyrics), substr(l.lyrics, 1, 30) FROM lyrics l LEFT JOIN song s ON s.id = l.id").fetchall(); db.close()
    log("letras", name, len(rows)); [log("  ", r) for r in rows]


def notifications(name):
    swipe(0.5, 0.002, 0.5, 0.62, 300); time.sleep(3); shot(name); note(name); back(wait=2)


# 1. A library, and downloads that YouTube does not give to this address
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
transfer("primeira"); plant("Festa"); launch(14); leave(); nav("Início"); time.sleep(3); shot("inicio")
tap("Festa", wait=6); shot("festa_botao"); note("festa_botao")
if tap("Remover dos baixados", wait=3): shot("remover_baixados"); note("remover_baixados"); tap("Cancelar", wait=2)
swipe_up(); shot("festa_rolada")
leave(); nav("Início"); tap("Treino", wait=6); shot("treino_baixando"); note("treino_baixando")
if tap("Baixando", wait=5): shot("fila_pelo_botao"); back()
leave(); nav("Início"); tap("Curtidas", wait=5); shot("curtidas"); leave()
time.sleep(10); lyrics_rows("depois de abrir")


def search(text, name):
    leave(); nav("Pesquisar", wait=4); f = field()
    if f is None: tap("Pesquisar", "Pesquisar músicas", exact=False, wait=3); f = field()
    if f is None: log("sem campo"); shot(name + "_sem_campo"); return
    tap_xy(*center(f), wait=1); sh("input keyevent 123; input keyevent --longpress " + " ".join(["67"] * 40))
    sh("input text '" + text.replace(" ", "%s") + "'"); time.sleep(5); shot(name); note(name); back(); back()


search("trei", "pesquisa_playlist"); search("evidencias chitao", "pesquisa_musica")

# 2. The player, the notification and the lock screen
leave(); nav("Início"); tap("Festa", wait=6); tap("Tocar tudo", "Reproduzir tudo", "Reproduzir", wait=6); playing("primeira musica")
open_player(); shot("player"); note("player")
tap("letra", "Letra", exact=False, wait=8); shot("letra"); note("letra"); time.sleep(12); shot("letra_2"); back(); playing("segunda musica")
sh("input keyevent 3"); time.sleep(3); notifications("aviso_tocando")
sh("locksettings set-disabled false"); sh("input keyevent 26"); time.sleep(3); sh("input keyevent 26"); time.sleep(4); shot("tela_bloqueada"); sh("input keyevent 82; wm dismiss-keyguard"); time.sleep(3)

# 3. Lyrics without a connection, for a song that never played before
offline(True); sh(f"am force-stop {PKG}"); time.sleep(2); launch(14); leave(); nav("Início"); time.sleep(3)
tap("Treino", wait=6); shot("treino_sem_internet"); leave(); search("dilemma", "pesquisa_sem_internet"); leave(); nav("Início"); time.sleep(2)
tap("Baixados", wait=6); tap("Dilemma (part. Kelly Rowland)", "Starman", wait=8); playing("sem internet"); open_player(); shot("player_sem_internet"); note("player_sem_internet")
if find("Letra não encontrada", "provided", "fornecida", exact=False) is None: tap("letra", exact=False, wait=6)
shot("letra_sem_internet"); note("letra_sem_internet"); lyrics_rows("sem internet"); back(); leave(); offline(False); time.sleep(8)

# 4. The phone closes the app during playback
if not playing("antes de fechar"): nav("Início"); tap("Festa", wait=6); tap("Tocar tudo", "Reproduzir tudo", "Reproduzir", wait=6); playing("antes de fechar 2")
sh("input keyevent 3"); time.sleep(3); p = pid(); log("fechar", p, sh(f"kill -9 {p}")); time.sleep(5)
launch(16); leave(); shot("celular_fechou"); note("celular_fechou")
if tap("Permitir", wait=4):
    shot("pedido_do_android"); note("pedido_do_android"); tap("Permitir", "PERMITIR", "Allow", wait=4); shot("depois_de_permitir"); note("depois_de_permitir")
if settings("Player e áudio"):
    for _ in range(9):
        n = find("Tocar sem parar em segundo plano")
        if n is not None and center(n)[1] < H * 0.85: break
        swipe_up(wait=0.8)
    shot("opcao_segundo_plano"); note("opcao_segundo_plano")

# 5. The second transfer marks what is there
leave(); transfer("segunda", ("Festa", "Treino", "Thriller")); leave(); nav("Biblioteca"); time.sleep(2); shot("biblioteca"); note("biblioteca")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
if settings("Conteúdo"):
    for _ in range(5):
        n = find("Início e biblioteca")
        if n is not None and center(n)[1] < H * 0.85: break
        swipe_up(wait=0.8)
    tap("Início e biblioteca", wait=3); shot("conteudo_inicio"); note("conteudo_inicio")

# 6. A long press on the icon
sh("input keyevent 3"); time.sleep(2); swipe(0.5, 0.8, 0.5, 0.2, 250); time.sleep(4); shot("gaveta")
icon = find("Lanfy")
if icon is None: swipe(0.5, 0.7, 0.5, 0.2, 250); time.sleep(2); icon = find("Lanfy")
if icon is not None: x, y = center(icon); sh(f"input swipe {x} {y} {x} {y} 1200"); time.sleep(2); shot("segurar_icone"); note("segurar_icone")
sh("input keyevent 3"); time.sleep(1); launch(6)

# 7. The crash screen
sh("umount /system/etc/hosts"); adb("reverse", "--remove-all")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("am crash", sh(f"am crash {pid()}").strip()); time.sleep(6); shot("falha"); note("falha")
tap("Reiniciar", exact=False, wait=8); shot("reiniciado")
finish(); log("done")
