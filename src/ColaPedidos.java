// ColaPedidos.java (semana 12) - lo que necesitan los trabajadores de una cola, sea el planificador
// de la semana 10 (FIFO/SJF, sin limite) o el buffer acotado de la semana 12.
public interface ColaPedidos {
    boolean ofrecer(Pedido p) throws InterruptedException;   // false = no entro (rechazado)
    Pedido tomar() throws InterruptedException;              // se duerme si esta vacia
    int tamano();
    String resumen();
}
