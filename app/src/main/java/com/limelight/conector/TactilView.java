package com.limelight.conector;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.input.MouseButtonPacket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Controles tactiles para Minecraft Java: palanca (WASD) a la izquierda, camara arrastrando
 * en el resto de la pantalla, botones y barra de 9 espacios.
 */
@SuppressLint("ViewConstructor")
public class TactilView extends View {
    private static final int PALANCA = 1, CAMARA = 2, BOTON = 3;
    private static final int IZQ = -1, DER = -3, TECLADO = -20, OCULTAR = -21;

    private static final class Tecla {
        final String nombre;
        final int codigo;
        final float x, y, r;
        boolean trabada;

        Tecla(String nombre, int codigo, float x, float y, float r) {
            this.nombre = nombre;
            this.codigo = codigo;
            this.x = x;
            this.y = y;
            this.r = r;
        }
    }

    private static final class Dedo {
        int tipo;
        Tecla tecla;
        float x, y, inicioX, inicioY, recorrido;
        long desde;
    }

    private final NvConnection conn;
    private final Runnable abrirTeclado;
    private final java.util.function.Consumer<Boolean> tecladoPC;
    private final List<Tecla> teclas = new ArrayList<>();
    private final Map<Integer, Dedo> dedos = new HashMap<>();
    private final HashSet<Integer> movimiento = new HashSet<>();
    private float u, cx, cy, radio, px, py, restoX, restoY;
    private boolean oculto;

