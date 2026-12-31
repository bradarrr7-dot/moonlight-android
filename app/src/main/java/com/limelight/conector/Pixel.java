package com.limelight.conector;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.Random;

/** Dibujo propio en estilo pixelado: letras 5x7, botones de piedra y fondo de bloques. */
final class Pixel {
    private static final String ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.-+/?!() ";
    /* Cada letra son 7 filas de 5 bits, escritas como 7 caracteres en base 32. */
    private static final String[] G = {
            "EHHVHHH", "UHHUHHU", "EHGGGHE", "UHHHHHU", "VGGUGGV", "VGGUGGG", "EHGNHHF", "HHHVHHH",
            "E44444E", "72222IC", "HIKOKIH", "GGGGGGV", "HRLLHHH", "HHPLJHH", "EHHHHHE", "UHHUGGG",
            "EHHHLID", "UHHUKIH", "FGGE11U", "V444444", "HHHHHHE", "HHHHHA4", "HHHLLLA", "HHA4AHH",
            "HHA4444", "V1248GV",
            "EHJLPHE", "4C4444E", "EH1248V", "V2421HE", "26AIV22", "VGU11HE", "68GUHHE", "V124888",
            "EHHEHHE", "EHHF12C",
            "0CC0CC0", "00000CC", "000V000", "044V440", "01248G0", "EH12404", "4444404",
            "2488842", "8422248", "0000000"};

    static final Paint P = new Paint();

    static float ancho(String s, float u) {
        return s.length() * 6 * u - u;
    }

    static void texto(Canvas c, String s, float x, float y, float u, int color, boolean sombra) {
        if (sombra) texto(c, s, x + u, y + u, u, 0xFF2A2A2A, false);
        P.setColor(color);
        for (int i = 0; i < s.length(); i++) {
            int n = ABC.indexOf(Character.toUpperCase(sinAcento(s.charAt(i))));
            if (n < 0) continue;
            for (int f = 0; f < 7; f++) {
                int bits = Character.digit(G[n].charAt(f), 32);
                for (int k = 0; k < 5; k++) {
                    if ((bits & (16 >> k)) != 0) {
                        float px = x + i * 6 * u + k * u, py = y + f * u;
                        c.drawRect(px, py, px + u + 0.5f, py + u + 0.5f, P);
                    }
                }
            }
        }
    }

    private static char sinAcento(char ch) {
        int i = "áéíóúñÁÉÍÓÚÑ".indexOf(ch);
        return i < 0 ? ch : "aeiounAEIOUN".charAt(i);
    }

    static void fondo(Canvas c, int w, int h, float u) {
        Random r = new Random(7);
        float lado = u * 4;
        int[] tonos = {0xFF23303A, 0xFF27353F, 0xFF1F2B34, 0xFF2B3A45};
        for (float y = 0; y < h; y += lado) {
            for (float x = 0; x < w; x += lado) {
                P.setColor(tonos[r.nextInt(tonos.length)]);
                c.drawRect(x, y, x + lado + 1, y + lado + 1, P);
            }
        }
    }

    static float unidad(Context c) {
        return Math.max(2f, Math.round(c.getResources().getDisplayMetrics().density * 1.6f));
    }

    static class Titulo extends View {
        private final String texto;
        private final int escala;
        private final int color;

        Titulo(Context c, String texto, int escala, int color) {
            super(c);
            this.texto = texto;
            this.escala = escala;
            this.color = color;
        }

        private float u(int w) {
            return Math.min(unidad(getContext()) * escala, w / (ancho(texto, 1) + 2));
        }

        @Override
        protected void onMeasure(int wm, int hm) {
            int w = MeasureSpec.getSize(wm);
            setMeasuredDimension(w, (int) (u(w) * 11));
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = u(getWidth());
            texto(c, texto, (getWidth() - ancho(texto, u)) / 2, u * 2, u, color, true);
        }
    }

    static class Boton extends View {
        private String texto;
        private boolean apretado;

        Boton(Context c, String texto, Runnable accion) {
            super(c);
            this.texto = texto;
            setFocusable(true);
            setClickable(true);
            setOnClickListener(v -> accion.run());
        }

        void setTexto(String t) {
            texto = t;
            invalidate();
        }

        @Override
        protected void onMeasure(int wm, int hm) {
            setMeasuredDimension(MeasureSpec.getSize(wm), (int) (unidad(getContext()) * 16));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            apretado = e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE;
            invalidate();
            return super.onTouchEvent(e);
        }

        @Override
        protected void onFocusChanged(boolean f, int d, android.graphics.Rect r) {
            super.onFocusChanged(f, d, r);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = unidad(getContext());
            int w = getWidth(), h = getHeight();
            boolean marcado = apretado || isFocused();
            P.setColor(marcado ? 0xFFFFFFFF : 0xFF000000);
            c.drawRect(0, 0, w, h, P);
            P.setColor(marcado ? 0xFFAAB7FF : 0xFFAAAAAA);
            c.drawRect(u, u, w - u, h - u, P);
            P.setColor(0xFF555555);
            c.drawRect(u * 2, h - u * 3, w - u, h - u, P);
            c.drawRect(w - u * 2, u * 2, w - u, h - u, P);
            P.setColor(marcado ? 0xFF6D78B8 : 0xFF6F6F6F);
            c.drawRect(u * 2, u * 2, w - u * 2, h - u * 3, P);
            float t = Math.min(u * 1.2f, (w - u * 6) / ancho(texto, 1));
            texto(c, texto, (w - ancho(texto, t)) / 2, (h - 7 * t - u) / 2, t,
                    marcado ? 0xFFFFFFA0 : 0xFFFFFFFF, true);
        }
    }

    /** Columna centrada y desplazable sobre el fondo de bloques. */
    static LinearLayout pantalla(Activity a) {
        LinearLayout columna = new LinearLayout(a) {
            @Override
            protected void onMeasure(int wm, int hm) {
                int max = (int) (unidad(getContext()) * 150);
                int w = MeasureSpec.getSize(wm);
                int lado = Math.max((int) (unidad(getContext()) * 6), (w - max) / 2);
                setPadding(lado, getPaddingTop(), lado, getPaddingBottom());
                super.onMeasure(wm, hm);
            }
        };
        columna.setOrientation(LinearLayout.VERTICAL);
        columna.setPadding(0, (int) (unidad(a) * 8), 0, (int) (unidad(a) * 8));
        ScrollView scroll = new ScrollView(a) {
            @Override
            protected void onDraw(Canvas c) {
                c.save();
                c.translate(0, getScrollY());
                fondo(c, getWidth(), getHeight(), unidad(getContext()));
                c.restore();
            }
        };
        scroll.setWillNotDraw(false);
        scroll.setFillViewport(true);
        scroll.addView(columna, new ViewGroup.LayoutParams(-1, -2));
        a.setContentView(scroll);
        return columna;
    }

    static void agregar(LinearLayout l, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = (int) (unidad(l.getContext()) * 3);
        l.addView(v, p);
    }
}
