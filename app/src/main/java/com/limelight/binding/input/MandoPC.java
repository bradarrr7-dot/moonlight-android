package com.limelight.binding.input;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.ControllerPacket;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.input.MouseButtonPacket;

import java.util.HashSet;

/**
 * Convierte el mando (Xbox, DualSense u otro) en teclado y mouse de PC.
 * Cada boton guarda un codigo en las preferencias "mando_pc": un codigo virtual de Windows,
 * o negativo para los botones del mouse (-1 izquierdo, -2 medio, -3 derecho)
 * y la rueda (-10 arriba, -11 abajo). 0 significa sin accion.
 */
public class MandoPC {
    private static final int[] BOTONES = {
            ControllerPacket.A_FLAG, ControllerPacket.B_FLAG, ControllerPacket.X_FLAG, ControllerPacket.Y_FLAG,
            ControllerPacket.LB_FLAG, ControllerPacket.RB_FLAG, ControllerPacket.LS_CLK_FLAG, ControllerPacket.RS_CLK_FLAG,
            ControllerPacket.UP_FLAG, ControllerPacket.DOWN_FLAG, ControllerPacket.LEFT_FLAG, ControllerPacket.RIGHT_FLAG,
            ControllerPacket.PLAY_FLAG, ControllerPacket.BACK_FLAG};
    private static final String[] NOMBRES = {"a", "b", "x", "y", "lb", "rb", "ls", "rs",
            "arriba", "abajo", "izquierda", "derecha", "start", "select"};

    public static final String[] PERFILES = {"MINECRAFT", "OTROS JUEGOS", "PERSONAL", "MANDO NORMAL"};
    public static final int SIN_CONVERTIR = 3;

    /* Mismo orden que NOMBRES, mas lt y rt al final. */
    private static final int[][] DE_FABRICA = {
            {0x20, 'Q', 'F', 'E', -10, -11, 0xA2, 0xA0, 0x74, 'Q', 'T', 0x72, 0x1B, 0x09, -3, -1},
            {0x20, 0xA2, 'R', 'E', 'Q', 'F', 0xA0, 'V', '1', '2', '3', '4', 0x1B, 0x09, -3, -1}};

    public static int deFabrica(int perfil, String nombre) {
        int[] fila = DE_FABRICA[perfil == 1 ? 1 : 0];
        if (nombre.equals("lt")) return fila[14];
        if (nombre.equals("rt")) return fila[15];
        for (int i = 0; i < NOMBRES.length; i++) {
            if (NOMBRES[i].equals(nombre)) return fila[i];
        }
        return 0;
    }

    private int codigo(String nombre) {
        int perfil = prefs.getInt("perfil", 0);
        return prefs.getInt("p" + perfil + "_" + nombre, deFabrica(perfil, nombre));
    }

    private final NvConnection conn;
    private final Context contexto;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final HashSet<Integer> apretados = new HashSet<>();
    private float mouseX, mouseY, restoX, restoY;
    private boolean moviendo;

    public MandoPC(Context context, NvConnection conn) {
        this.conn = conn;
        this.contexto = context;
        this.prefs = context.getSharedPreferences("mando_pc", Context.MODE_PRIVATE);
    }

    public boolean activo() {
        return prefs.getInt("perfil", 0) != SIN_CONVERTIR;
    }

    public synchronized void aplicar(int mapa, int gatilloIzq, int gatilloDer, short lx, short ly, short rx, short ry) {
        HashSet<Integer> ahora = new HashSet<>();
        for (int i = 0; i < BOTONES.length; i++) {
            if ((mapa & BOTONES[i]) != 0) {
                ahora.add(codigo(NOMBRES[i]));
            }
        }
        if (gatilloIzq > 60) ahora.add(codigo("lt"));
        if (gatilloDer > 60) ahora.add(codigo("rt"));
        if (ly > 12000) ahora.add((int) 'W');
        if (ly < -12000) ahora.add((int) 'S');
        if (lx < -12000) ahora.add((int) 'A');
        if (lx > 12000) ahora.add((int) 'D');
        ahora.remove(0);

        for (int codigo : apretados) {
            if (!ahora.contains(codigo)) enviar(codigo, false);
        }
        for (int codigo : ahora) {
            if (!apretados.contains(codigo)) enviar(codigo, true);
        }
        /* Al soltar el boton del chat aparece el teclado en pantalla; el de ESC lo cierra. */
        if (contexto instanceof com.limelight.Game) {
            if (apretados.contains((int) 'T') && !ahora.contains((int) 'T')) teclado(true);
            if (apretados.contains(0x1B) && !ahora.contains(0x1B)) teclado(false);
        }
        apretados.clear();
        apretados.addAll(ahora);

        mouseX = curva(rx);
        mouseY = -curva(ry);
        if (!moviendo && (mouseX != 0 || mouseY != 0)) {
            moviendo = true;
            handler.post(mover);
        }
    }

    private void teclado(boolean mostrar) {
        handler.post(() -> ((com.limelight.Game) contexto).mostrarTecladoPC(mostrar));
    }

    /** Suelta todo, para que no quede ninguna tecla trabada en la PC. */
    public synchronized void soltar() {
        aplicar(0, 0, 0, (short) 0, (short) 0, (short) 0, (short) 0);
    }

    private static float curva(short valor) {
        float v = valor / 32767f;
        float m = Math.abs(v);
        if (m < 0.12f) return 0;
        float n = Math.min(1f, (m - 0.12f) / 0.88f);
        return Math.signum(v) * n * n;
    }

    private final Runnable mover = new Runnable() {
        @Override
        public void run() {
            synchronized (MandoPC.this) {
                if (mouseX == 0 && mouseY == 0) {
                    moviendo = false;
                    return;
                }
                float velocidad = prefs.getInt("sensibilidad", 14);
                restoX += mouseX * velocidad;
                restoY += mouseY * velocidad;
                short dx = (short) restoX;
                short dy = (short) restoY;
                restoX -= dx;
                restoY -= dy;
                if (dx != 0 || dy != 0) conn.sendMouseMove(dx, dy);
                handler.postDelayed(this, 8);
            }
        }
    };

    private void enviar(int codigo, boolean abajo) {
        if (codigo == -10 || codigo == -11) {
            if (abajo) conn.sendMouseScroll((byte) (codigo == -10 ? 1 : -1));
        } else if (codigo < 0) {
            byte boton = codigo == -1 ? MouseButtonPacket.BUTTON_LEFT
                    : codigo == -2 ? MouseButtonPacket.BUTTON_MIDDLE : MouseButtonPacket.BUTTON_RIGHT;
            if (abajo) conn.sendMouseButtonDown(boton);
            else conn.sendMouseButtonUp(boton);
        } else {
            conn.sendKeyboardInput((short) (0x8000 | codigo),
                    abajo ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, (byte) 0, (byte) 0);
        }
    }
}
