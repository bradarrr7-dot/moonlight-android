# Instala el APK en el emulador, abre cada pantalla y guarda capturas y errores.
mkdir -p capturas
adb install -r app/build/outputs/apk/nonRoot_game/debug/*x86_64*.apk
P=com.limelight.noirdebug
A=$P/com.limelight.conector.MenuActivity
adb shell am start -n $A; sleep 20
adb exec-out screencap -p > capturas/menu.png
adb shell am start -n $A --ez vista_tactil true; sleep 8
adb exec-out screencap -p > capturas/tactil.png
adb shell input keyevent 4; sleep 3
# Boton "BOTONES DEL MANDO": se busca en la captura al revisar; aqui se navega con el teclado.
adb shell input keyevent 61 61 61 66; sleep 6
adb exec-out screencap -p > capturas/otra.png
adb logcat -d -s AndroidRuntime:E > capturas/errores.txt
