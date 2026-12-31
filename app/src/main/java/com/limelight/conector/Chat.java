package com.limelight.conector;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;

/**
 * Teclado tactil de Windows: el celular solo manda F24 y la app de la PC decide si abrirlo
 * (con el chat) o cerrarlo. La PC tambien lo cierra sola al apretar Enter o Esc.
 */
public final class Chat {
    private static final int F24 = 0x87;

    private Chat() {
    }

    public static void alternar(NvConnection conn) {
        if (conn == null) return;
        conn.sendKeyboardInput((short) (0x8000 | F24), KeyboardPacket.KEY_DOWN, (byte) 0, (byte) 0);
        conn.sendKeyboardInput((short) (0x8000 | F24), KeyboardPacket.KEY_UP, (byte) 0, (byte) 0);
    }
}
