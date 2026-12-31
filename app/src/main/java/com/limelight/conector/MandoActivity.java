package com.limelight.conector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;

import com.limelight.binding.input.MandoPC;

/** Cambia que hace cada boton del mando, con perfiles. */
public class MandoActivity extends Activity {
    private static final String[] BOTONES = {"a", "b", "x", "y", "lb", "rb", "lt", "rt", "ls", "rs",
            "arriba", "abajo", "izquierda", "derecha", "start", "select"};
    private static final String[] ETIQUETAS = {"A / CRUZ", "B / CIRCULO", "X / CUADRADO", "Y / TRIANGULO",
            "LB / L1", "RB / R1", "LT / L2", "RT / R2", "PALANCA IZQ (CLICK)", "PALANCA DER (CLICK)",
            "CRUCETA ARRIBA", "CRUCETA ABAJO", "CRUCETA IZQ", "CRUCETA DER", "START / OPTIONS", "SELECT / CREATE"};
    private static final String[] ACCIONES;
    private static final int[] CODIGOS;

    static {
        StringBuilder n = new StringBuilder("Nada;Clic izquierdo;Clic derecho;Clic medio;Rueda arriba;Rueda abajo;"
                + "Espacio;Shift;Ctrl;Alt;Enter;Esc;Tab;F1;F3;F5;Chat con teclado de Windows");
        int[] fijos = {0, -1, -3, -2, -10, -11, 0x20, 0xA0, 0xA2, 0xA4, 0x0D, 0x1B, 0x09, 0x70, 0x72, 0x74, -20};
        int[] todos = new int[fijos.length + 36];
        System.arraycopy(fijos, 0, todos, 0, fijos.length);
        int i = fijos.length;
        for (char ch = 'A'; ch <= 'Z'; ch++, i++) {
            n.append(';').append(ch);
            todos[i] = ch;
        }
        for (char ch = '0'; ch <= '9'; ch++, i++) {
            n.append(';').append(ch);
            todos[i] = ch;
        }
        ACCIONES = n.toString().split(";");
        CODIGOS = todos;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        construir();
    }

    private void construir() {
        final SharedPreferences p = getSharedPreferences("mando_pc", MODE_PRIVATE);
        final int perfil = p.getInt("perfil", 0);
        LinearLayout l = Pixel.pantalla(this);
        Pixel.agregar(l, new Pixel.Titulo(this, "BOTONES DEL MANDO", 2, 0xFFFFFFFF));
        Pixel.agregar(l, new Pixel.Boton(this, "PERFIL: " + MandoPC.PERFILES[perfil], () -> {
            p.edit().putInt("perfil", (perfil + 1) % MandoPC.PERFILES.length).apply();
            construir();
        }));
        if (perfil == MandoPC.SIN_CONVERTIR) {
            Pixel.agregar(l, new Pixel.Titulo(this, "EL MANDO LLEGA A LA PC COMO MANDO", 1, 0xFFFFFF55));
            return;
        }
        final int vel = p.getInt("sensibilidad", 14);
        Pixel.agregar(l, new Pixel.Boton(this, "VELOCIDAD DE CAMARA: " + vel, () -> {
            p.edit().putInt("sensibilidad", vel >= 30 ? 6 : vel + 4).apply();
            construir();
        }));
        for (int i = 0; i < BOTONES.length; i++) {
            final String clave = "p" + perfil + "_" + BOTONES[i];
            final int actual = p.getInt(clave, MandoPC.deFabrica(perfil, BOTONES[i]));
            int elegido = 0;
            for (int k = 0; k < CODIGOS.length; k++) {
                if (CODIGOS[k] == actual) elegido = k;
            }
            final int marcado = elegido;
            final String titulo = ETIQUETAS[i];
            Pixel.agregar(l, new Pixel.Boton(this, titulo + ": " + ACCIONES[elegido], () ->
                    new AlertDialog.Builder(this).setTitle(titulo)
                            .setSingleChoiceItems(ACCIONES, marcado, (d, k) -> {
                                p.edit().putInt(clave, CODIGOS[k]).apply();
                                d.dismiss();
                                construir();
                            }).show()));
        }
        Pixel.agregar(l, new Pixel.Boton(this, "RESTAURAR ESTE PERFIL", () -> {
            SharedPreferences.Editor e = p.edit();
            for (String b : BOTONES) e.remove("p" + perfil + "_" + b);
            e.apply();
            construir();
        }));
    }
}
