// Pedido.java - un pedido de la farmacia. Formato de linea: ID;PRODUCTO;CANTIDAD
public class Pedido {

    private final int id;
    private final String producto;
    private final int cantidad;
    private final long horaLlegada;                 // semana 10: para medir cuanto espera en la cola
    private volatile String estado = "PENDIENTE";   // PENDIENTE | CONFIRMADO | RECHAZADO | DESCARTADO

    public Pedido(int id, String producto, int cantidad) {
        this.id = id;
        this.producto = producto;
        this.cantidad = cantidad;
        this.horaLlegada = System.currentTimeMillis();
    }

    // Parte "ID;PRODUCTO;CANTIDAD" y construye el objeto.
    public static Pedido desdeLinea(String linea) {
        String[] p = linea.trim().split(";");
        if (p.length != 3) throw new IllegalArgumentException("Formato invalido: " + linea);
        try {
            return new Pedido(Integer.parseInt(p[0].trim()),
                              p[1].trim().toLowerCase(),
                              Integer.parseInt(p[2].trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Numero invalido en: " + linea);
        }
    }

    // Sirve para descartar lineas como "Generador arrancado" que tambien viajan por la tuberia.
    public static boolean esLineaDePedido(String linea) {
        return linea.matches("\\s*\\d+;[^;]+;\\d+\\s*");
    }

    public int getId() { return id; }
    public String getProducto() { return producto; }
    public int getCantidad() { return cantidad; }
    public long getHoraLlegada() { return horaLlegada; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    // Mismo formato que la linea que llega por la tuberia
    @Override
    public String toString() {
        return id + ";" + producto + ";" + cantidad;
    }

    public String detalle() {
        return "Pedido[id=" + id + ", producto=" + producto
             + ", cantidad=" + cantidad + ", estado=" + estado + "]";
    }
}
