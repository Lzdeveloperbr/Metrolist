SMALL = True
exec(open("steps_base.py").read())


def removers():
    return [n for n in nodes() if (n.get("content-desc") or "") == "Remover"]


# The songs that a transfer did not find
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
open_transfer("t"); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
if wait_for("Selecionar tudo", limit=60):
    time.sleep(2); tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); tap("Iniciar importação", wait=1); allow("permissao")
    for _ in range(20):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
saved("transferencia"); server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
leave(); nav("Biblioteca"); tap("Nova playlist", wait=2, tries=3); tap("Importar playlist", wait=5); shot("importar"); note("importar")
if tap("Músicas que não foram encontradas", wait=4):
    shot("nao_encontradas"); rows = removers(); log("faltaram", len(rows))
    for turn in range(3):
        rows = removers()
        if len(rows) <= turn: break
        x, y = center(rows[turn]); tap_xy(int(W * 0.3), y, wait=10); shot(f"procurar_{turn}"); note(f"procurar_{turn}")
        add = [n for n in nodes() if (n.get("content-desc") or "").startswith("Adicionar")]; log("resultados", turn, len(add))
        if add:
            tap_xy(*center(add[0]), wait=5); shot("adicionada"); note("adicionada"); log("faltam agora", len(removers())); break
        back(wait=2)
saved("escolhida"); leave()

# Adding a song on the page of a playlist
nav("Início"); time.sleep(2); tap("Festa", wait=6); tap("Adicionar uma música", wait=4); shot("adicionar"); note("adicionar")
f = field()
if f is not None:
    tap_xy(*center(f), wait=1); sh("input text 'evidencias'"); time.sleep(1); sh("input keyevent 66"); time.sleep(8); shot("adicionar_resultados"); back(wait=2); shot("adicionar_sem_teclado")
leave()
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
finish(); log("done")
