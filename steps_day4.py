SMALL = True
exec(open("steps_base.py").read())


def lyrics_rows(name):
    """Which songs have lyrics by now, and from where."""
    os.makedirs("db2", exist_ok=True)
    for f in sh(f"ls /data/data/{PKG}/databases").split():
        if f.startswith("song.db"): adb("pull", f"/data/data/{PKG}/databases/{f}", f"db2/{f}")
    db = sqlite3.connect("db2/song.db")
    rows = db.execute("SELECT l.id, s.title, l.provider, length(l.lyrics), substr(l.lyrics, 1, 30) FROM lyrics l LEFT JOIN song s ON s.id = l.id").fetchall(); db.close()
    log("letras", name, len(rows)); [log("  ", r) for r in rows]


def search(text, name):
    leave(); nav("Pesquisar", wait=4); f = field()
    if f is None: tap("Pesquisar", "Pesquisar músicas", exact=False, wait=3); f = field()
    if f is None: log("sem campo"); shot(name + "_sem_campo"); return
    tap_xy(*center(f), wait=1); sh("input keyevent 123; input keyevent --longpress " + " ".join(["67"] * 40))
    sh("input text '" + text.replace(" ", "%s") + "'"); time.sleep(5); shot(name); note(name); back(); back()


def open_player():
    """Taps the title in the mini player."""
    tap_xy(int(W * 0.34), int(H * 0.905), wait=5)


# 1. Transfer everything, then look at what was not found
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
open_transfer("t"); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
if wait_for("Selecionar tudo", limit=60):
    time.sleep(2); tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); tap("Iniciar importação", wait=1); allow("permissao")
    for _ in range(20):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
saved("transferencia"); shot("depois_da_transferencia"); note("depois_da_transferencia")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
leave(); nav("Biblioteca"); tap("Nova playlist", wait=2, tries=3); tap("Importar playlist", wait=5); shot("importacoes"); note("importacoes")
for label in ("Cancelar", "Fechar"):
    if find("Músicas que não foram encontradas") is None: tap(label, wait=2, tries=1)
if tap("Músicas que não foram encontradas", wait=4):
    shot("nao_encontradas"); note("nao_encontradas")
    rows = [n for n in nodes() if (n.get("content-desc") or "") == "Remover"]; log("faltaram", len(rows))
    if rows:
        x, y = center(rows[0]); tap_xy(int(W * 0.3), y, wait=9); shot("procurar"); note("procurar")
        add = [n for n in nodes() if (n.get("content-desc") or "").startswith("Adicionar")]; log("resultados", len(add))
        if add: tap_xy(*center(add[0]), wait=5); shot("adicionada"); note("adicionada")
        back(wait=2); saved("escolhida"); shot("depois_de_escolher")
        rows = [n for n in nodes() if (n.get("content-desc") or "") == "Remover"]; log("faltam agora", len(rows))
        if rows: tap_xy(*center(rows[0]), wait=2); shot("removida")
leave()

# 2. Lyrics of downloaded songs, the player and its lyrics page
plant("Festa"); launch(14); leave(); time.sleep(45); lyrics_rows("depois de abrir")
nav("Início"); tap("Festa", wait=6); tap("Tocar tudo", wait=8); playing("festa"); open_player(); shot("player"); note("player")
if tap("Letra", "Letras", exact=False, wait=6): shot("letra"); note("letra"); back()
shot("depois_da_letra"); back(); leave()

# 3. Without a connection
offline(True); sh(f"am force-stop {PKG}"); time.sleep(2); launch(14); leave()
search("dilema", "pesquisa_sem_internet"); search("zzzz", "pesquisa_sem_internet_nada"); leave()
nav("Início"); time.sleep(2); tap("Festa", wait=6); shot("festa_sem_internet"); swipe_up(); tap("Dilemma", exact=False, wait=8); playing("sem internet"); open_player(); shot("player_sem_internet"); note("player_sem_internet")
if tap("Letra", "Letras", exact=False, wait=6): shot("letra_sem_internet"); note("letra_sem_internet"); back()
back(); leave(); offline(False); time.sleep(8)

# 4. The profile menu and sharing
nav("Início"); tap("Perfil", wait=3); shot("perfil"); note("perfil")
if tap("Compartilhar o Lanfy", wait=4): shot("compartilhar"); note("compartilhar"); back()
leave()

# 5. Listening together
nav("Início"); tap("Ouvir em Conjunto", "Ouvir em conjunto", wait=6); shot("conjunto"); note("conjunto")
if tap("Criar sala", "Criar uma sala", exact=False, wait=12): shot("conjunto_sala"); note("conjunto_sala")
leave()

# 6. Pages that people open often
nav("Biblioteca"); shot("biblioteca")
for page in ("Artistas", "Álbuns", "Podcasts"):
    if tap(page, wait=3): shot("biblioteca_" + page.lower()); tap(page, wait=1)
leave(); nav("Início"); tap("Perfil", wait=3); tap("Estatísticas", wait=5); shot("estatisticas"); leave()
nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=4); shot("configuracoes"); swipe_up(); shot("configuracoes_2"); leave()
if settings("Aparência"): shot("aparencia"); swipe_up(); shot("aparencia_2")
leave()
if settings("Sobre"): shot("sobre"); note("sobre")
leave()
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
finish(); log("done")
