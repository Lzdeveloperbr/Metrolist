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
log("install", adb("install", "-r", "-g", "apk/Batuque.apk", timeout=240).strip())
sh("logcat -c")
LIVE = subprocess.Popen(["adb", "logcat", "-v", "time"], stdout=open(f"{OUT}/live.txt", "wb"), stderr=subprocess.STDOUT)
sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
for i in range(5):
    time.sleep(0.25); shot(f"abertura_{i}")
time.sleep(10); shot("boas_vindas")
for label in ("Iniciar configuração", "Sim", "Continuar", "Continuar", "Finalizar"):
    if not tap(label, wait=3, tries=3):
        note("parado"); shot("parado")
time.sleep(15); shot("inicio"); note("inicio")
swipe_up(); shot("inicio_2")
tap("Pesquisar"); time.sleep(2)
f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
x, y = center(f) if f is not None else (540, 200)
tap_xy(x, y)
sh("input text 'samba'"); time.sleep(2)
sh("input keyevent 66"); time.sleep(7); shot("resultados")
tap("Reproduzir")
for i in range(24):
    time.sleep(2.5)
    ns = nodes()
    if i in (0, 3) : shot(f"apos_tocar_{i}")
    if any("login" in (n.get("text") or "") or "Erro de repro" in (n.get("text") or "") for n in ns):
        shot("aviso"); break
note("apos_tocar")
W, H = map(int, re.findall(r"\d+", sh("wm size"))[:2])
prev = find("Anterior")
if prev is not None:
    y = center(prev)[1]
    tap_xy(W // 4, y, wait=5); shot("player"); note("player")
    if tap("Fila", "Fila de reprodução", "A seguir", wait=4, exact=False): shot("fila"); note("fila"); back()
    back(); time.sleep(2)
shot("depois_do_player")
if tap("Álbuns, chip", "Álbuns", exact=False, wait=6):
    shot("res_albuns")
    tap_xy(540, 520, wait=8); shot("album"); note("album"); swipe_up(); shot("album_2"); back()
if tap("Artistas, chip", "Artistas", exact=False, wait=6):
    tap_xy(540, 520, wait=8); shot("artista"); note("artista"); swipe_up(); shot("artista_2"); back()
back(); back()
tap("Biblioteca"); time.sleep(4); shot("biblioteca"); note("biblioteca")
tap("Início"); time.sleep(3)
tap("Perfil"); time.sleep(3); shot("menu_conta"); note("menu_conta")
tap("Configurações"); time.sleep(3); shot("configuracoes"); note("configuracoes")
swipe_up(); shot("configuracoes_2"); note("configuracoes_2")
sh("input swipe 540 700 540 1900 300"); time.sleep(1)
tap("Aparência", exact=True); time.sleep(3); shot("aparencia"); note("aparencia")
if tap("Ícone do aplicativo", "Ícone do app", exact=False): shot("icones"); note("icones"); back()
swipe_up(); shot("aparencia_2"); note("aparencia_2")
back(); time.sleep(1)
for _ in range(4): swipe_up(wait=0.6)
shot("configuracoes_fim"); note("configuracoes_fim")
time.sleep(2)
for _ in range(3):
    n = find("Sobre o Batuque")
    if n is None: break
    x, y = center(n); tap_xy(x, y, wait=4)
shot("sobre"); note("sobre"); swipe_up(); shot("sobre_2")
back(); time.sleep(1)
tap("Atualizações", wait=6); shot("atualizacoes"); note("atualizacoes"); back()
for _ in range(5): sh("input swipe 540 700 540 1900 250"); time.sleep(0.6)
tap("Aparência", wait=3)
if tap("Modo do tema", "Tema escuro", "Modo escuro", "Tema", exact=False, wait=2):
    shot("modo_tema"); note("modo_tema")
    if tap("Claro", exact=True, wait=2) or tap("Desativado", exact=True, wait=2):
        shot("claro_aparencia"); back(); back(); back(); time.sleep(2); shot("claro_inicio")
        tap("Biblioteca", wait=4); shot("claro_biblioteca")
sh("input keyevent 3"); time.sleep(3); shot("tela_inicial")
sh("input swipe 540 1900 540 600 300"); time.sleep(3); shot("gaveta")
open(f"{OUT}/logcat.txt", "w").write(sh("logcat -d -v time *:W", timeout=90)[-400000:])
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(4)
prev = find("Anterior")
if prev is not None:
    tap_xy(W // 4, center(prev)[1], wait=5)
    if tap("Letras", wait=5):
        shot("letras"); time.sleep(5); shot("letras_2"); note("letras")
log("emulator alive", subprocess.run("pgrep -fa 'avd phone' | head -3; free -m | head -2; dmesg 2>/dev/null | tail -5", shell=True, capture_output=True, text=True).stdout)
LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read()
open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
log("done")
