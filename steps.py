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
sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
for i in range(5):
    time.sleep(0.25); shot(f"abertura_{i}")
time.sleep(10); shot("boas_vindas")
for label in ("Iniciar configuração", "Sim", "Continuar", "Continuar", "Finalizar"):
    if not tap(label, wait=3, tries=3):
        note("parado"); shot("parado")
time.sleep(15); shot("inicio"); note("inicio")
swipe_up(); shot("inicio_2")
swipe_up(); shot("inicio_3")
tap("Pesquisar"); time.sleep(3); shot("pesquisar"); note("pesquisar")
tap("Biblioteca"); time.sleep(4); shot("biblioteca"); note("biblioteca")
tap("Pesquisar"); time.sleep(2)
f = next((n for n in nodes() if n.get("class") == "android.widget.EditText"), None)
if f is not None:
    x, y = center(f); tap_xy(x, y)
else:
    tap_xy(540, 200)
sh("input text 'samba'"); time.sleep(3); shot("sugestoes"); note("sugestoes")
sh("input keyevent 66"); time.sleep(8); shot("resultados"); note("resultados")
open(f"{OUT}/logcat.txt", "w").write(sh("logcat -d -v time *:W", timeout=90)[-400000:])
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done")
