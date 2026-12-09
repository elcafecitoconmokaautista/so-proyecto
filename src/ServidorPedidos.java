// ServidorPedidos.java - servidor de FarmaciaYa
//   S4-S6  hilos que comparten el inventario protegido (GestorInventario)
//   S8     apagado ordenado con shutdown hook, generador como hijo por tuberia, FIFO
//   S10    pool fijo de trabajadores que sacan pedidos del planificador (FIFO o SJF)
//   S11    catalogo en memoria (HashMap) y reporte de heap al arrancar, al cargar y al apagar
//   S12    buffer ACOTADO con politica de desbordamiento (por omision RECHAZAR, 2 trabajadores, capacidad 50)
//   S13    recibo por venta en datos/recibos/ y log de pedidos en datos/pedidos.log (GestorArchivos)
//
// Uso:
//   java GeneradorPedidos 50 | java ServidorPedidos                     -> RECHAZAR, 2 trabajadores, capacidad 50
//   java GeneradorPedidos 2000 | java ServidorPedidos BLOQUEAR 2 50     -> politica, trabajadores, capacidad
//   java GeneradorPedidos 2000 | java ServidorPedidos SIN_LIMITE 2      -> cola sin tope (para ver la fuga)
//   java GeneradorPedidos 50 | java ServidorPedidos FIFO               -> planificador de la semana 10 (sin limite)
//   java GeneradorPedidos 60 gigante | java ServidorPedidos SJF 100    -> SJF con envejecimiento (divisor en ms)
//   java ServidorPedidos RECHAZAR 2 50 --generador 20                  -> lanza al generador como hijo
//   java ServidorPedidos --fifo datos/cajero.pipe
// Opciones -D: unidad=200 (ms por pieza), trabajadores=2 (solo para FIFO/SJF)
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class ServidorPedidos {

    static final String NEGOCIO = "FarmaciaYa";

    static final long UNIDAD_MS = Long.getLong("unidad", 200L);   // 200 ms por pieza: pedidos cortos y largos
    static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    static final GestorInventario inventario = new GestorInventario();
    static final AtomicInteger recibidos = new AtomicInteger();
    static final AtomicInteger enProceso = new AtomicInteger();
    static final List<Thread> trabajadores = new ArrayList<>();
    static ColaPedidos cola;
    static GestorArchivos archivos;

    static volatile boolean apagando = false;
    static final long INICIO = System.currentTimeMillis();

    public static void main(String[] args) throws Exception {

        // argumentos antes de --generador / --fifo
        List<String> op = new ArrayList<>();
        int i = 0;
        while (i < args.length && !args[i].startsWith("--")) op.add(args[i++]);

        String politica = op.size() > 0 ? op.get(0).toUpperCase() : "RECHAZAR";
        int numTrabajadores;
        if (politica.equals("FIFO") || politica.equals("SJF")) {
            long divisor = op.size() > 1 ? Long.parseLong(op.get(1)) : 0;
            cola = new PlanificadorPedidos(PlanificadorPedidos.Politica.valueOf(politica), divisor);
            numTrabajadores = Integer.getInteger("trabajadores", 2);
        } else {
            numTrabajadores = op.size() > 1 ? Integer.parseInt(op.get(1)) : 2;
            int capacidad = op.size() > 2 ? Integer.parseInt(op.get(2)) : 50;
            BufferPedidos.Politica p = BufferPedidos.Politica.RECHAZAR;
            if (politica.equals("SIN_LIMITE")) {
                capacidad = Integer.MAX_VALUE;
                p = BufferPedidos.Politica.BLOQUEAR;   // nunca se llena, asi que nunca bloquea
            } else {
                p = BufferPedidos.Politica.valueOf(politica);
            }
            cola = new BufferPedidos(capacidad, p);
        }

        registrar("Servidor de " + NEGOCIO + " listo. PID " + ProcessHandle.current().pid()
                + " | Trabajadores: " + numTrabajadores + " | Cola: " + cola.resumen());
        registrar(GestorInventario.memoria("al arrancar"));
        String datos = cargarCatalogo();
        registrar(GestorInventario.memoria("con el catalogo cargado"));
        archivos = new GestorArchivos(datos);
        iniciarTrabajadores(numTrabajadores);

        // Se ejecuta con SIGINT, SIGTERM y System.exit(). NO con SIGKILL.
        Runtime.getRuntime().addShutdownHook(new Thread(ServidorPedidos::apagadoOrdenado, "apagado"));

        if (args.length >= i + 2 && args[i].equals("--generador")) {
            recibirDelGenerador(Integer.parseInt(args[i + 1]));
        } else if (args.length >= i + 2 && args[i].equals("--fifo")) {
            escucharFifo(args[i + 1]);
        } else {
            registrar("Escribe pedidos con el formato ID;PRODUCTO;CANTIDAD ('salir' termina)");
            leer(new BufferedReader(new InputStreamReader(System.in)));
        }

        registrar("Fin de la entrada. Esperando a que se vacie la cola...");
        esperarCola(Long.MAX_VALUE);
        System.exit(0);   // el hook imprime el resumen
    }

    // ---------- trabajadores ----------

    static void iniciarTrabajadores(int cuantos) {
        for (int n = 1; n <= cuantos; n++) {
            Thread t = new Thread(() -> {
                while (true) {
                    Pedido p;
                    try {
                        p = cola.tomar();     // se duerme si no hay pedidos
                    } catch (InterruptedException e) {
                        return;
                    }
                    enProceso.incrementAndGet();
                    try {
                        atender(p);
                    } finally {
                        enProceso.decrementAndGet();
                    }
                }
            }, "trabajador-" + n);
            t.setDaemon(true);   // no detienen la salida de la JVM
            t.start();
            trabajadores.add(t);
        }
    }

    static void atender(Pedido pedido) {
        String hilo = Thread.currentThread().getName();
        long espero = System.currentTimeMillis() - pedido.getHoraLlegada();
        registrar(hilo + " empieza " + pedido + " (espero " + espero + " ms)");
        try {
            Thread.sleep(UNIDAD_MS * pedido.getCantidad());   // buscar en anaquel, cobrar, ticket
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        boolean ok = inventario.vender(pedido.getProducto(), pedido.getCantidad());
        pedido.setEstado(ok ? "CONFIRMADO" : "RECHAZADO");
        // Orden de candados (semana 7): vender() ya solto el del INVENTARIO antes de pedir el de ARCHIVOS
        try {
            if (ok) archivos.escribirRecibo(pedido, inventario.precio(pedido.getProducto()));
            archivos.registrarPedido(pedido, ok);
        } catch (IOException e) {
            registrar(hilo + " no pude escribir el recibo/log: " + e.getMessage());
        }
        registrar(hilo + " termino " + pedido.detalle());
    }

    // ---------- entrada de pedidos ----------

    static boolean leer(BufferedReader fuente) throws IOException {
        String linea;
        while (!apagando && (linea = fuente.readLine()) != null) {
            linea = linea.trim();
            if (linea.isEmpty()) continue;
            if (linea.equals("salir")) return true;
            if (!Pedido.esLineaDePedido(linea)) {
                registrar("Ignorada (no es un pedido): " + linea);
                continue;
            }
            Pedido p = Pedido.desdeLinea(linea);
            recibidos.incrementAndGet();
            try {
                if (!cola.ofrecer(p)) {
                    p.setEstado("RECHAZADO");
                    registrar("RECHAZADO por saturacion: " + p + " (la cola esta llena, intente en un momento)");
                    archivos.registrarPedido(p, false);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    // La salida del hijo ES la tuberia que creo el kernel.
    static void recibirDelGenerador(int cuantos) throws Exception {
        String java = ProcessHandle.current().info().command().orElse("java");
        ProcessBuilder pb = new ProcessBuilder(java, "-Dpausa_ms=" + Long.getLong("pausa_ms", 0L),
                                               "-cp", System.getProperty("java.class.path"),
                                               "GeneradorPedidos", String.valueOf(cuantos));
        pb.redirectErrorStream(true);
        Process hijo = pb.start();
        registrar("Generador lanzado con PID " + hijo.pid());
        try (BufferedReader tuberia = new BufferedReader(new InputStreamReader(hijo.getInputStream()))) {
            leer(tuberia);
        }
        if (apagando) hijo.destroy();
        registrar("El generador termino con codigo " + hijo.waitFor());
    }

    static void escucharFifo(String ruta) throws IOException {
        registrar("Escuchando la tuberia con nombre " + ruta);
        while (!apagando) {
            try (BufferedReader fifo = new BufferedReader(new FileReader(ruta))) {
                if (leer(fifo)) break;
            }
        }
    }

    // ---------- apagado ordenado ----------

    static void esperarCola(long limiteMs) {
        long fin = limiteMs == Long.MAX_VALUE ? Long.MAX_VALUE : System.currentTimeMillis() + limiteMs;
        while ((cola.tamano() > 0 || enProceso.get() > 0) && System.currentTimeMillis() < fin) {
            try { Thread.sleep(20); } catch (InterruptedException e) { return; }
        }
    }

    static void apagadoOrdenado() {
        apagando = true;
        registrar("Apagando: no se aceptan pedidos nuevos.");
        esperarCola(10_000);   // tope de 10 s: un hook lento es un servidor que no se apaga

        registrar("Resumen final:");
        registrar("  Pedidos recibidos:  " + recibidos.get());
        registrar("  Sin atender:        " + cola.tamano());
        registrar("  Ventas confirmadas: " + inventario.getVentasConfirmadas());
        registrar("  Ventas rechazadas (sin existencia): " + inventario.getVentasRechazadas());
        registrar("  Tiempo total:       " + (System.currentTimeMillis() - INICIO) + " ms");
        if (cola instanceof PlanificadorPedidos pl) {
            Pedido peor = pl.getMasPerjudicado();
            registrar("  Politica:           " + pl.getPolitica()
                    + (pl.getDivisor() > 0 ? " (envejecimiento /" + pl.getDivisor() + ")" : ""));
            registrar(String.format("  Espera promedio:    %.2f ms", pl.esperaPromedio()));
            registrar("  Espera maxima:      " + pl.getEsperaMaxima() + " ms"
                    + (peor != null ? "  (pedido " + peor + ")" : ""));
        } else {
            registrar("  Buffer: " + cola.resumen());
        }
        for (String l : inventario.resumen()) registrar(l);
        registrar(GestorInventario.memoria("al apagar"));
        try {
            archivos.cerrar();   // flush y close del log
            registrar("Archivos cerrados.");
        } catch (IOException | NullPointerException e) {
            registrar("No pude cerrar los archivos: " + e);
        }
        registrar("Servidor apagado ordenadamente.");
    }

    // ---------- utilidades ----------

    // Devuelve la carpeta de datos que encontro (se corre desde la raiz o desde src/)
    static String cargarCatalogo() {
        for (String carpeta : new String[] {"datos", "../datos"}) {
            String ruta = carpeta + "/catalogo.txt";
            if (Files.exists(Paths.get(ruta))) {
                try {
                    inventario.cargarDesde(ruta);
                    registrar("Catalogo cargado desde " + ruta);
                    return carpeta;
                } catch (IOException | RuntimeException e) {
                    registrar("No pude leer " + ruta + ": " + e);
                }
            }
        }
        registrar("AVISO: no encontre datos/catalogo.txt, uso un catalogo de emergencia");
        inventario.agregar("paracetamol", 15);
        inventario.agregar("ibuprofeno", 12);
        return "datos";
    }

    static void registrar(String mensaje) {
        System.out.println("[" + LocalTime.now().format(HORA) + "] " + mensaje);
    }
}