    public TactilView(Context c, NvConnection conn, Runnable abrirTeclado,
                      java.util.function.Consumer<Boolean> tecladoPC) {
        super(c);
        this.conn = conn;
        this.abrirTeclado = abrirTeclado;
        this.tecladoPC = tecladoPC;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        soltarTodo();
        u = Math.min(w / 16f, h / 9f);
        radio = u * 1.5f;
        cx = u * 2.3f;
        cy = h - u * 2.8f;
        px = cx;
        py = cy;
        teclas.clear();
        teclas.add(new Tecla("SALTO", 0x20, w - u * 1.4f, h - u * 2.6f, u * .85f));
        teclas.add(new Tecla("ATACAR", IZQ, w - u * 3.4f, h - u * 3.3f, u * .85f));
        teclas.add(new Tecla("USAR", DER, w - u * 2.4f, h - u * 5.1f, u * .75f));
        teclas.add(new Tecla("AGACH", 0xA0, w - u * 3.6f, h - u * 1.5f, u * .65f));
        teclas.add(new Tecla("INV", 'E', w - u * .9f, h - u * 4.6f, u * .6f));
        teclas.add(new Tecla("SOLTAR", 'Q', w - u * .9f, h - u * 6.2f, u * .6f));
        teclas.add(new Tecla("ESC", 0x1B, u * .9f, u * .9f, u * .55f));
        teclas.add(new Tecla("CHAT", 'T', u * 2.3f, u * .9f, u * .55f));
        teclas.add(new Tecla("ABC", TECLADO, u * 3.7f, u * .9f, u * .55f));
        teclas.add(new Tecla("F5", 0x74, u * 5.1f, u * .9f, u * .55f));
        /* TAB muestra la lista de jugadores mientras queda apretado: un toque la deja fija. */
        teclas.add(new Tecla("JUGADORES", 0x09, u * 6.5f, u * .9f, u * .55f));
        teclas.add(new Tecla("VER", OCULTAR, w / 2f, u * .7f, u * .45f));
        for (int i = 0; i < 9; i++) {
            teclas.add(new Tecla(String.valueOf(i + 1), '1' + i, w / 2f + (i - 4) * u * .82f, h - u * .55f, u * .4f));
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        for (Tecla t : teclas) {
            if (oculto && t.codigo != OCULTAR) continue;
            boolean activa = t.trabada;
            for (Dedo d : dedos.values()) activa |= d.tecla == t;
            Pixel.P.setColor(activa ? 0x99FFFFFF : 0x44000000);
            c.drawRect(t.x - t.r, t.y - t.r, t.x + t.r, t.y + t.r, Pixel.P);
            float e = Math.min(u * .07f, t.r * 1.7f / Pixel.ancho(t.nombre, 1));
            Pixel.texto(c, t.nombre, t.x - Pixel.ancho(t.nombre, e) / 2, t.y - e * 3.5f, e, 0xCCFFFFFF, false);
        }
        if (oculto) return;
        Pixel.P.setColor(0x33FFFFFF);
        c.drawCircle(cx, cy, radio, Pixel.P);
        Pixel.P.setColor(0x77FFFFFF);
        c.drawCircle(px, py, u * .6f, Pixel.P);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int accion = e.getActionMasked();
        int i = e.getActionIndex();
        if (accion == MotionEvent.ACTION_DOWN || accion == MotionEvent.ACTION_POINTER_DOWN) {
            if (!bajar(e.getPointerId(i), e.getX(i), e.getY(i))) return false;
        } else if (accion == MotionEvent.ACTION_MOVE) {
            for (int k = 0; k < e.getPointerCount(); k++) mover(e.getPointerId(k), e.getX(k), e.getY(k));
        } else if (accion == MotionEvent.ACTION_UP || accion == MotionEvent.ACTION_POINTER_UP) {
            subir(e.getPointerId(i), true);
        } else if (accion == MotionEvent.ACTION_CANCEL) {
            soltarTodo();
        }
        invalidate();
        return true;
    }

    private boolean bajar(int id, float x, float y) {
        Dedo d = new Dedo();
        d.x = d.inicioX = x;
        d.y = d.inicioY = y;
        d.desde = System.currentTimeMillis();
        for (Tecla t : teclas) {
            if (oculto && t.codigo != OCULTAR) continue;
            if (Math.abs(x - t.x) <= t.r && Math.abs(y - t.y) <= t.r) {
                d.tipo = BOTON;
                d.tecla = t;
                if (t.codigo == OCULTAR) {
                    soltarTodo();
                    oculto = !oculto;
                    return true;
                }
                dedos.put(id, d);
                if (t.codigo == TECLADO) return true;
                if (t.codigo == 0xA0 || t.codigo == 0x09) {
                    t.trabada = !t.trabada;
                    enviar(t.codigo, t.trabada);
                } else {
                    enviar(t.codigo, true);
                }
                return true;
            }
        }
        /* Con los controles ocultos se deja pasar el toque al manejo normal de Moonlight. */
        if (oculto) return !dedos.isEmpty();
        d.tipo = Math.hypot(x - cx, y - cy) < radio * 1.6f ? PALANCA : CAMARA;
        dedos.put(id, d);
        if (d.tipo == PALANCA) palanca(x, y);
        return true;
    }

    private void mover(int id, float x, float y) {
        Dedo d = dedos.get(id);
        if (d == null) return;
        float dx = x - d.x, dy = y - d.y;
        d.x = x;
        d.y = y;
        d.recorrido += Math.abs(dx) + Math.abs(dy);
        if (d.tipo == PALANCA) {
            palanca(x, y);
            return;
        }
        /* Arrastrar sobre ATACAR, USAR o SALTO tambien gira la camara. */
        if (d.tipo == CAMARA || d.tecla.codigo == IZQ || d.tecla.codigo == DER || d.tecla.codigo == 0x20) {
            float k = 900f / getHeight();
            restoX += dx * k;
            restoY += dy * k;
            short sx = (short) restoX, sy = (short) restoY;
            restoX -= sx;
            restoY -= sy;
            if (conn != null && (sx != 0 || sy != 0)) conn.sendMouseMove(sx, sy);
        }
    }

    private void subir(int id, boolean toque) {
        Dedo d = dedos.remove(id);
        if (d == null) return;
        if (d.tipo == PALANCA) {
            px = cx;
            py = cy;
            direccion(new HashSet<>());
        } else if (d.tipo == BOTON) {
            if (d.tecla.codigo == TECLADO) abrirTeclado.run();
            else if (d.tecla.codigo != 0xA0 && d.tecla.codigo != 0x09) {
                enviar(d.tecla.codigo, false);
                /* CHAT abre el chat y el teclado en pantalla; ESC los cierra. */
                if (toque && d.tecla.codigo == 'T') tecladoPC.accept(true);
                if (toque && d.tecla.codigo == 0x1B) tecladoPC.accept(false);
            }
        } else if (toque && d.recorrido < u * .3f && System.currentTimeMillis() - d.desde < 250) {
            enviar(IZQ, true);
            postDelayed(() -> enviar(IZQ, false), 40);
        }
    }

    private void palanca(float x, float y) {
        float dx = x - cx, dy = y - cy;
        float m = (float) Math.hypot(dx, dy);
        float tope = Math.min(1, radio / Math.max(m, 1));
        px = cx + dx * tope;
        py = cy + dy * tope;
        HashSet<Integer> ahora = new HashSet<>();
        if (dy < -radio * .35f) ahora.add((int) 'W');
        if (dy > radio * .35f) ahora.add((int) 'S');
        if (dx < -radio * .35f) ahora.add((int) 'A');
        if (dx > radio * .35f) ahora.add((int) 'D');
        /* Empujar bien hacia arriba, mas alla del circulo, es correr. */
        if (dy < -radio * 1.35f) ahora.add(0xA2);
        direccion(ahora);
    }

    private void direccion(HashSet<Integer> ahora) {
        for (int c : movimiento) if (!ahora.contains(c)) enviar(c, false);
        for (int c : ahora) if (!movimiento.contains(c)) enviar(c, true);
        movimiento.clear();
        movimiento.addAll(ahora);
    }

    public void soltarTodo() {
        for (Integer id : new ArrayList<>(dedos.keySet())) subir(id, false);
        for (Tecla t : teclas) {
            if (t.trabada) {
                t.trabada = false;
                enviar(t.codigo, false);
            }
        }
    }

    private void enviar(int codigo, boolean abajo) {
        if (conn == null) {
            return;
        }
        if (codigo == IZQ || codigo == DER) {
            byte b = codigo == IZQ ? MouseButtonPacket.BUTTON_LEFT : MouseButtonPacket.BUTTON_RIGHT;
            if (abajo) conn.sendMouseButtonDown(b);
            else conn.sendMouseButtonUp(b);
        } else if (codigo > 0) {
            conn.sendKeyboardInput((short) (0x8000 | codigo),
                    abajo ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, (byte) 0, (byte) 0);
        }
    }
}
