package com.limelight.conector;

import android.os.Handler;
import android.os.Looper;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;

/**
 * Chat de Minecraft con el teclado tactil de Windows: la primera vez manda T y Win+Ctrl+O,
 * la segunda solo vuelve a mandar Win+Ctrl+O para cerrar el teclado.
 */
public final class Chat {
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static boolean abierto;

    private Chat() {
    }

    public static void reiniciar() {
        abierto = false;
    }

    public static void alternar(NvConnection conn) {
        if (conn == null) return;
        if (abierto) {
            cerrar(conn);
            return;
        }
        abierto = true;
        tecla(conn, 'T', true, 0);
        tecla(conn, 'T', false, 0);
        H.postDelayed(() -> teclado(conn), 250);
    }

    public static void cerrar(NvConnection conn) {
        if (conn == null || !abierto) return;
        abierto = false;
        teclado(conn);
    }

    private static void teclado(NvConnection conn) {
        byte ctrl = KeyboardPacket.MODIFIER_CTRL;
        byte ambos = (byte) (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_META);
        tecla(conn, 0xA2, true, ctrl);
        tecla(conn, 0x5B, true, ambos);
        tecla(conn, 'O', true, ambos);
        H.postDelayed(() -> {
            tecla(conn, 'O', false, ambos);
            tecla(conn, 0x5B, false, ctrl);
            tecla(conn, 0xA2, false, 0);
        }, 60);
    }

    private static void tecla(NvConnection conn, int codigo, boolean abajo, int modificadores) {
        conn.sendKeyboardInput((short) (0x8000 | codigo),
                abajo ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, (byte) modificadores, (byte) 0);
    }
}
