// App de PC de Conector Juegos. Se compila con el csc.exe de .NET Framework 4 (C# 5).
using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;

namespace ConectorJuegos
{
    static class Datos
    {
        public static readonly string Carpeta = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "ConectorJuegos");

        static string Ruta(string nombre) { Directory.CreateDirectory(Carpeta); return Path.Combine(Carpeta, nombre + ".txt"); }
        public static string Leer(string nombre)
        {
            string r = Ruta(nombre);
            return File.Exists(r) ? File.ReadAllText(r).Trim() : "";
        }
        public static void Guardar(string nombre, string valor) { File.WriteAllText(Ruta(nombre), valor); }
        public static void Borrar(string nombre) { File.Delete(Ruta(nombre)); }

        // La clave de Sunshine queda cifrada para este usuario de Windows.
        public static string LeerSecreto(string nombre)
        {
            try
            {
                string v = Leer(nombre);
                if (v == "") return "";
                return Encoding.UTF8.GetString(ProtectedData.Unprotect(Convert.FromBase64String(v), null, DataProtectionScope.CurrentUser));
            }
            catch (Exception) { return ""; }
        }
        public static void GuardarSecreto(string nombre, string valor)
        {
            Guardar(nombre, Convert.ToBase64String(ProtectedData.Protect(Encoding.UTF8.GetBytes(valor), null, DataProtectionScope.CurrentUser)));
        }
    }

    // Mantener la PC despierta y que no se suspenda al cerrar la tapa.
    // El celular manda F24 para abrir o cerrar el teclado tactil. Enter y Esc lo cierran solos.
    static class Teclado
    {
        const int WM_KEYDOWN = 0x100, WM_SYSKEYDOWN = 0x104, ENTER = 0x0D, ESC = 0x1B, F24 = 0x87;
        delegate IntPtr Gancho(int codigo, IntPtr w, IntPtr l);
        [DllImport("user32.dll")] static extern IntPtr SetWindowsHookEx(int id, Gancho g, IntPtr modulo, uint hilo);
        [DllImport("user32.dll")] static extern IntPtr CallNextHookEx(IntPtr h, int codigo, IntPtr w, IntPtr l);
        [DllImport("kernel32.dll")] static extern IntPtr GetModuleHandle(string nombre);
        [DllImport("user32.dll")] static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
        [DllImport("user32.dll")] static extern uint MapVirtualKey(uint codigo, uint tipo);
        static Gancho gancho;               // hay que conservar la referencia
        static DateTime ultimo;

        public static void Iniciar()
        {
            gancho = Tecla;
            SetWindowsHookEx(13, gancho, GetModuleHandle(null), 0);
        }

        static bool Abierto() { return Process.GetProcessesByName("osk").Length > 0; }

        static IntPtr Tecla(int codigo, IntPtr w, IntPtr l)
        {
            if (codigo >= 0)
            {
                int vk = Marshal.ReadInt32(l);
                bool abajo = (int)w == WM_KEYDOWN || (int)w == WM_SYSKEYDOWN;
                if (vk == F24)
                {
                    if (abajo) Despues(20, Alternar);
                    return (IntPtr)1;
                }
                // Se espera un poco para que el juego reciba primero el Enter.
                if (abajo && (vk == ENTER || vk == ESC)) Despues(200, Cerrar);
            }
            return CallNextHookEx(IntPtr.Zero, codigo, w, l);
        }

        static void Despues(int ms, Action a)
        {
            System.Windows.Forms.Timer t = new System.Windows.Forms.Timer();
            t.Interval = ms;
            t.Tick += delegate { t.Stop(); t.Dispose(); a(); };
            t.Start();
        }

        static void Alternar()
        {
            if (Abierto()) { Cerrar(); return; }
            Apretar(0x54, true); Apretar(0x54, false);   // T: abre el chat
            Despues(250, WinCtrlO);
        }

        static void Cerrar()
        {
            if ((DateTime.UtcNow - ultimo).TotalMilliseconds < 1500 || !Abierto()) return;
            WinCtrlO();
        }

        static void WinCtrlO()
        {
            ultimo = DateTime.UtcNow;
            Apretar(0xA2, true); Apretar(0x5B, true); Apretar(0x4F, true);
            Apretar(0x4F, false); Apretar(0x5B, false); Apretar(0xA2, false);
        }

        static void Apretar(byte vk, bool abajo)
        {
            uint flags = (abajo ? 0u : 2u) | (vk == 0x5B ? 1u : 0u);
            keybd_event(vk, (byte)MapVirtualKey(vk, 0), flags, UIntPtr.Zero);
        }
    }

    static class Energia
    {
        [DllImport("kernel32.dll")] static extern uint SetThreadExecutionState(uint flags);
        [DllImport("powrprof.dll")] static extern uint PowerGetActiveScheme(IntPtr raiz, out IntPtr esquema);
        [DllImport("powrprof.dll")] static extern uint PowerReadACValueIndex(IntPtr raiz, ref Guid esquema, ref Guid grupo, ref Guid ajuste, out uint valor);
        [DllImport("powrprof.dll")] static extern uint PowerWriteACValueIndex(IntPtr raiz, ref Guid esquema, ref Guid grupo, ref Guid ajuste, uint valor);
        [DllImport("powrprof.dll")] static extern uint PowerReadDCValueIndex(IntPtr raiz, ref Guid esquema, ref Guid grupo, ref Guid ajuste, out uint valor);
        [DllImport("powrprof.dll")] static extern uint PowerWriteDCValueIndex(IntPtr raiz, ref Guid esquema, ref Guid grupo, ref Guid ajuste, uint valor);
        [DllImport("powrprof.dll")] static extern uint PowerSetActiveScheme(IntPtr raiz, ref Guid esquema);
        [DllImport("kernel32.dll")] static extern IntPtr LocalFree(IntPtr p);

        static Guid botones = new Guid("4f971e89-eebd-4455-a8de-9e59040e7347");
        static Guid tapa = new Guid("5ca83367-6e45-459f-a27b-476b1d01c936");

        public static void Despierta(bool si)
        {
            // ES_CONTINUOUS | ES_SYSTEM_REQUIRED
            SetThreadExecutionState(si ? 0x80000001u : 0x80000000u);
        }

        static Guid Activo()
        {
            IntPtr p;
            if (PowerGetActiveScheme(IntPtr.Zero, out p) != 0) return Guid.Empty;
            Guid g = (Guid)Marshal.PtrToStructure(p, typeof(Guid));
            LocalFree(p);
            return g;
        }

        static bool Escribir(Guid esquema, uint corriente, uint bateria)
        {
            if (PowerWriteACValueIndex(IntPtr.Zero, ref esquema, ref botones, ref tapa, corriente) != 0) return false;
            if (PowerWriteDCValueIndex(IntPtr.Zero, ref esquema, ref botones, ref tapa, bateria) != 0) return false;
            return PowerSetActiveScheme(IntPtr.Zero, ref esquema) == 0;
        }

        // Guarda los valores originales (enchufada y batería) en disco, para devolverlos aunque la app se cierre mal.
        public static bool TapaNoSuspende()
        {
            Guid e = Activo();
            uint corriente, bateria;
            if (e == Guid.Empty || PowerReadACValueIndex(IntPtr.Zero, ref e, ref botones, ref tapa, out corriente) != 0
                || PowerReadDCValueIndex(IntPtr.Zero, ref e, ref botones, ref tapa, out bateria) != 0) return false;
            string[] p = Datos.Leer("tapa").Split('|');
            if (p.Length < 2) Datos.Guardar("tapa", e + "|" + corriente + "|" + bateria);
            // La versión anterior solo guardaba el valor enchufada: la batería todavía no se había tocado.
            else if (p.Length == 2) Datos.Guardar("tapa", p[0] + "|" + p[1] + "|" + bateria);
            return Escribir(e, 0, 0);
        }

        public static void RestaurarTapa()
        {
            string[] p = Datos.Leer("tapa").Split('|');
            if (p.Length == 3 && Escribir(new Guid(p[0]), uint.Parse(p[1]), uint.Parse(p[2]))) Datos.Borrar("tapa");
        }
    }

    static class Ips
    {
        // Devuelve [ip de la red local, ip de Tailscale], con "-" si no hay.
        public static string[] Buscar()
        {
            string lan = "-", ts = "-";
            foreach (NetworkInterface n in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (n.OperationalStatus != OperationalStatus.Up || n.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
                IPInterfaceProperties p = n.GetIPProperties();
                bool conPuerta = p.GatewayAddresses.Count > 0;
                foreach (UnicastIPAddressInformation u in p.UnicastAddresses)
                {
                    if (u.Address.AddressFamily != AddressFamily.InterNetwork) continue;
                    byte[] b = u.Address.GetAddressBytes();
                    if (b[0] == 100 && b[1] >= 64 && b[1] <= 127) ts = u.Address.ToString();
                    else if (conPuerta && lan == "-") lan = u.Address.ToString();
                }
            }
            return new string[] { lan, ts };
        }
    }

    static class Sunshine
    {
        public static string Base = "https://localhost:47990";

        static string Pedir(string metodo, string cuerpo, string usuario, string clave)
        {
            HttpWebRequest r = (HttpWebRequest)WebRequest.Create(Base + "/api/pin");
            r.Method = metodo;
            r.Timeout = 8000;
            r.Proxy = null;
            r.AllowAutoRedirect = false;
            r.Headers["Authorization"] = "Basic " + Convert.ToBase64String(Encoding.UTF8.GetBytes(usuario + ":" + clave));
            if (cuerpo != null)
            {
                byte[] b = Encoding.UTF8.GetBytes(cuerpo);
                r.ContentType = "application/json";
                r.ContentLength = b.Length;
                using (Stream s = r.GetRequestStream()) s.Write(b, 0, b.Length);
            }
            using (HttpWebResponse w = (HttpWebResponse)r.GetResponse())
            {
                if (w.StatusCode != HttpStatusCode.OK) throw new WebException("Sunshine respondió " + (int)w.StatusCode);
                using (StreamReader l = new StreamReader(w.GetResponseStream())) return l.ReadToEnd();
            }
        }

        public static string Probar(string usuario, string clave)
        {
            try { Pedir("GET", null, usuario, clave); return null; }
            catch (Exception e) { return e.Message; }
        }

        // Espera a que aparezca el pedido del celular y escribe el PIN. Devuelve null si salió bien.
        public static string Autorizar(string ipCelular, string pin, string usuario, string clave)
        {
            if (usuario == "" || clave == "") return "Falta tocar 'Preparar Sunshine' en la app de PC.";
            JavaScriptSerializer js = new JavaScriptSerializer();
            string ultimo = "Sunshine no mostró el pedido de vinculación.";
            for (int intento = 0; intento < 25; intento++)
            {
                try
                {
                    Dictionary<string, object> raiz = js.Deserialize<Dictionary<string, object>>(Pedir("GET", null, usuario, clave));
                    ArrayList lista = (ArrayList)raiz["pairings"];
                    string id = null;
                    foreach (Dictionary<string, object> p in lista)
                        if (Convert.ToString(p["address"]).EndsWith(ipCelular)) id = Convert.ToString(p["id"]);
                    if (id != null)
                    {
                        Dictionary<string, object> envio = new Dictionary<string, object>();
                        envio["pairing_id"] = id;
                        envio["pin"] = pin;
                        envio["name"] = "Conector Juegos";
                        Dictionary<string, object> res = js.Deserialize<Dictionary<string, object>>(Pedir("POST", js.Serialize(envio), usuario, clave));
                        return Convert.ToBoolean(res["status"]) ? null : "Sunshine rechazó el PIN.";
                    }
                }
                catch (WebException e)
                {
                    HttpWebResponse w = e.Response as HttpWebResponse;
                    if (w != null && w.StatusCode == HttpStatusCode.Unauthorized) return "El usuario o la clave de Sunshine no son correctos.";
                    ultimo = "No pude hablar con Sunshine: " + e.Message;
                }
                catch (Exception e) { return "Respuesta inesperada de Sunshine (¿versión distinta?): " + e.Message; }
                Thread.Sleep(800);
            }
            return ultimo;
        }
    }

    // Atiende al celular por UDP.
    class Servidor
    {
        public const int Puerto = 48555;
        public string Codigo;               // null = no se aceptan celulares nuevos
        public Func<bool> AbrirJuego;
        public Action<string> Aviso;
        public Func<string> Usuario, Clave;
        public Action Vinculado;
        int fallos;
        readonly Dictionary<string, DateTime> recienVinculados = new Dictionary<string, DateTime>();
        UdpClient udp;

        public static string NuevoCodigo() { return (Azar(4) % 100000u).ToString("00000"); }
        static uint Azar(int n)
        {
            byte[] b = new byte[n];
            RandomNumberGenerator.Create().GetBytes(b);
            return BitConverter.ToUInt32(b, 0);
        }

        static List<string> Tokens()
        {
            return new List<string>(Datos.Leer("celulares").Split(new char[] { '\n' }, StringSplitOptions.RemoveEmptyEntries));
        }

        public void Iniciar()
        {
            udp = new UdpClient(Puerto);
            Thread t = new Thread(delegate ()
            {
                while (true)
                {
                    try
                    {
                        IPEndPoint de = new IPEndPoint(IPAddress.Any, 0);
                        byte[] b = udp.Receive(ref de);
                        Atender(Encoding.UTF8.GetString(b), de);
                    }
                    catch (SocketException) { Thread.Sleep(200); }
                    catch (ObjectDisposedException) { return; }
                    catch (Exception e) { Aviso("Error: " + e.Message); }
                }
            });
            t.IsBackground = true;
            t.Start();
        }

        void Responder(IPEndPoint a, string s)
        {
            byte[] b = Encoding.UTF8.GetBytes("CJ1|" + s);
            udp.Send(b, b.Length, a);
        }

        string Direcciones() { string[] i = Ips.Buscar(); return i[0] + "|" + i[1]; }

        void Atender(string m, IPEndPoint de)
        {
            string[] p = m.Split('|');
            if (p.Length < 3 || p[0] != "CJ1") return;
            if (p[1] == "HOLA")
            {
                if (Codigo == null) { Responder(de, "NO|En la PC tocá 'Vincular un celular' para que aparezca el código."); return; }
                if (p[2] != Codigo)
                {
                    // El celular reenvía el mismo mensaje: contamos un fallo por código distinto.
                    if (p[2] != ultimoMalo) { ultimoMalo = p[2]; fallos++; }
                    if (fallos >= 5) { Codigo = NuevoCodigo(); fallos = 0; Aviso("Muchos intentos: código cambiado."); }
                    Responder(de, "NO|Código incorrecto.");
                    return;
                }
                string token;
                string clave = de.Address.ToString();
                if (!tokenPorIp.TryGetValue(clave, out token))
                {
                    byte[] r = new byte[16];
                    RandomNumberGenerator.Create().GetBytes(r);
                    token = BitConverter.ToString(r).Replace("-", "");
                    tokenPorIp[clave] = token;
                    List<string> l = Tokens();
                    l.Add(token);
                    Datos.Guardar("celulares", string.Join("\n", l.ToArray()));
                }
                recienVinculados[token] = DateTime.UtcNow;
                Responder(de, "OK|" + token + "|" + Environment.MachineName + "|" + Direcciones());
                Aviso("Celular conectado desde " + de.Address);
                return;
            }
            if (!Tokens().Contains(p[2])) { Responder(de, "NO|Este celular no está vinculado."); return; }
            if (p[1] == "PIN" && p.Length >= 4)
            {
                DateTime cuando;
                if (!recienVinculados.TryGetValue(p[2], out cuando) || (DateTime.UtcNow - cuando).TotalMinutes > 2)
                {
                    Responder(de, "NO|El código venció. Volvé a vincular.");
                    return;
                }
                recienVinculados.Remove(p[2]);
                string pin = p[3], ip = de.Address.ToString();
                IPEndPoint a = de;
                ThreadPool.QueueUserWorkItem(delegate
                {
                    string error = Sunshine.Autorizar(ip, pin, Usuario(), Clave());
                    Responder(a, error == null ? "PINOK" : "NO|" + error);
                    Aviso(error ?? "Celular autorizado en Sunshine.");
                    if (error == null) { Codigo = null; tokenPorIp.Clear(); Vinculado(); }
                });
                return;
            }
            if (p[1] == "JUGAR")
            {
                // El celular reenvía hasta recibir respuesta: abrir una sola vez.
                if ((DateTime.UtcNow - ultimoJuego).TotalSeconds > 20) { ultimoJuego = DateTime.UtcNow; AbrirJuego(); }
                Responder(de, "OK|" + Direcciones());
            }
        }

        string ultimoMalo;
        DateTime ultimoJuego = DateTime.MinValue;
        readonly Dictionary<string, string> tokenPorIp = new Dictionary<string, string>();
    }

    class Ventana : Form
    {
        readonly Color fondo = Color.FromArgb(35, 48, 58);
        readonly Servidor servidor = new Servidor();
        Label codigo, estado, aviso;
        Button despierta;
        NotifyIcon icono;
        volatile string usuarioActual, claveActual;

        Label Texto(string t, int y, int alto, float letra, Color c)
        {
            Label l = new Label();
            l.Text = t; l.SetBounds(20, y, 420, alto); l.ForeColor = c;
            l.Font = new Font("Consolas", letra, FontStyle.Bold); l.TextAlign = ContentAlignment.MiddleCenter;
            Controls.Add(l);
            return l;
        }

        Button Boton(string t, int x, int y, int ancho, EventHandler accion)
        {
            Button b = new Button();
            b.Text = t; b.SetBounds(x, y, ancho, 36);
            b.BackColor = Color.FromArgb(111, 111, 111); b.ForeColor = Color.White; b.FlatStyle = FlatStyle.Flat;
            b.Font = new Font("Consolas", 10, FontStyle.Bold);
            b.Click += accion;
            Controls.Add(b);
            return b;
        }

        public Ventana()
        {
            Text = "Conector Juegos";
            ClientSize = new Size(460, 500);
            BackColor = fondo;
            FormBorderStyle = FormBorderStyle.FixedSingle;
            MaximizeBox = false;
            StartPosition = FormStartPosition.CenterScreen;
            Icon = System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath);

            Texto("CONECTOR JUEGOS", 10, 36, 20, Color.FromArgb(127, 212, 107));
            codigo = Texto("", 52, 62, 36, Color.FromArgb(255, 255, 85));
            estado = Texto("", 116, 66, 9, Color.White);
            aviso = Texto("", 184, 48, 9, Color.FromArgb(255, 255, 160));

            Boton("Abrir TLauncher", 20, 240, 205, delegate { AbrirTLauncher(); });
            Boton("Vincular un celular", 235, 240, 205, delegate { servidor.Codigo = Servidor.NuevoCodigo(); Refrescar(); });
            despierta = Boton("", 20, 284, 420, delegate
            {
                Datos.Guardar("despierta", Datos.Leer("despierta") == "si" ? "no" : "si");
                Refrescar();
            });
            Boton("Acceso directo", 20, 328, 205, delegate { AccesoDirecto(); });
            Boton("Bajar Tailscale (fuera de casa)", 235, 328, 205, delegate { Process.Start("https://tailscale.com/download/windows"); });

            usuarioActual = Datos.Leer("usuario");
            claveActual = Datos.LeerSecreto("clave");
            Boton("Preparar Sunshine (una sola vez)", 20, 386, 420, delegate { PrepararSunshine(); });
            Boton("Cerrar del todo (la tapa vuelve a lo normal)", 20, 444, 420, delegate { Close(); });

            icono = new NotifyIcon();
            icono.Icon = Icon; icono.Text = "Conector Juegos";
            icono.DoubleClick += delegate { Show(); WindowState = FormWindowState.Normal; Activate(); icono.Visible = false; };
            Resize += delegate { if (WindowState == FormWindowState.Minimized) { Hide(); icono.Visible = true; } };
            FormClosed += delegate { icono.Visible = false; Energia.Despierta(false); Energia.RestaurarTapa(); };
        }

        // La usan la prueba y la captura, sin tocar la energía ni abrir nada.
        public void Arrancar(bool real)
        {
            if (Datos.Leer("celulares") == "") servidor.Codigo = Servidor.NuevoCodigo();
            servidor.Aviso = Avisar;
            servidor.Usuario = delegate { return usuarioActual; };
            servidor.Clave = delegate { return claveActual; };
            servidor.Vinculado = delegate { EnVentana(Refrescar); };
            // TLauncher no se abre solo: se abre a mano cuando se quiera jugar.
            servidor.AbrirJuego = delegate { return true; };
            if (!real) { Refrescar(); return; }
            try { servidor.Iniciar(); }
            catch (SocketException e) { Avisar("No pude abrir el puerto " + Servidor.Puerto + ": " + e.Message); }
            if (claveActual == "" && File.Exists(RutaSunshine())) Avisar("Falta un paso: tocá 'Preparar Sunshine'.");
            if (!Energia.TapaNoSuspende()) Avisar("No pude cambiar lo de la tapa. No la cierres sin revisar.");
            AbrirSunshine();
            AbrirTailscale();
            ConectarTailscale();
            Teclado.Iniciar();
            Refrescar();
            System.Windows.Forms.Timer t = new System.Windows.Forms.Timer();
            t.Interval = 5000;
            t.Tick += delegate { Refrescar(); };
            t.Start();
        }

        static string RutaSunshine()
        {
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Sunshine", "sunshine.exe");
        }

        // Sunshine pide un usuario y clave locales. La app los inventa y los guarda: nadie tiene que escribirlos.
        void PrepararSunshine()
        {
            string exe = RutaSunshine();
            if (!File.Exists(exe)) { Avisar("Sunshine no está instalado."); return; }
            if (MessageBox.Show(this, "Voy a configurar Sunshine para que funcione solo. Windows va a pedir permiso.\n\n"
                + "Si ya tenías un usuario en Sunshine, se reemplaza.", "Preparar Sunshine", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
            byte[] azar = new byte[16];
            RandomNumberGenerator.Create().GetBytes(azar);
            string nueva = BitConverter.ToString(azar).Replace("-", "");
            try
            {
                ProcessStartInfo i = new ProcessStartInfo("cmd.exe",
                    "/c cd /d \"" + Path.GetDirectoryName(exe) + "\" && sunshine.exe --creds conector " + nueva
                    + " && (net stop SunshineService & net start SunshineService)");
                i.Verb = "runas";
                i.UseShellExecute = true;
                i.WindowStyle = ProcessWindowStyle.Hidden;
                Process p = Process.Start(i);
                Avisar("Preparando Sunshine...");
                ThreadPool.QueueUserWorkItem(delegate
                {
                    p.WaitForExit(60000);
                    string error = "";
                    for (int n = 0; n < 15 && error != null; n++)
                    {
                        Thread.Sleep(1000);
                        error = Sunshine.Probar("conector", nueva);
                    }
                    if (error != null) { Avisar("No quedó listo: " + error); return; }
                    Datos.Guardar("usuario", "conector");
                    Datos.GuardarSecreto("clave", nueva);
                    usuarioActual = "conector";
                    claveActual = nueva;
                    Avisar("Sunshine listo. No tenés que escribir nada.");
                });
            }
            catch (System.ComponentModel.Win32Exception) { Avisar("No se dio el permiso de Windows."); }
        }

        void EnVentana(Action a) { if (IsHandleCreated && !IsDisposed) BeginInvoke(a); }
        void Avisar(string s) { if (InvokeRequired) EnVentana(delegate { aviso.Text = s; }); else aviso.Text = s; }

        void Refrescar()
        {
            bool si = Datos.Leer("despierta") == "si";
            Energia.Despierta(si);
            despierta.Text = si ? "MANTENER ENCENDIDA: SÍ (tocar para apagar)" : "MANTENER ENCENDIDA: NO";
            despierta.BackColor = si ? Color.FromArgb(60, 130, 60) : Color.FromArgb(111, 111, 111);
            codigo.Text = servidor.Codigo ?? "LISTO";
            string[] ip = Ips.Buscar();
            estado.Text = (servidor.Codigo != null ? "Escribí ese código en el celular\n" : "Celular vinculado\n")
                + "Sunshine: " + (Process.GetProcessesByName("sunshine").Length > 0 ? "abierto" : "NO está abierto")
                + "\nWiFi: " + ip[0] + "   Tailscale: " + (ip[1] == "-" ? "no activo" : ip[1]);
        }

        void AbrirSunshine()
        {
            if (Process.GetProcessesByName("sunshine").Length > 0) return;
            string exe = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Sunshine", "sunshine.exe");
            if (!File.Exists(exe)) { Avisar("Sunshine no está instalado."); return; }
            try
            {
                ProcessStartInfo i = new ProcessStartInfo(exe);
                i.WorkingDirectory = Path.GetDirectoryName(exe);
                i.WindowStyle = ProcessWindowStyle.Minimized;
                Process.Start(i);
            }
            catch (Exception e) { Avisar("No pude abrir Sunshine: " + e.Message); }
        }

        static void AbrirTailscale()
        {
            if (Process.GetProcessesByName("tailscale-ipn").Length > 0) return;
            string exe = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Tailscale", "tailscale-ipn.exe");
            if (!File.Exists(exe)) return;
            try { Process.Start(exe); }
            catch (Exception) { }
        }

        // Conecta Tailscale; si no hay sesion, abre el navegador en la pagina de inicio de sesion.
        void ConectarTailscale()
        {
            string cli = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Tailscale", "tailscale.exe");
            if (!File.Exists(cli)) return;
            ThreadPool.QueueUserWorkItem(delegate
            {
                try
                {
                    Thread.Sleep(3000);   // que el servicio termine de arrancar
                    string estado = Consola(cli, "status");
                    if (estado.IndexOf("Logged out", StringComparison.OrdinalIgnoreCase) < 0)
                    {
                        Consola(cli, "up");
                        return;
                    }
                    Avisar("Tailscale sin sesion: inicia sesion en el navegador.");
                    ProcessStartInfo i = new ProcessStartInfo(cli, "login");
                    i.UseShellExecute = false;
                    i.CreateNoWindow = true;
                    i.RedirectStandardError = true;
                    i.RedirectStandardOutput = true;
                    Process p = Process.Start(i);
                    bool abierto = false;
                    DataReceivedEventHandler leer = delegate (object o, DataReceivedEventArgs e)
                    {
                        string l = e.Data == null ? "" : e.Data.Trim();
                        if (!abierto && l.StartsWith("https://login.tailscale.com/"))
                        {
                            abierto = true;
                            Process.Start(l);
                        }
                    };
                    p.ErrorDataReceived += leer;
                    p.OutputDataReceived += leer;
                    p.BeginErrorReadLine();
                    p.BeginOutputReadLine();
                }
                catch (Exception e) { Avisar("Tailscale: " + e.Message); }
            });
        }

        static string Consola(string exe, string args)
        {
            ProcessStartInfo i = new ProcessStartInfo(exe, args);
            i.UseShellExecute = false;
            i.CreateNoWindow = true;
            i.RedirectStandardOutput = true;
            using (Process p = Process.Start(i))
            {
                System.Threading.Tasks.Task<string> salida = p.StandardOutput.ReadToEndAsync();
                if (!p.WaitForExit(15000)) { p.Kill(); return ""; }
                return salida.Result;
            }
        }

        static string BuscarTLauncher()
        {
            string guardado = Datos.Leer("tlauncher");
            if (guardado != "" && File.Exists(guardado)) return guardado;
            string exe = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".minecraft", "TLauncher.exe");
            if (File.Exists(exe)) return exe;
            foreach (Environment.SpecialFolder f in new Environment.SpecialFolder[] {
                Environment.SpecialFolder.DesktopDirectory, Environment.SpecialFolder.CommonDesktopDirectory,
                Environment.SpecialFolder.StartMenu, Environment.SpecialFolder.CommonStartMenu })
            {
                try
                {
                    string[] l = Directory.GetFiles(Environment.GetFolderPath(f), "*TLauncher*.lnk", SearchOption.AllDirectories);
                    foreach (string a in l) if (a.IndexOf("ninstall", StringComparison.OrdinalIgnoreCase) < 0) return a;
                }
                catch (Exception) { }
            }
            return null;
        }

        void AbrirTLauncher()
        {
            // Si ya hay un Minecraft o TLauncher abierto, no abrir otro.
            foreach (Process p in Process.GetProcesses())
            {
                string t = p.MainWindowTitle;
                if (p.Id != Process.GetCurrentProcess().Id && (t.StartsWith("Minecraft") || t.StartsWith("TLauncher"))) return;
            }
            string ruta = BuscarTLauncher();
            if (ruta == null)
            {
                OpenFileDialog d = new OpenFileDialog();
                d.Title = "¿Dónde está TLauncher?";
                d.Filter = "Programas|*.exe;*.lnk;*.jar";
                if (!Visible || d.ShowDialog(this) != DialogResult.OK) { Avisar("No encontré TLauncher."); return; }
                ruta = d.FileName;
                Datos.Guardar("tlauncher", ruta);
            }
            try { Process.Start(ruta); }
            catch (Exception e) { Avisar("No pude abrir TLauncher: " + e.Message); }
        }

        void AccesoDirecto()
        {
            try
            {
                Type t = Type.GetTypeFromProgID("WScript.Shell");
                object shell = Activator.CreateInstance(t);
                string lnk = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), "Conector Juegos.lnk");
                object a = t.InvokeMember("CreateShortcut", System.Reflection.BindingFlags.InvokeMethod, null, shell, new object[] { lnk });
                a.GetType().InvokeMember("TargetPath", System.Reflection.BindingFlags.SetProperty, null, a, new object[] { Application.ExecutablePath });
                a.GetType().InvokeMember("Save", System.Reflection.BindingFlags.InvokeMethod, null, a, null);
                Avisar("Acceso directo creado en el escritorio.");
            }
            catch (Exception e) { Avisar("No pude crear el acceso: " + e.Message); }
        }
    }

    static class Programa
    {
        [STAThread]
        static int Main(string[] args)
        {
            ServicePointManager.SecurityProtocol = SecurityProtocolType.Tls12;
            ServicePointManager.Expect100Continue = false;
            // Sunshine usa un certificado propio: se acepta solo en esta misma PC.
            ServicePointManager.ServerCertificateValidationCallback = delegate (object s, System.Security.Cryptography.X509Certificates.X509Certificate c,
                System.Security.Cryptography.X509Certificates.X509Chain ch, System.Net.Security.SslPolicyErrors e)
            {
                HttpWebRequest r = s as HttpWebRequest;
                return e == System.Net.Security.SslPolicyErrors.None || (r != null && r.RequestUri.IsLoopback);
            };

            if (args.Length > 0 && args[0] == "--prueba") return Prueba.Correr();
            Application.EnableVisualStyles();
            if (args.Length > 1 && args[0] == "--captura")
            {
                Ventana v = new Ventana();
                v.Arrancar(false);
                v.Show();
                Application.DoEvents();
                Bitmap b = new Bitmap(v.Width, v.Height);
                v.DrawToBitmap(b, new Rectangle(0, 0, v.Width, v.Height));
                b.Save(args[1]);
                return 0;
            }
            bool nueva;
            using (Mutex m = new Mutex(true, "ConectorJuegosPC", out nueva))
            {
                if (!nueva) { MessageBox.Show("Conector Juegos ya está abierto (mirá al lado del reloj)."); return 0; }
                Ventana v = new Ventana();
                v.Shown += delegate { v.Arrancar(true); };
                Application.Run(v);
            }
            return 0;
        }
    }

    // Prueba automática del protocolo y de la energía (se usa al compilar en GitHub).
    static class Prueba
    {
        static string Enviar(string m)
        {
            using (UdpClient c = new UdpClient())
            {
                c.Client.ReceiveTimeout = 5000;
                byte[] b = Encoding.UTF8.GetBytes(m);
                c.Send(b, b.Length, "127.0.0.1", Servidor.Puerto);
                IPEndPoint de = new IPEndPoint(IPAddress.Any, 0);
                return Encoding.UTF8.GetString(c.Receive(ref de));
            }
        }

        static int fallas;
        static void Ver(string nombre, bool ok) { Console.WriteLine((ok ? "BIEN " : "MAL  ") + nombre); if (!ok) fallas++; }

        public static int Correr()
        {
            Datos.Borrar("celulares");
            int juegos = 0;
            Servidor s = new Servidor();
            s.Codigo = "12345";
            s.Aviso = delegate (string a) { Console.WriteLine("  aviso: " + a); };
            s.AbrirJuego = delegate { juegos++; return true; };
            s.Usuario = delegate { return ""; };
            s.Clave = delegate { return ""; };
            s.Vinculado = delegate { };
            s.Iniciar();
            Ver("código malo", Enviar("CJ1|HOLA|00000|x").StartsWith("CJ1|NO|"));
            string[] r = Enviar("CJ1|HOLA|12345|x").Split('|');
            Ver("código bueno", r.Length == 6 && r[1] == "OK");
            Ver("token falso", Enviar("CJ1|JUGAR|nada").StartsWith("CJ1|NO|"));
            Ver("jugar", Enviar("CJ1|JUGAR|" + r[2]).StartsWith("CJ1|OK|") && juegos == 1);
            Ver("PIN sin clave de Sunshine", Enviar("CJ1|PIN|" + r[2] + "|1234").StartsWith("CJ1|NO|Falta"));
            for (int i = 0; i < 5; i++) Enviar("CJ1|HOLA|9999" + i + "|x");
            Ver("cambia el código tras 5 fallos", s.Codigo != "12345");
            Datos.GuardarSecreto("prueba", "ñandú 123");
            Ver("clave cifrada", Datos.LeerSecreto("prueba") == "ñandú 123" && !Datos.Leer("prueba").Contains("123"));
            bool tapa = Energia.TapaNoSuspende();
            Console.WriteLine("  tapa en este equipo: " + (tapa ? "se pudo cambiar (" + Datos.Leer("tapa") + ")" : "no se pudo"));
            Energia.RestaurarTapa();
            Datos.Borrar("celulares");
            return fallas;
        }
    }
}
