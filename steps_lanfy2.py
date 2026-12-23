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
tap("Nova playlist", wait=2); tap("Criar playlist", wait=3)
f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
if f is not None: tap_xy(*center(f), wait=1)
sh("input text 'Teste'"); time.sleep(1)
c = [center(n) for n in nodes() if "Criar playlist" in (n.get("text"), n.get("content-desc"))]
if c: tap_xy(*max(c, key=lambda p: p[1]), wait=5)
shot("antiga_criada"); note("antiga_criada")
for _ in range(3):
    if find("Pesquisar") is not None and find("Biblioteca") is not None: break
    back()
nav("Biblioteca"); shot("antiga_biblioteca"); note("antiga_biblioteca")
nav("Início"); tap("Perfil", wait=3); tap("Configurações", wait=3); tap("Aparência", wait=3)
if tap("Modo do tema", wait=2): tap("Claro", wait=2)
shot("antiga_tema")
sh("input keyevent 3"); time.sleep(3)
log("update", adb("install", "-r", "app.apk", timeout=240).strip())
log("version", sh(f"dumpsys package {PKG} | grep -m1 versionName").strip())
act = sh(f"cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {PKG} | tail -1").strip()
sh(f"am start -n {act} > /dev/null; for i in 1 2 3 4 5 6 7 8; do screencap -p /sdcard/s$i.png; done", timeout=90)
for i in range(1, 9):
    adb("pull", f"/sdcard/s{i}.png", f"{OUT}/9{i}_abertura.png")
time.sleep(10); shot("inicio"); note("inicio")
nav("Biblioteca"); time.sleep(3); shot("biblioteca"); note("biblioteca")
if tap("Teste", wait=4): shot("playlist"); note("playlist")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
