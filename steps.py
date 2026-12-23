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


OLD = os.path.exists("old/Batuque.apk")
if OLD:
    log("install old", adb("install", "-r", "-g", "old/Batuque.apk", timeout=240).strip()); launch(12); onboard(); shot("versao_antiga")
    log("update", adb("install", "-r", "apk/Batuque.apk", timeout=240).strip())
    log("version", sh(f"dumpsys package {PKG} | grep versionName").strip())
    launch(14); shot("depois_de_atualizar"); note("depois_de_atualizar")
else:
    log("install", adb("install", "-r", "-g", "apk/Batuque.apk", timeout=240).strip()); launch(12); shot("boas_vindas"); onboard()
shot("inicio"); swipe_up(); shot("inicio_2"); sh("input swipe 540 700 540 1900 300"); time.sleep(1)
if tap("Sua retrospectiva", exact=False, wait=7):
    shot("retrospectiva"); tap_xy(W * 3 // 4, H // 2, wait=3); shot("retrospectiva_2"); back(); time.sleep(1)
    if find("Biblioteca") is None: back()
tap("Biblioteca", wait=4); shot("biblioteca")
tap("Pesquisar", wait=3); shot("pesquisar")
f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
x, y = center(f) if f is not None else (540, 200)
tap_xy(x, y); sh("input text 'samba'"); time.sleep(2); sh("input keyevent 66"); time.sleep(7); shot("resultados")
tap("Reproduzir", wait=4); shot("mini_carregando")
for i in range(40):
    time.sleep(1.5)
    if find("pediu login", "Erro de repro", exact=False) is not None:
        shot("aviso"); note("aviso"); break
else:
    log("no playback message"); note("sem_aviso")
if tap("Entrar", exact=True, wait=7): shot("tela_de_login"); note("tela_de_login"); back(); time.sleep(2)
shot("mini_player")
prev = find("Anterior")
if prev is not None:
    tap_xy(W // 4, center(prev)[1], wait=5); shot("player")
    if tap("Fila", wait=4): shot("fila"); back()
    if tap("Mais opções", wait=4): shot("menu_player"); back()
    back(); time.sleep(2)
if tap("Álbuns, chip", "Álbuns", exact=False, wait=6):
    tap_xy(540, 520, wait=8); shot("album"); back()
back(); back()
tap("Início", wait=3); tap("Perfil", wait=3); shot("menu_conta")
tap("Configurações", wait=3); shot("configuracoes")
if tap("Buscar configurações", exact=False, wait=2):
    sh("input text 'tema'"); time.sleep(3); shot("busca_configuracoes"); back(); back()
if find("Aparência") is None: tap("Configurações", wait=3)
tap("Aparência", wait=3); shot("aparencia")
if tap("Modo do tema", wait=2):
    shot("modo_tema"); note("modo_tema")
    if tap("Claro", wait=3):
        shot("claro_aparencia"); back(); back(); time.sleep(2); shot("claro_inicio")
        tap("Biblioteca", wait=4); shot("claro_biblioteca"); tap("Início", wait=2)
        tap("Perfil", wait=3); tap("Configurações", wait=3); tap("Aparência", wait=3)
        if tap("Modo do tema", wait=2): tap("Escuro", wait=2)
swipe_up()
if tap("Ícone do aplicativo", "Ícone do app", exact=False, wait=3): shot("icones"); sh("input swipe 540 1500 540 1100 300"); time.sleep(1); shot("icones_2"); back()
back(); back()
sh("input keyevent 3"); time.sleep(2); shot("tela_inicial")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
# these two pages have crashed the software GPU before, so they come last
launch(4)
if tap("Pesquisar", wait=3):
    f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
    x, y = center(f) if f is not None else (540, 200)
    tap_xy(x, y); sh("input text 'alcione'"); time.sleep(2); sh("input keyevent 66"); time.sleep(7)
    if tap("Artistas, chip", exact=False, wait=6):
        tap_xy(540, 520, wait=9); shot("artista"); swipe_up(); shot("artista_2"); back()
prev = find("Anterior")
if prev is not None:
    tap_xy(W // 4, center(prev)[1], wait=5)
    if tap("Letras", wait=8): shot("letras"); note("letras")
open(f"{OUT}/crash.txt", "a").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
