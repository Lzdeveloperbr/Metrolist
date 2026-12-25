SMALL = True
exec(open("steps_base.py").read())


def scroll_to(label, tries=8, exact=True):
    for _ in range(tries):
        n = find(label, exact=exact)
        if n is not None and center(n)[1] < H * 0.84: return n
        swipe_up(wait=0.8)
    log("sem", label); return None


# 1. Transfer everything, then look at what was not found
server = fake(); time.sleep(3); sh(f"am force-stop {PKG}"); launch(12); leave()
open_transfer("t"); tap("Entrar na minha conta do Spotify", "Escolher da minha biblioteca do Spotify", wait=4)
if wait_for("Selecionar tudo", limit=60):
    time.sleep(2); tap("Selecionar tudo", wait=2); tap("Revisar (5)", wait=3); wait_for("Baixar para ouvir offline", limit=60); shot("revisao"); tap("Iniciar importação", wait=1); allow("permissao")
    for _ in range(20):
        time.sleep(5)
        if "channel=playlist_import " in sh("dumpsys notification --noredact"): break
saved("transferencia"); shot("depois_da_transferencia"); note("depois_da_transferencia")
server.kill(); subprocess.run(["pkill", "-f", "fakespotify.py"])
leave(); nav("Biblioteca"); tap("Nova playlist", wait=2, tries=3); tap("Importar playlist", wait=5); shot("importacoes"); note("importacoes")
for label in ("Cancelar", "Fechar"):
    if find("Músicas que não foram encontradas") is None: tap(label, wait=2)
if tap("Músicas que não foram encontradas", wait=4):
    shot("nao_encontradas"); note("nao_encontradas")
    rows = [n for n in nodes() if (n.get("content-desc") or "") == "Remover"]; log("faltaram", len(rows))
    if rows:
        x, y = center(rows[0]); tap_xy(int(W * 0.3), y, wait=9); shot("procurar"); note("procurar")
        add = [n for n in nodes() if (n.get("content-desc") or "") == "Adicionar"]; log("resultados", len(add))
        if add: tap_xy(*center(add[0]), wait=5); shot("adicionada"); note("adicionada")
        saved("escolhida")
        rows = [n for n in nodes() if (n.get("content-desc") or "") == "Remover"]
        if rows: tap_xy(*center(rows[0]), wait=2); shot("removida")
leave()

# 2. The profile menu and sharing
nav("Início"); tap("Perfil", wait=3); shot("perfil"); note("perfil")
if tap("Compartilhar o Lanfy", wait=4): shot("compartilhar"); note("compartilhar"); back()
leave()

# 3. Listening together
nav("Início"); tap("Ouvir em Conjunto", wait=6); shot("conjunto"); note("conjunto")
if tap("Criar sala", "Criar uma sala", exact=False, wait=10): shot("conjunto_sala"); note("conjunto_sala")
leave()

# 4. Pages that people open often
nav("Biblioteca"); shot("biblioteca"); note("biblioteca")
for page in ("Artistas", "Álbuns", "Baixados", "Podcasts"):
    if tap(page, wait=3): shot("biblioteca_" + page.lower()); tap(page, wait=1)
leave(); nav("Início"); tap("Perfil", wait=3); tap("Estatísticas", wait=5); shot("estatisticas"); leave()
nav("Início"); tap("Histórico", wait=5); shot("historico"); leave()
nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=4); shot("configuracoes"); swipe_up(); shot("configuracoes_2"); leave()
if settings("Aparência"): shot("aparencia"); swipe_up(); shot("aparencia_2")
leave()
if settings("Sobre"): shot("sobre"); note("sobre")
leave(); finish(); log("done")
