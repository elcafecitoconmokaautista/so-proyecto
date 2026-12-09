// Producto.java (semana 11) - una linea del catalogo, ya en memoria
public class Producto {

    private final String id;
    private final String nombre;
    private final double precio;
    private int existencia;

    public Producto(String id, String nombre, double precio, int existencia) {
        this.id = id;
        this.nombre = nombre;
        this.precio = precio;
        this.existencia = existencia;
    }

    public String getId() { return id; }
    public String getNombre() { return nombre; }
    public double getPrecio() { return precio; }
    public int getExistencia() { return existencia; }

    public void setExistencia(int existencia) { this.existencia = existencia; }

    @Override
    public String toString() {
        return id + ";" + nombre + ";" + precio + ";" + existencia;
    }
}
