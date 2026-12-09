// GestorArchivos.java (semana 13) - recibos de venta y log de pedidos de FarmaciaYa
//   datos/recibos/recibo-<id>.txt  uno por venta confirmada (se abre, se escribe y se cierra)
//   datos/pedidos.log              una linea por pedido, en modo append, abierto toda la vida del servidor
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class GestorArchivos {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // -Dflushlog=false para ver el "log vacio": las lineas se quedan en el buffer de Java hasta cerrar()
    private static final boolean FLUSH_LOG = Boolean.parseBoolean(System.getProperty("flushlog", "true"));

    private final Path recibos;
    private final BufferedWriter log;

    public GestorArchivos(String carpetaDatos) throws IOException {
        recibos = Path.of(carpetaDatos, "recibos");
        Files.createDirectories(recibos);
        log = Files.newBufferedWriter(Path.of(carpetaDatos, "pedidos.log"),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);   // buffer de 8 KB
    }

    // Un recibo por venta. Files.writeString abre, escribe y cierra (no deja descriptores abiertos).
    public synchronized void escribirRecibo(Pedido p, double precioUnitario) throws IOException {
        double total = precioUnitario * p.getCantidad();
        String texto = "========================================\n"
                     + "              FarmaciaYa\n"
                     + "     Recibo de venta - folio " + p.getId() + "\n"
                     + "========================================\n"
                     + "Fecha:       " + LocalDateTime.now().format(FECHA) + "\n"
                     + "Producto:    " + p.getProducto() + "\n"
                     + "Cantidad:    " + p.getCantidad() + "\n"
                     + String.format("P. unitario: $%.2f%n", precioUnitario)
                     + String.format("Total:       $%.2f%n", total)
                     + "----------------------------------------\n"
                     + "Gracias por su compra. Conserve su ticket.\n";
        Files.writeString(recibos.resolve("recibo-" + p.getId() + ".txt"), texto);
    }

    // Una linea por pedido: fecha;id;producto;cantidad;estado
    // Decision: flush en cada linea. Cuesta un write() por pedido, pero si se va la luz
    // no pierdo el registro de lo que ya se vendio, y el log se puede seguir con tail -f.
    public synchronized void registrarPedido(Pedido p, boolean atendido) throws IOException {
        log.write(LocalDateTime.now().format(FECHA) + ";" + p.getId() + ";" + p.getProducto() + ";"
                + p.getCantidad() + ";" + (atendido ? "ATENDIDO" : "RECHAZADO"));
        log.newLine();
        if (FLUSH_LOG) log.flush();
    }

    public synchronized void cerrar() throws IOException {
        log.flush();
        log.close();
    }
}
