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


def drawer(name):
    sh("input keyevent 3"); time.sleep(2); sh("input swipe 540 1900 540 600 300"); time.sleep(3); shot(name); back()


# The version people have today, with something saved in it
log("install old", adb("install", "-r", "-g", "old/Batuque.apk", timeout=240).strip()); launch(12); onboard()
nav("Biblioteca"); time.sleep(2)
if tap("Nova playlist", wait=3):
    f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
    if f is not None: tap_xy(*center(f), wait=1)
    sh("input text 'Teste'"); time.sleep(1); shot("antiga_criando"); note("antiga_criando")
    tap("Criar", "Salvar", "OK", "Adicionar", "Criar playlist", wait=4)
shot("antiga_biblioteca"); note("antiga_biblioteca")
# Updating over it
log("update", adb("install", "-r", "app.apk", timeout=240).strip())
log("version", sh(f"dumpsys package {PKG} | grep -m1 versionName").strip())
drawer("gaveta")
sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
for i in range(3): shot(f"abertura_{i}")
time.sleep(12); shot("inicio"); note("inicio")
nav("Biblioteca"); time.sleep(3); shot("biblioteca"); note("biblioteca"); swipe_up(); shot("biblioteca_2")
nav("Início"); tap("Perfil", wait=3); shot("menu_conta"); tap("Configurações", wait=3)
tap("Aparência", wait=3); swipe_up()
if tap("Ícone do aplicativo", "Ícone do app", exact=False, wait=3):
    shot("icones"); sh("input swipe 540 1500 540 1000 300"); time.sleep(1); shot("icones_2"); sh("input swipe 540 1500 540 1000 300"); time.sleep(1); shot("icones_3"); back()
back(); time.sleep(1)
for _ in range(4): swipe_up(wait=0.7)
shot("configuracoes_fim")
for _ in range(3):
    n = find("Sobre o Lanfy")
    if n is None: break
    tap_xy(*center(n), wait=4)
    if find("Versão do Lanfy", "Colaboradores", "GPL-3.0", exact=False) is not None: break
shot("sobre"); note("sobre"); swipe_up(); shot("sobre_2"); back()
if tap("Atualizações", wait=6): shot("atualizacoes"); note("atualizacoes"); back()
for _ in range(3):
    if find("Biblioteca") is not None: break
    back()
nav("Pesquisar")
f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
if f is not None: tap_xy(*center(f))
sh("input text 'samba'"); time.sleep(2); sh("input keyevent 66"); time.sleep(7)
tap("Reproduzir", wait=6); sh("cmd statusbar expand-notifications"); time.sleep(3); shot("notificacao"); sh("cmd statusbar collapse"); time.sleep(1)
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
# A first install
log("uninstall", adb("uninstall", PKG).strip()); log("install new", adb("install", "-r", "-g", "app.apk", timeout=240).strip())
launch(12); shot("primeira_vez"); note("primeira_vez")
if tap("Iniciar configuração", wait=3): shot("primeira_vez_2")
open(f"{OUT}/crash.txt", "a").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
