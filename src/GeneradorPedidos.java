// GeneradorPedidos.java - imprime N pedidos "ID;PRODUCTO;CANTIDAD" con productos del catalogo
// Uso: java GeneradorPedidos 20
//      java GeneradorPedidos 60 gigante     -> mete el pedido 999 de 50 piezas (inanicion, semana 10)
//      java -Dpausa_ms=100 GeneradorPedidos 200   -> los manda poco a poco (semana 8)
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GeneradorPedidos {

    // Por si no encuentra datos/catalogo.txt
    static final String[] RESPALDO =
        {"paracetamol", "ibuprofeno", "amoxicilina", "loratadina", "omeprazol", "naproxeno"};

    static final long PAUSA_MS = Long.getLong("pausa_ms", 0L);

    public static void main(String[] args) throws Exception {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 10;
        boolean gigante = args.length > 1 && args[1].equalsIgnoreCase("gigante");
        String[] productos = leerProductos();
        Random azar = new Random();

        System.out.println("Generador arrancado, PID " + ProcessHandle.current().pid());

        if (gigante) {
            // dos pedidos normales para ocupar a los trabajadores, luego el grande y una lluvia de chicos
            System.out.println("1;" + productos[0] + ";3");
            System.out.println("2;" + productos[1] + ";3");
            System.out.println("999;amoxicilina;50");
            System.out.flush();
            for (int i = 3; i <= n; i++) {
                String producto = productos[azar.nextInt(productos.length)];
                System.out.println(i + ";" + producto + ";" + (1 + azar.nextInt(2)));
                System.out.flush();
                Thread.sleep(100);
            }
        } else {
            for (int i = 1; i <= n; i++) {
                String producto = productos[azar.nextInt(productos.length)];
                int cantidad = 1 + azar.nextInt(5);   // de 1 a 5 piezas
                System.out.println(i + ";" + producto + ";" + cantidad);
                if (PAUSA_MS > 0) {
                    System.out.flush();
                    Thread.sleep(PAUSA_MS);
                }
            }
        }
        System.out.println("Generador termina");
    }

    // Lee los nombres de datos/catalogo.txt (ID;NOMBRE;PRECIO;EXISTENCIA) para que coincidan con el inventario
    static String[] leerProductos() {
        for (String ruta : new String[] {"datos/catalogo.txt", "../datos/catalogo.txt"}) {
            Path p = Path.of(ruta);
            if (!Files.exists(p)) continue;
            try {
                List<String> nombres = new ArrayList<>();
                for (String linea : Files.readAllLines(p)) {
                    linea = linea.trim();
                    if (linea.isEmpty() || linea.startsWith("#")) continue;
                    String[] c = linea.split(";");
                    if (c.length == 4) nombres.add(c[1].trim().toLowerCase());
                }
                if (!nombres.isEmpty()) return nombres.toArray(new String[0]);
            } catch (Exception e) {
                // si falla uso el respaldo
            }
        }
        return RESPALDO;
    }
}
