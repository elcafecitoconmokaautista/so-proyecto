// ConsultaLenta.java (semana 11, extra) - buscar el precio leyendo el archivo cada vez vs. el HashMap en memoria
// Uso: java -cp src ConsultaLenta datos/catalogo_grande.txt [consultas]
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Random;

public class ConsultaLenta {

    // Recorre el archivo hasta encontrar el producto. Cada consulta abre y lee el archivo.
    static double precioDesdeArchivo(String ruta, String nombre) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(ruta))) {
            String linea;
            while ((linea = br.readLine()) != null) {
                String[] c = linea.split(";");
                if (c.length == 4 && c[1].equals(nombre)) return Double.parseDouble(c[2]);
            }
        }
        return -1;
    }

    public static void main(String[] args) throws Exception {
        String ruta = args.length > 0 ? args[0] : "datos/catalogo_grande.txt";
        int consultas = args.length > 1 ? Integer.parseInt(args[1]) : 10000;
        int productos = 50000;

        // 1) leyendo el archivo en cada consulta
        Random azar = new Random(42);
        long t0 = System.nanoTime();
        double suma1 = 0;
        for (int i = 0; i < consultas; i++) {
            suma1 += precioDesdeArchivo(ruta, "producto" + (1 + azar.nextInt(productos)));
        }
        long archivoNs = System.nanoTime() - t0;

        // 2) con el catalogo en memoria (se carga una vez)
        GestorInventario g = new GestorInventario();
        g.cargarDesde(ruta);
        azar = new Random(42);   // mismas consultas
        t0 = System.nanoTime();
        double suma2 = 0;
        for (int i = 0; i < consultas; i++) {
            suma2 += g.precio("producto" + (1 + azar.nextInt(productos)));
        }
        long mapaNs = System.nanoTime() - t0;

        System.out.printf("Archivo: %d consultas en %.1f ms (%.3f ms por consulta, %.0f consultas/s)%n",
                consultas, archivoNs / 1e6, archivoNs / 1e6 / consultas, consultas / (archivoNs / 1e9));
        System.out.printf("HashMap: %d consultas en %.1f ms (%.5f ms por consulta, %.0f consultas/s)%n",
                consultas, mapaNs / 1e6, mapaNs / 1e6 / consultas, consultas / (mapaNs / 1e9));
        System.out.printf("El HashMap fue %.0f veces mas rapido (comprobacion: %s)%n",
                (double) archivoNs / mapaNs, suma1 == suma2 ? "mismos precios" : "NO coinciden");
    }
}
