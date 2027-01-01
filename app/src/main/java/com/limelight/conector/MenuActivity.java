package com.limelight.conector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.limelight.PcView;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.StreamSettings;
import com.limelight.utils.ServerHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Menu de inicio de Conector Juegos. */
public class MenuActivity extends Activity {
    private SharedPreferences prefs;
    private ComputerManagerService.ComputerManagerBinder binder;
    private boolean enlazado, ocupado;
    private Pixel.Titulo estado;
    private LinearLayout columna;
    private Pixel.Boton botonTactil;

    private final ServiceConnection conexion = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName n, IBinder service) {
            final ComputerManagerService.ComputerManagerBinder b =
                    (ComputerManagerService.ComputerManagerBinder) service;
            new Thread(() -> {
                b.waitForReady();
                binder = b;
            }).start();
        }

        @Override
        public void onServiceDisconnected(ComponentName n) {
            binder = null;
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("conector", MODE_PRIVATE);

        /* Vista previa de los controles tactiles, sin conexion. */
        if (getIntent().getBooleanExtra("vista_tactil", false)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            setContentView(new TactilView(this, null, () -> {
            }));
            return;
        }

        /* Moonlight necesita saber la placa de video para elegir bien el decodificador. */
        final GlPreferences gl = GlPreferences.readPreferences(this);
        if (!gl.savedFingerprint.equals(Build.FINGERPRINT) || gl.glRenderer.isEmpty()) {
            GLSurfaceView v = new GLSurfaceView(this);
            v.setRenderer(new GLSurfaceView.Renderer() {
                @Override
                public void onSurfaceCreated(GL10 g, EGLConfig c) {
                    gl.glRenderer = g.glGetString(GL10.GL_RENDERER);
                    gl.savedFingerprint = Build.FINGERPRINT;
                    gl.writePreferences();
                    runOnUiThread(() -> construir());
                }

                @Override
                public void onSurfaceChanged(GL10 g, int w, int h) {
                }

                @Override
                public void onDrawFrame(GL10 g) {
                }
            });
            setContentView(v);
        } else {
            construir();
        }
        enlazado = bindService(new Intent(this, ComputerManagerService.class), conexion, BIND_AUTO_CREATE);
    }

    private void construir() {
        columna = Pixel.pantalla(this);
        columna.setGravity(Gravity.CENTER_VERTICAL);
        Pixel.agregar(columna, new Pixel.Titulo(this, "CONECTOR", 4, 0xFFD8D8D8));
        Pixel.agregar(columna, new Pixel.Titulo(this, "JUEGOS", 4, 0xFF7FD46B));
        estado = new Pixel.Titulo(this, "", 1, 0xFFFFFF55);
        Pixel.agregar(columna, estado);
        activarTailscale();
        Pixel.agregar(columna, new Pixel.Boton(this, "JUGAR", this::jugar));
        Pixel.agregar(columna, new Pixel.Boton(this, "VINCULAR PC", this::pedirCodigo));
        Pixel.agregar(columna, new Pixel.Boton(this, "DIRECCION DE AFUERA", this::pedirDireccion));
        Pixel.agregar(columna, new Pixel.Boton(this, "BOTONES DEL MANDO",
                () -> startActivity(new Intent(this, MandoActivity.class))));
        botonTactil = new Pixel.Boton(this, "", () -> {
            prefs.edit().putBoolean("tactil", !prefs.getBoolean("tactil", true)).apply();
            refrescar();
        });
        Pixel.agregar(columna, botonTactil);
        Pixel.agregar(columna, new Pixel.Boton(this, "VER CONTROLES TACTILES",
                () -> startActivity(new Intent(this, MenuActivity.class).putExtra("vista_tactil", true))));
        Pixel.agregar(columna, new Pixel.Boton(this, "AJUSTES DE VIDEO",
                () -> startActivity(new Intent(this, StreamSettings.class))));
        Pixel.agregar(columna, new Pixel.Boton(this, "MODO AVANZADO",
                () -> startActivity(new Intent(this, PcView.class))));
        recientes = new android.widget.LinearLayout(this);
        recientes.setOrientation(android.widget.LinearLayout.VERTICAL);
        columna.addView(recientes, new android.widget.LinearLayout.LayoutParams(-1, -2));
        refrescar();
    }

    private void refrescar() {
        botonTactil.setTexto("TACTIL: " + (prefs.getBoolean("tactil", true) ? "SI" : "NO"));
        String pc = prefs.getString("nombre", null);
        decir(pc == null ? "SIN PC VINCULADA" : "PC: " + pc);
        recordar();
        mostrarRecientes();
    }

    private static final String[] DATOS_PC = {"uuid", "token", "nombre", "lan", "ts"};
    private android.widget.LinearLayout recientes;

    private org.json.JSONArray listaRecientes() {
        try {
            return new org.json.JSONArray(prefs.getString("recientes", "[]"));
        } catch (org.json.JSONException e) {
            return new org.json.JSONArray();
        }
    }

    /** Pone la PC actual primera en la lista de recientes (como mucho 5). */
    private void recordar() {
        if (!prefs.contains("uuid")) return;
        try {
            org.json.JSONObject actual = new org.json.JSONObject();
            for (String k : DATOS_PC) actual.put(k, prefs.getString(k, "-"));
            org.json.JSONArray antes = listaRecientes(), ahora = new org.json.JSONArray().put(actual);
            for (int i = 0; i < antes.length() && ahora.length() < 5; i++) {
                org.json.JSONObject o = antes.getJSONObject(i);
                if (!o.optString("uuid").equals(actual.optString("uuid"))) ahora.put(o);
            }
            prefs.edit().putString("recientes", ahora.toString()).apply();
        } catch (org.json.JSONException ignorado) {
        }
    }

    private void mostrarRecientes() {
        if (recientes == null) return;
        recientes.removeAllViews();
        org.json.JSONArray lista = listaRecientes();
        if (lista.length() == 0) return;
        Pixel.agregar(recientes, new Pixel.Titulo(this, "COMPUS RECIENTES", 1, 0xFFD8D8D8));
        for (int i = 0; i < lista.length(); i++) {
            org.json.JSONObject o = lista.optJSONObject(i);
            if (o == null) continue;
            String nombre = o.optString("nombre");
            if (o.optString("uuid").equals(prefs.getString("uuid", ""))) nombre = "> " + nombre;
            Pixel.agregar(recientes, new Pixel.Boton(this, nombre, () -> {
                if (ocupado) return;
                android.content.SharedPreferences.Editor e = prefs.edit();
                for (String k : DATOS_PC) e.putString(k, o.optString(k, "-"));
                e.apply();
                refrescar();
                jugar();
            }));
        }
    }

    private void decir(String texto) {
        runOnUiThread(() -> {
            if (estado == null) return;
            int i = columna.indexOfChild(estado);
            Pixel.Titulo nuevo = new Pixel.Titulo(this, texto, 1, 0xFFFFFF55);
            nuevo.setLayoutParams(estado.getLayoutParams());
            columna.removeViewAt(i);
            columna.addView(nuevo, i);
            estado = nuevo;
        });
    }

    private void avisar(String mensaje) {
        runOnUiThread(() -> {
            if (!isFinishing()) {
                new AlertDialog.Builder(this).setMessage(mensaje).setPositiveButton("OK", null).show();
            }
        });
    }

    private interface Tarea {
        void correr() throws Exception;
    }

    private void enSegundoPlano(Tarea t) {
        if (ocupado || binder == null) return;
        ocupado = true;
        new Thread(() -> {
            try {
                t.correr();
            } catch (Exception e) {
                avisar("Algo falló: " + e.getMessage());
            }
            ocupado = false;
            runOnUiThread(this::refrescar);
        }).start();
    }

    private void pedirCodigo() {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_NUMBER);
        campo.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        campo.setGravity(Gravity.CENTER);
        campo.setTextSize(32);
        new AlertDialog.Builder(this)
                .setTitle("Código de 5 números que muestra la PC")
                .setView(campo)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Vincular", (d, w) -> {
                    String codigo = campo.getText().toString();
                    if (codigo.length() == 5) enSegundoPlano(() -> vincular(codigo));
                    else avisar("Son 5 números.");
                }).show();
    }

    /** Direccion de Tailscale de la PC, para cargarla a mano estando fuera de casa. */
    private void pedirDireccion() {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_PHONE);
        campo.setHint("100.x.x.x");
        String actual = prefs.getString("ts", "-");
        if (!actual.equals("-")) campo.setText(actual);
        campo.setGravity(Gravity.CENTER);
        campo.setTextSize(26);
        new AlertDialog.Builder(this)
                .setTitle("Direccion de Tailscale de la PC")
                .setView(campo)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String ip = campo.getText().toString().trim();
                    if (!ip.matches("100(\\.\\d{1,3}){3}")) {
                        avisar("Tiene que ser una direccion como 100.x.x.x");
                        return;
                    }
                    prefs.edit().putString("ts", ip).apply();
                    avisar("Guardada. Con Tailscale activado, toca JUGAR.");
                }).show();
    }

    private void vincular(String codigo) throws Exception {
        decir("BUSCANDO LA PC...");
        String[] r = Red.pedir(Red.difusion(), "HOLA|" + codigo + "|" + Build.MODEL.replace("|", " "), 6000);
        if (r == null) {
            avisar("No encontré la PC. Revisá que la app de PC esté abierta, que los dos estén en el mismo WiFi y que Windows haya permitido la app en el firewall.");
            return;
        }
        if (!r[1].equals("OK") || r.length < 6) {
            avisar(r.length > 2 ? r[2] : "La PC rechazó el código.");
            return;
        }
        final String token = r[2], nombre = r[3], lan = r[4], ts = r[5];
        ComputerDetails pc = agregarPc(lan);
        if (pc == null) {
            avisar("La app de PC contestó, pero Sunshine no. Revisá que Sunshine esté instalado y abierto.");
            return;
        }
        NvHTTP http = http(pc);
        if (http.getPairState() != PairingManager.PairState.PAIRED) {
            decir("AUTORIZANDO EN SUNSHINE...");
            String pin = PairingManager.generatePinString();
            final String[][] respuesta = new String[1][];
            Thread envio = new Thread(() -> respuesta[0] =
                    Red.pedir(Arrays.asList(lan), "PIN|" + token + "|" + pin, 30000));
            envio.start();
            PairingManager pm = http.getPairingManager();
            PairingManager.PairState s = pm.pair(http.getServerInfo(true), pin, null);
            if (s != PairingManager.PairState.PAIRED) {
                envio.join(32000);
                String[] e = respuesta[0];
                avisar("No se pudo vincular. " + (e != null && e.length > 2 ? e[2] : "Revisá la app de PC."));
                return;
            }
            binder.getComputer(pc.uuid).serverCert = pm.getPairedCert();
            binder.invalidateStateForComputer(pc.uuid);
        }
        prefs.edit().putString("uuid", pc.uuid).putString("token", token).putString("nombre", nombre)
                .putString("lan", lan).putString("ts", ts).apply();
        guardar(pc.uuid);
        avisar("Listo. La PC quedó guardada, ya podés tocar JUGAR.");
    }

    /** El servicio de Moonlight escribe en su base de datos mientras consulta la PC. */
    private void guardar(String uuid) throws InterruptedException {
        binder.startPolling(details -> {
        });
        for (int i = 0; i < 20; i++) {
            ComputerDetails c = binder.getComputer(uuid);
            if (c != null && c.pairState == PairingManager.PairState.PAIRED) break;
            Thread.sleep(250);
        }
        Thread.sleep(500);
        binder.stopPolling();
    }

    private ComputerDetails agregarPc(String ip) throws Exception {
        if (ip == null || ip.isEmpty() || ip.equals("-")) return null;
        ComputerDetails d = new ComputerDetails();
        d.manualAddress = new ComputerDetails.AddressTuple(ip, NvHTTP.DEFAULT_HTTP_PORT);
        if (!binder.addComputerBlocking(d) || d.uuid == null) return null;
        ComputerDetails c = binder.getComputer(d.uuid);
        if (c != null && c.activeAddress == null) c.activeAddress = d.activeAddress;
        return c;
    }

    private NvHTTP http(ComputerDetails pc) throws Exception {
        return new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort,
                binder.getUniqueId(), pc.serverCert, PlatformBinding.getCryptoProvider(this));
    }

    /** Pide a la app de Tailscale que se conecte (ya tiene que tener la sesion iniciada). */
    private void activarTailscale() {
        android.content.Intent i = new android.content.Intent("com.tailscale.ipn.CONNECT_VPN");
        i.setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver");
        sendBroadcast(i);
    }

    private void jugar() {
        activarTailscale();
        if (!prefs.contains("uuid")) {
            avisar("Primero vinculá la PC.");
            return;
        }
        enSegundoPlano(() -> {
            decir("CONECTANDO...");
            String lan = prefs.getString("lan", "-"), ts = prefs.getString("ts", "-");
            String token = prefs.getString("token", "");
            List<String> destinos = new ArrayList<>(Red.difusion());
            destinos.add(lan);
            destinos.add(ts);
            /* Abre TLauncher y de paso trae las direcciones actuales. */
            String[] r = Red.pedir(destinos, "JUGAR|" + token, 4000);
            if (r != null && r[1].equals("OK") && r.length >= 4) {
                lan = r[2];
                ts = r[3];
                prefs.edit().putString("lan", lan).putString("ts", ts).apply();
            }
            ComputerDetails pc = agregarPc(lan);
            if (pc == null) pc = agregarPc(ts);
            if (pc == null) {
                avisar("La PC no contesta. Tiene que estar prendida con la app abierta. Fuera de casa, Tailscale tiene que estar activado en el celular y en la PC.");
                return;
            }
            if (!pc.uuid.equals(prefs.getString("uuid", ""))) {
                avisar("Esa dirección es de otra PC. Volvé a vincular.");
                return;
            }
            NvHTTP http = http(pc);
            NvApp app = http.getAppByName("Desktop");
            if (app == null && !http.getAppList().isEmpty()) app = http.getAppList().getFirst();
            if (app == null) {
                avisar("Sunshine no tiene ninguna aplicación para transmitir.");
                return;
            }
            final ComputerDetails destino = pc;
            final NvApp elegida = app;
            runOnUiThread(() -> startActivity(
                    ServerHelper.createStartIntent(this, elegida, destino, binder, false)));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (enlazado) unbindService(conexion);
    }
}
