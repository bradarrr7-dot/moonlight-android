# Instala el APK en el emulador, abre cada pantalla y guarda capturas y errores.
mkdir -p capturas
adb install -r app/build/outputs/apk/nonRoot_game/debug/*x86_64*.apk
P=com.limelight.noirdebug
A=$P/com.limelight.conector.MenuActivity
adb shell am start -n $A; sleep 20
adb exec-out screencap -p > capturas/menu.png
# BOTONES DEL MANDO (pantalla pixel_5 de 1080x2340)
adb shell input tap 540 1297; sleep 8
adb exec-out screencap -p > capturas/mando.png
adb shell am start -S -n $A --ez vista_tactil true; sleep 15
adb exec-out screencap -p > capturas/tactil.png
adb logcat -d -s AndroidRuntime:E > capturas/errores.txt
