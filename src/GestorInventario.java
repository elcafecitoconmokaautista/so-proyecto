// GestorInventario.java - inventario compartido de la farmacia.
//   S6:  todos los metodos que tocan el inventario son synchronized (consulta y descuento bajo el mismo candado).
//   S11: el catalogo completo vive en memoria en un HashMap<String, Producto>, se carga UNA vez al arrancar.
// Lleva la cuenta de lo vendido por producto para poder auditar que todo cuadre.
//
// main de medicion (semana 11): java -cp src GestorInventario datos/catalogo_grande.txt [esperar]
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public class GestorInventario {

    // Pausa de 1 ms dentro de la seccion critica (para que la carrera se note si quitas el candado).
    // Para medir rendimiento: java -Dpausa=false ...
    private static final boolean PAUSA =
        Boolean.parseBoolean(System.getProperty("pausa", "true"));

    private final Map<String, Producto> catalogo = new HashMap<>();   // indexado por nombre
    private final Map<String, Integer> inicial = new HashMap<>();
    private final Map<String, Integer> vendidas = new HashMap<>();
    private int ventasConfirmadas = 0;
    private int ventasRechazadas = 0;

    public synchronized void agregar(String nombre, int existencia) {
        agregar(new Producto(String.valueOf(catalogo.size() + 1), nombre, 0.0, existencia));
    }

    private void agregar(Producto p) {   // se llama siempre con el candado tomado
        catalogo.put(p.getNombre(), p);
        inicial.put(p.getNombre(), p.getExistencia());
        vendidas.put(p.getNombre(), 0);
    }

    // Lee ID;NOMBRE;PRECIO;EXISTENCIA una sola vez. Ignora lineas vacias y comentarios (#).
    public synchronized void cargarDesde(String ruta) throws IOException {
        long inicio = System.currentTimeMillis();
        for (String linea : Files.readAllLines(Path.of(ruta))) {
            linea = linea.trim();
            if (linea.isEmpty() || linea.startsWith("#")) continue;
            String[] c = linea.split(";");
            if (c.length != 4) continue;
            try {
                agregar(new Producto(c[0].trim(), c[1].trim().toLowerCase(),
                                     Double.parseDouble(c[2].trim()), Integer.parseInt(c[3].trim())));
            } catch (NumberFormatException e) {
                // linea con numero mal escrito: la brinco
            }
        }
        System.out.println("Catalogo cargado: " + catalogo.size() + " productos en "
                + (System.currentTimeMillis() - inicio) + " ms");
    }

    // SECCION CRITICA COMPLETA: la consulta (get + if) y el descuento van bajo el MISMO candado.
    public synchronized boolean vender(String nombre, int cantidad) {
        Producto p = catalogo.get(nombre);          // O(1), sin tocar el disco
        if (p == null || cantidad <= 0) {
            ventasRechazadas++;
            return false;
        }
        if (p.getExistencia() >= cantidad) {
            if (PAUSA) {
                try { Thread.sleep(1); } catch (InterruptedException e) { }
            }
            p.setExistencia(p.getExistencia() - cantidad);
            vendidas.put(nombre, vendidas.get(nombre) + cantidad);
            ventasConfirmadas++;
            return true;
        }
        ventasRechazadas++;
        return false;
    }

    public synchronized int existencia(String nombre) {
        Producto p = catalogo.get(nombre);
        return p == null ? 0 : p.getExistencia();
    }

    public synchronized double precio(String nombre) {
        Producto p = catalogo.get(nombre);
        return p == null ? -1 : p.getPrecio();
    }

    public synchronized int tamano() { return catalogo.size(); }
    public synchronized int getVentasConfirmadas() { return ventasConfirmadas; }
    public synchronized int getVentasRechazadas() { return ventasRechazadas; }

    // Auditoria: por producto, inicial - vendidas == final ?
    public synchronized List<String> resumen() {
        List<String> lineas = new ArrayList<>();
        if (catalogo.size() > 50) {   // con el catalogo grande no imprimo 50000 lineas
            lineas.add("  (" + catalogo.size() + " productos en el catalogo, no imprimo el detalle)");
            return lineas;
        }
        for (String n : new TreeSet<>(catalogo.keySet())) {
            int ini = inicial.get(n), ven = vendidas.get(n), fin = catalogo.get(n).getExistencia();
            lineas.add(String.format("  %-12s inicial=%-4d vendidas=%-4d final=%-4d cuadra=%s",
                                     n, ini, ven, fin, (ini - ven) == fin));
        }
        return lineas;
    }

    // Cuanto heap esta usando la JVM en este momento
    static String memoria(String etiqueta) {
        Runtime rt = Runtime.getRuntime();
        long usadaMB = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        return "[MEM] " + etiqueta + ": " + usadaMB + " MB de heap usados (max " + rt.maxMemory() / (1024 * 1024) + " MB)";
    }

    static String vmRSS() {
        try {
            for (String l : Files.readAllLines(Path.of("/proc/self/status"))) {
                if (l.startsWith("VmRSS:")) return l.substring(6).trim();
            }
        } catch (IOException e) { }
        return "N/A";
    }

    // Medicion de la semana 11: VmRSS antes y despues de cargar el catalogo
    public static void main(String[] args) throws Exception {
        String ruta = args.length > 0 ? args[0] : "datos/catalogo.txt";
        System.out.println("PID " + ProcessHandle.current().pid() + " | archivo " + ruta);
        System.gc();
        Thread.sleep(300);
        System.out.println("VmRSS antes:   " + vmRSS());
        System.out.println(memoria("antes de cargar"));

        GestorInventario g = new GestorInventario();
        g.cargarDesde(ruta);

        System.gc();
        Thread.sleep(300);
        System.out.println("VmRSS despues: " + vmRSS());
        System.out.println(memoria("despues de cargar"));

        if (args.length > 1 && args[1].equals("esperar")) Thread.sleep(15000);   // para sacar ps y /proc
    }
}
