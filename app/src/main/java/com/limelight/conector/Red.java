package com.limelight.conector;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Mensajes UDP con la app de PC. Formato: CJ1|ORDEN|datos... */
final class Red {
    static final int PUERTO = 48555;

    /** Manda el mensaje a las direcciones dadas y devuelve las partes de la primera respuesta, o null. */
    static String[] pedir(List<String> destinos, String mensaje, int esperaMs) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            byte[] datos = ("CJ1|" + mensaje).getBytes(StandardCharsets.UTF_8);
            long fin = System.currentTimeMillis() + esperaMs;
            long reenvio = 0;
            byte[] buf = new byte[1024];
            while (System.currentTimeMillis() < fin) {
                if (System.currentTimeMillis() >= reenvio) {
                    for (String d : destinos) {
                        if (d == null || d.isEmpty() || d.equals("-")) continue;
                        try {
                            s.send(new DatagramPacket(datos, datos.length, InetAddress.getByName(d), PUERTO));
                        } catch (IOException ignored) {
                        }
                    }
                    /* El PIN solo se manda una vez: la PC ya espera por su cuenta. */
                    reenvio = mensaje.startsWith("PIN|") ? fin : System.currentTimeMillis() + 1000;
                }
                s.setSoTimeout(500);
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String[] partes = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\\|");
                if (partes.length >= 2 && partes[0].equals("CJ1")) return partes;
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    static List<String> difusion() {
        List<String> d = new ArrayList<>();
        d.add("255.255.255.255");
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses()) {
                    if (a.getBroadcast() == null) continue;
                    d.add(a.getBroadcast().getHostAddress());
                    /* Muchos routers no dejan pasar la difusión: probar también cada equipo de la red. */
                    byte[] ip = a.getAddress().getAddress();
                    if (ip.length != 4) continue;
                    for (int i = 1; i < 255; i++) {
                        d.add((ip[0] & 255) + "." + (ip[1] & 255) + "." + (ip[2] & 255) + "." + i);
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return d;
    }
}
