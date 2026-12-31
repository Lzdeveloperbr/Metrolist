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



def ver(): return sh(f"dumpsys package {PKG} | grep -m1 versionName").strip()


log("runner sees", subprocess.run("curl -sS -D - -o /dev/null https://api.github.com/repos/Lzdeveloperbr/Metrolist/releases | grep -i '^HTTP\\|ratelimit'", shell=True, capture_output=True, text=True).stdout.replace("\r", "").replace("\n", " | "))
log("install old", adb("install", "-r", "-g", "app.apk", timeout=240).strip()); log("version", ver()); launch(12)
if find("está disponível", exact=False) is None: onboard()
for i in range(10):
    if find("está disponível", exact=False) is not None: break
    time.sleep(2)
shot("aviso"); note("aviso")
start = ver()
if not tap("Atualizar", wait=2):
    log("runner sees", subprocess.run("curl -sS -D - -o /dev/null https://api.github.com/repos/Lzdeveloperbr/Metrolist/releases | grep -i '^HTTP\\|ratelimit'", shell=True, capture_output=True, text=True).stdout.replace("\r", "").replace("\n", " | "))
    tap("Perfil", wait=3); tap("Configurações", wait=3)
    for _ in range(5): swipe_up(wait=0.6)
    tap("Atualizações", wait=4); shot("tela_atualizacoes"); note("tela_atualizacoes")
    tap("Atualização do app", wait=5); shot("detalhes"); note("detalhes")
    for turn in range(4):
        if find("Baixar", "Atualizar", "Instalar") is not None: break
        tap("Tentar novamente", "Buscar por atualizações", "Buscar atualizações", wait=10); shot(f"depois_de_buscar_{turn}"); note("depois_de_buscar")
    tap("Atualizar", "Baixar", "Instalar", wait=3)
last = None
for i in range(70):
    now = ver()
    if now and now != start: log("updated to", now); break
    ns = nodes(); t = [n.get("text") or n.get("content-desc") or "" for n in ns]
    key = " | ".join(x for x in t if x)[:160]
    if key != last:
        last = key; shot(f"passo_{i}"); log("screen", key)
    pk = {n.get("package") for n in ns}
    if any("packageinstaller" in (p or "") for p in pk):
        for label in ("Atualizar", "Instalar", "Continuar"):
            if find(label, ns=ns) is not None: tap(label, wait=3); break
        else:
            tap("Configurações", "Configurações", wait=3)
    elif any("settings" in (p or "") for p in pk):
        n = next((n for n in ns if "Permitir" in (n.get("text") or "")), None)
        if n is not None: tap_xy(*center(n), wait=2)
        shot("permissao"); back(wait=3)
    elif find("Instalar", "Baixar", ns=ns) is not None: tap("Instalar", "Baixar", wait=3)
    elif find("Configurações", ns=ns) is not None and find("Cancelar", ns=ns) is not None: tap("Configurações", wait=3)
    time.sleep(1.5)
log("final version", ver()); time.sleep(6); shot("logo_depois"); note("logo_depois")
launch(12); shot("nova_versao"); note("nova_versao")
tap("OK", "Fechar", "Entendi", wait=2); shot("nova_inicio")
sh("input keyevent 3"); time.sleep(2); sh("input swipe 540 1900 540 600 300"); time.sleep(3); shot("gaveta")
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done"); LIVE.terminate()
raw = open(f"{OUT}/live.txt", "rb").read(); open(f"{OUT}/live.txt", "wb").write(raw[-900000:])
