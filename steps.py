SMALL = True
exec(open("steps_base.py").read())


def transfer(turn):
    open_transfer(turn); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
    if not wait_for("Selecionar tudo", limit=60): shot(turn + "_sem_lista"); note(turn + "_sem_lista"); return
    time.sleep(2); tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); shot(turn + "_revisao")
    tap("Iniciar importação", wait=1); allow(turn + "_permissao")
    for _ in range(20):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
    saved(turn); leave()


def titles():
    db = sqlite3.connect("db/song.db"); rows = [r[0] for r in db.execute("SELECT title FROM song")]; db.close(); return rows


def account():
    leave(); nav("Início"); tap("Perfil", wait=3)


def answer(turn):
    """Taps the first of the four names."""
    known = set(titles())
    options = [n for n in nodes() if (n.get("text") or "") in known and center(n)[1] > H * 0.4]
    log("opcoes", turn, [n.get("text") for n in options])
    if options: tap_xy(*center(options[0]), wait=2)


def quiz(name, rounds=10):
    if not wait_for("Que música é esta?", limit=40): shot(name + "_sem_pergunta"); note(name + "_sem_pergunta"); return
    time.sleep(2); shot(name + "_pergunta"); note(name + "_pergunta")
    for turn in range(rounds):
        if not wait_for("Que música é esta?", limit=30): note(f"{name}_parou_{turn}"); shot(f"{name}_parou_{turn}"); break
        time.sleep(1); answer(turn)
        if turn < 2: shot(f"{name}_resposta_{turn}"); note(f"{name}_resposta_{turn}")
        if not tap("Próxima", wait=1): tap("Ver o resultado", wait=3); break


# 1. A library with songs that play
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave(); shot("inicio_vazio")
transfer("primeira"); server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
plant("Festa", "som/voz.m4a", liked=True); launch(14); leave(); nav("Início"); time.sleep(3); shot("inicio"); note("inicio")
swipe_up(); shot("inicio_2"); swipe_up(); shot("inicio_3")

# 2. The account menu and the quiz
account(); shot("conta"); note("conta"); swipe_up(); shot("conta_2"); note("conta_2")
if tap("Qual é a música?", wait=4):
    shot("quiz"); note("quiz"); tap("Jogar", wait=1); shot("quiz_preparando"); quiz("quiz_sozinho"); time.sleep(3); shot("quiz_fim"); note("quiz_fim")
    swipe_up(); shot("quiz_fim_2")
    if tap("Jogar de novo", wait=2): quiz("quiz_de_novo", 1); back(wait=2); shot("quiz_voltar"); note("quiz_voltar")
leave(); nav("Início"); account(); swipe_up()
if tap("Qual é a música?", wait=4):
    tap("Em dupla", wait=2); shot("quiz_dupla"); note("quiz_dupla"); tap("Jogar", wait=1); quiz("quiz_dupla", 3); shot("quiz_dupla_fim")
leave(); saved("depois_do_quiz")

# 3. Karaoke
nav("Início"); tap("Festa", wait=6); shot("festa"); note("festa"); tap("Tocar tudo", wait=8); playing("festa")
tap_xy(int(W * 0.34), int(H * 0.905), wait=5); shot("player"); note("player")
if tap("Letra", "Letras", exact=False, wait=6):
    shot("letra"); note("letra")
    if tap("Karaokê", exact=False, wait=3):
        shot("karaoke"); note("karaoke"); playing("karaoke ligado"); time.sleep(6); playing("karaoke seguindo"); tap("Karaokê", exact=False, wait=3); playing("karaoke desligado"); shot("karaoke_desligado")
    back()
if tap("Mais opções", "Menu", exact=False, wait=4): shot("player_menu"); note("player_menu"); swipe_up(); shot("player_menu_2"); note("player_menu_2"); back()
back(); leave()

# 4. Mix and its editor
nav("Início"); tap("Festa", wait=6)
if tap("Mix", wait=4): shot("mix"); note("mix"); time.sleep(8); shot("mix_2"); note("mix_2")
if tap("Editar a transição", exact=False, wait=5): shot("mix_editor"); note("mix_editor"); back(); shot("mix_editor_voltar")
if tap("Tocar tudo", wait=8): playing("mix"); shot("mix_tocando")
leave()

# 5. Offline mode
account(); swipe_up()
if tap("Modo offline", wait=3):
    shot("offline"); note("offline")
    if tap("Sem internet", wait=4): shot("offline_ligado"); note("offline_ligado"); leave(); nav("Início"); time.sleep(3); shot("offline_inicio"); note("offline_inicio"); nav("Biblioteca"); shot("offline_biblioteca"); nav("Pesquisar"); shot("offline_pesquisa")
account(); swipe_up(); shot("offline_conta")
if tap("Modo offline", wait=3): tap("Desligado", "Desligar", wait=3); shot("offline_desligado")
leave(); nav("Biblioteca"); shot("biblioteca"); tap("Nova playlist", wait=2, tries=2); shot("nova_playlist"); note("nova_playlist"); back()
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
finish(); log("done")
