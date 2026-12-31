package com.limelight.conector;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.nvstream.NvConnection;

/** Boton fijo arriba a la izquierda para el teclado, tambien visible al jugar con mando. */
@SuppressLint("ViewConstructor")
public class BotonTeclado extends View {
    private final NvConnection conn;
    private boolean apretado;

    public BotonTeclado(Context c, NvConnection conn) {
        super(c);
        this.conn = conn;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        Pixel.P.setColor(apretado ? 0x99FFFFFF : 0x66000000);
        c.drawRect(0, 0, w, h, Pixel.P);
        float e = w * .8f / Pixel.ancho("TECLA", 1);
        Pixel.texto(c, "TECLA", (w - Pixel.ancho("TECLA", e)) / 2, h / 2f - e * 3.5f, e, 0xDDFFFFFF, false);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int accion = e.getActionMasked();
        if (accion == MotionEvent.ACTION_DOWN) apretado = true;
        else if (accion == MotionEvent.ACTION_UP) {
            apretado = false;
            Chat.alternar(conn);
        } else if (accion == MotionEvent.ACTION_CANCEL) apretado = false;
        invalidate();
        return true;
    }
}
