// ServidorPedidos.java - servidor de FarmaciaYa
//   S4-S6  hilos que comparten el inventario protegido (GestorInventario)
//   S8     apagado ordenado con shutdown hook, generador como hijo por tuberia, FIFO
//   S10    pool fijo de trabajadores que sacan pedidos del planificador (FIFO o SJF)
//   S11    catalogo en memoria (HashMap) y reporte de heap al arrancar, al cargar y al apagar
//
// Uso:
//   java GeneradorPedidos 50 | java ServidorPedidos FIFO
//   java GeneradorPedidos 50 | java ServidorPedidos SJF
//   java GeneradorPedidos 60 gigante | java ServidorPedidos SJF 1000   -> SJF con envejecimiento (divisor en ms)
//   java ServidorPedidos FIFO --generador 20      -> lanza al generador como hijo
//   java ServidorPedidos FIFO --fifo datos/cajero.pipe
// Opciones -D: trabajadores=2, unidad=200 (ms por pieza)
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

    static final int TRABAJADORES = Integer.getInteger("trabajadores", 2);
    static final long UNIDAD_MS = Long.getLong("unidad", 200L);   // 200 ms por pieza: pedidos cortos y largos
    static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    static final GestorInventario inventario = new GestorInventario();
    static final AtomicInteger recibidos = new AtomicInteger();
    static final AtomicInteger enProceso = new AtomicInteger();
    static final List<Thread> trabajadores = new ArrayList<>();
    static PlanificadorPedidos planificador;

    static volatile boolean apagando = false;

    public static void main(String[] args) throws Exception {

        PlanificadorPedidos.Politica politica = PlanificadorPedidos.Politica.FIFO;
        long divisor = 0;
        int i = 0;
        if (args.length > i && !args[i].startsWith("--")) {
            politica = PlanificadorPedidos.Politica.valueOf(args[i].toUpperCase());
            i++;
        }
        if (args.length > i && !args[i].startsWith("--")) {
            divisor = Long.parseLong(args[i]);
            i++;
        }
        planificador = new PlanificadorPedidos(politica, divisor);

        registrar("Servidor de " + NEGOCIO + " listo. PID " + ProcessHandle.current().pid()
                + " | Politica: " + politica + (divisor > 0 ? " con envejecimiento /" + divisor : "")
                + " | Trabajadores: " + TRABAJADORES);
        registrar(GestorInventario.memoria("al arrancar"));
        cargarCatalogo();
        registrar(GestorInventario.memoria("con el catalogo cargado"));
        iniciarTrabajadores();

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

    static void iniciarTrabajadores() {
        for (int n = 1; n <= TRABAJADORES; n++) {
            Thread t = new Thread(() -> {
                while (true) {
                    Pedido p;
                    try {
                        p = planificador.siguiente();     // se duerme si no hay pedidos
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
            planificador.encolar(p);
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
        while ((planificador.pendientes() > 0 || enProceso.get() > 0) && System.currentTimeMillis() < fin) {
            try { Thread.sleep(20); } catch (InterruptedException e) { return; }
        }
    }

    static void apagadoOrdenado() {
        apagando = true;
        registrar("Apagando: no se aceptan pedidos nuevos.");
        esperarCola(10_000);   // tope de 10 s: un hook lento es un servidor que no se apaga

        Pedido peor = planificador.getMasPerjudicado();
        registrar("Resumen final:");
        registrar("  Politica:           " + planificador.getPolitica()
                + (planificador.getDivisor() > 0 ? " (envejecimiento /" + planificador.getDivisor() + ")" : ""));
        registrar("  Pedidos recibidos:  " + recibidos.get());
        registrar("  Pedidos atendidos:  " + planificador.getAtendidos());
        registrar("  Sin atender:        " + planificador.pendientes());
        registrar("  Ventas confirmadas: " + inventario.getVentasConfirmadas());
        registrar("  Ventas rechazadas:  " + inventario.getVentasRechazadas());
        registrar(String.format("  Espera promedio:    %.2f ms", planificador.esperaPromedio()));
        registrar("  Espera maxima:      " + planificador.getEsperaMaxima() + " ms"
                + (peor != null ? "  (pedido " + peor + ")" : ""));
        for (String l : inventario.resumen()) registrar(l);
        registrar(GestorInventario.memoria("al apagar"));
        registrar("Servidor apagado ordenadamente.");
    }

    // ---------- utilidades ----------

    static void cargarCatalogo() {
        for (String ruta : new String[] {"datos/catalogo.txt", "../datos/catalogo.txt"}) {
            if (Files.exists(Paths.get(ruta))) {
                try {
                    inventario.cargarDesde(ruta);
                    registrar("Catalogo cargado desde " + ruta);
                    return;
                } catch (IOException | RuntimeException e) {
                    registrar("No pude leer " + ruta + ": " + e);
                }
            }
        }
        registrar("AVISO: no encontre datos/catalogo.txt, uso un catalogo de emergencia");
        inventario.agregar("paracetamol", 15);
        inventario.agregar("ibuprofeno", 12);
    }

    static void registrar(String mensaje) {
        System.out.println("[" + LocalTime.now().format(HORA) + "] " + mensaje);
    }
}
