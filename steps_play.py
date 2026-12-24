SMALL = False
exec(open("steps_base.py").read())


def transfer(turn, names=()):
    open_transfer(turn); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
    if not wait_for("Selecionar tudo", limit=60): shot(turn + "_sem_lista"); note(turn + "_sem_lista"); return
    time.sleep(2); shot(turn + "_escolha"); note(turn + "_escolha")
    if names:
        for name in names: tap(name, wait=1)
    else: tap("Selecionar tudo", wait=2)
    tap(f"Revisar ({len(names) or 5})", wait=3); wait_for("Baixar para ouvir offline", limit=60); tap("Iniciar importação", wait=1)
    if not names: allow(turn + "_permissao")
    for _ in range(16):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
    saved(turn); leave()


# 1. The home screen before and after the playlists came
shot("inicio_vazio"); server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
transfer("primeira"); nav("Início"); time.sleep(3); shot("inicio_playlists"); note("inicio_playlists")
tap("Festa", wait=6); shot("festa"); note("festa"); back(); time.sleep(2); shot("inicio_festa_na_frente"); note("inicio_festa_na_frente")
tap("Curtidas", wait=5); shot("curtidas"); note("curtidas"); back(); time.sleep(2)

# 2. Downloads that wait: the note about the next try must stay in view
queue_page("fila_0"); time.sleep(75); shot("fila_75s"); note("fila_75s"); time.sleep(40); shot("fila_115s"); note("fila_115s"); saved("fila")

# 3. Playing downloaded songs
plant("Festa"); launch(14); leave(); nav("Início"); time.sleep(3); shot("inicio_baixados"); note("inicio_baixados")
tap("Festa", wait=6); shot("festa_baixada"); note("festa_baixada")
tap("Reproduzir tudo", "Reproduzir", wait=6); playing("primeira musica"); shot("tocando"); note("tocando")
song = next((n for n in nodes() if center(n)[1] > H * 0.8 and (n.get("text") or "").startswith("Pau Pra")), None)
if song is not None: tap_xy(*center(song), wait=4)
shot("player"); note("player"); time.sleep(16); playing("segunda musica"); shot("player_segunda"); note("player_segunda")
sh("input keyevent 3"); time.sleep(2); sh("cmd statusbar expand-notifications"); time.sleep(3); shot("aviso_tocando"); sh("cmd statusbar collapse"); time.sleep(1)
sh("input keyevent 26"); time.sleep(3); sh("input keyevent 26"); time.sleep(3); shot("tela_bloqueada"); sh("input keyevent 82"); time.sleep(2)

# 4. Without a connection
offline(True); launch(8); leave(); nav("Início"); time.sleep(5); shot("sem_internet"); note("sem_internet")
tap("Você está sem internet", wait=5); shot("baixadas"); note("baixadas"); playing("sem internet"); offline(False); time.sleep(8)

# 5. The phone closes the app during playback
if not playing("antes de fechar"): tap("Reproduzir tudo", "Reproduzir", wait=6); playing("antes de fechar 2")
sh("input keyevent 3"); time.sleep(3); p = pid(); log("fechar", p, sh(f"kill -9 {p}")); time.sleep(5)
log("saida", sh(f"dumpsys activity exit-info {PKG}")[:1500])
launch(12); leave(); nav("Início"); time.sleep(4); shot("celular_fechou"); note("celular_fechou")
if tap("Permitir", wait=4): shot("pedido_do_android"); note("pedido_do_android"); tap("Permitir", "PERMITIR", "Allow", wait=4); shot("depois_de_permitir"); note("depois_de_permitir")
if settings("Player e áudio"):
    for _ in range(9):
        n = find("Tocar sem parar em segundo plano")
        if n is not None and center(n)[1] < H * 0.85: break
        swipe_up(wait=0.8)
    shot("opcao_segundo_plano"); note("opcao_segundo_plano")

# 6. The second transfer marks what is there
server.poll(); transfer("segunda", ("Festa", "Treino", "Thriller")); nav("Biblioteca"); time.sleep(2); shot("biblioteca"); note("biblioteca")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
if settings("Conteúdo"):
    tap("Início e biblioteca", wait=3); shot("conteudo_inicio"); note("conteudo_inicio")
    for _ in range(4):
        if find("Suas playlists") is not None: break
        swipe_up(wait=0.8)
    shot("conteudo_inicio_2")

# 7. What a long press on the icon offers
log("atalhos", re.findall(r"id=(\w+), flags|(?:shortLabel|title)=([^,]+)", sh(f"dumpsys shortcut {PKG}"))[:12])
sh(f"am start -a {PKG}.action.OPEN_WIDGET_TARGET --es widget_target_type AUTO_PLAYLIST --es widget_target_id liked -p {PKG}"); time.sleep(5); shot("atalho_curtidas"); note("atalho_curtidas")
sh("input keyevent 3"); time.sleep(2); sh("input swipe 540 1900 540 600 300"); time.sleep(3)
icon = find("Lanfy")
if icon is not None: x, y = center(icon); sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2); shot("segurar_icone"); note("segurar_icone")
sh("input keyevent 3"); time.sleep(1); launch(6)

# 8. The crash screen
sh("umount /system/etc/hosts"); adb("reverse", "--remove-all")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("am crash", sh(f"am crash {pid()}").strip()); time.sleep(6); shot("falha"); note("falha"); swipe_up(); shot("falha_2")
tap("Reiniciar", "Reiniciar o Lanfy", "Reiniciar o app", exact=False, wait=8); shot("reiniciado")
open(f"{OUT}/crash.txt", "a").write("\n==== depois do am crash\n" + sh("logcat -d -b crash", timeout=60)[-6000:])
finish(); log("done")
