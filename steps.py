log("device", sh("getprop ro.product.cpu.abilist").strip())
adb("root"); time.sleep(4); adb("wait-for-device")
sh("setprop persist.sys.locale pt-BR; settings put system system_locales pt-BR")
sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
sh("stop; sleep 2; start"); time.sleep(10)
for _ in range(90):
    if sh("getprop sys.boot_completed").strip() == "1" and "mCurrentFocus" in sh("dumpsys window | grep mCurrentFocus"):
        break
    time.sleep(2)
time.sleep(8)
sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent 82")
log("locale", sh("getprop persist.sys.locale").strip())
log("install", adb("install", "-r", "-g", "apk/Batuque.apk", timeout=240).strip())
sh("logcat -c")
sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
time.sleep(0.8); shot("abertura")
time.sleep(12); shot("boas_vindas"); note("boas_vindas")
for i in range(8):
    if find("Início") is not None and find("Biblioteca") is not None:
        break
    if not tap("Iniciar configuração", "Continuar", "Próximo", "Permitir", "Agora não", "Não", "Concluir", "Começar a ouvir", "Começar", "Pronto", "Pular", wait=3):
        note(f"passo_{i}"); shot(f"passo_{i}_parado")
        break
    shot(f"passo_{i}"); note(f"passo_{i}")
time.sleep(12); shot("inicio"); note("inicio")
swipe_up(); shot("inicio_2")
tap("Pesquisar"); time.sleep(3); shot("pesquisar"); note("pesquisar")
tap("Biblioteca"); time.sleep(3); shot("biblioteca"); note("biblioteca")
open(f"{OUT}/logcat.txt", "w").write(sh("logcat -d -v time *:W", timeout=90)[-400000:])
open(f"{OUT}/crash.txt", "w").write(sh("logcat -d -b crash", timeout=60)[-60000:])
log("done")
