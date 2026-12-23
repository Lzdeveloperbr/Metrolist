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




def nav(label, wait=3):
    """Taps the entry of the bottom bar, not a button with the same name higher up."""
    c = [center(n) for n in nodes() if label in ((n.get("text") or "").strip(), (n.get("content-desc") or "").strip())]
    c = [p for p in c if p[1] > H * 0.88]
    if not c: log("no nav", label); return False
    tap_xy(*max(c, key=lambda p: p[1]), wait=wait); return True


def search(words):
    nav("Pesquisar")
    f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
    x, y = center(f) if f is not None else (540, 200)
    tap_xy(x, y); sh(f"input text '{words}'"); time.sleep(2); sh("input keyevent 66"); time.sleep(7)


log("install", adb("install", "-r", "-g", "apk/Batuque.apk", timeout=240).strip()); launch(12); onboard()
shot("inicio"); nav("Pesquisar"); shot("pesquisar")
search("samba"); tap("Reproduzir", wait=3)
for i in range(45):
    if find("pediu login", "Erro de repro", exact=False) is not None: shot("aviso"); break
    time.sleep(0.8)
time.sleep(12); shot("miniplayer")
for _ in range(4):
    if find("Biblioteca") is not None and find("Limpar") is None: break
    back()
sh("input keyevent 111"); time.sleep(1)
nav("Início"); shot("inicio_com_miniplayer")
tap("Perfil", wait=3); tap("Configurações", wait=3); tap("Aparência", wait=3)
if tap("Modo do tema", wait=2):
    shot("modo_tema"); note("modo_tema")
    if tap("Preto puro", wait=3):
        shot("preto_aparencia"); back(); back(); time.sleep(2); shot("preto_inicio")
        tap("Perfil", wait=3); tap("Configurações", wait=3); tap("Aparência", wait=3)
        if tap("Modo do tema", wait=2): tap("Escuro", wait=2)
swipe_up()
if tap("Ícone do aplicativo", "Ícone do app", exact=False, wait=3):
    shot("icones")
    for i in range(3): sh("input swipe 540 1500 540 1000 300"); time.sleep(1); shot(f"icones_{i + 2}")
    back()
back(); back()
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
sh("input keyevent 3"); time.sleep(2)
sh("input swipe 540 1000 540 1000 1200"); time.sleep(2); shot("menu_da_tela")
if tap("Widgets", wait=4):
    shot("widgets")
    for _ in range(8):
        n = find("Batuque")
        if n is not None and center(n)[1] < H * 0.85:
            tap_xy(*center(n), wait=4); shot("widgets_batuque"); swipe_up(); shot("widgets_batuque_2"); break
        sh("input swipe 540 1700 540 1100 400"); time.sleep(1.2)
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
