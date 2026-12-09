// BufferPedidos.java (semana 12) - la cola de pedidos, ACOTADA.
// Cuando se llena aplica una politica: BLOQUEAR al productor, RECHAZAR el nuevo o DESCARTAR_VIEJO.
import java.util.ArrayDeque;
import java.util.Deque;

public class BufferPedidos implements ColaPedidos {

    public enum Politica { BLOQUEAR, RECHAZAR, DESCARTAR_VIEJO }

    private final Deque<Pedido> cola = new ArrayDeque<>();
    private final int capacidad;
    private final Politica politica;

    // Contadores: sin esto no se puede diagnosticar nada
    private int aceptados = 0;
    private int rechazados = 0;
    private int descartados = 0;
    private int maximoAlcanzado = 0;

    public BufferPedidos(int capacidad, Politica politica) {
        this.capacidad = capacidad;
        this.politica = politica;
    }

    // Devuelve true si el pedido entro, false si se rechazo.
    @Override
    public synchronized boolean ofrecer(Pedido p) throws InterruptedException {
        while (cola.size() >= capacidad) {
            if (politica == Politica.RECHAZAR) {
                rechazados++;
                return false;
            }
            if (politica == Politica.DESCARTAR_VIEJO) {
                Pedido viejo = cola.removeFirst();   // sale el mas antiguo, sin avisarle
                viejo.setEstado("DESCARTADO");
                descartados++;
                break;
            }
            wait();   // BLOQUEAR: el productor espera a que haya lugar
        }
        cola.addLast(p);
        aceptados++;
        maximoAlcanzado = Math.max(maximoAlcanzado, cola.size());
        notifyAll();   // 1) despierta a un trabajador: ya hay pedido
        return true;
    }

    @Override
    public synchronized Pedido tomar() throws InterruptedException {
        while (cola.isEmpty()) {
            wait();
        }
        Pedido p = cola.removeFirst();
        notifyAll();   // 2) despierta al productor bloqueado: ya hay lugar (sin este se queda dormido para siempre)
        return p;
    }

    @Override
    public synchronized int tamano() { return cola.size(); }

    @Override
    public synchronized String resumen() {
        boolean sinLimite = capacidad == Integer.MAX_VALUE;
        long pct = sinLimite ? 0 : (long) maximoAlcanzado * 100 / capacidad;
        return "capacidad=" + (sinLimite ? "SIN_LIMITE" : capacidad)
             + " politica=" + (sinLimite ? "SIN_LIMITE" : politica)
             + " aceptados=" + aceptados
             + " rechazados=" + rechazados
             + " descartados=" + descartados
             + " ocupacion_maxima=" + maximoAlcanzado
             + (sinLimite ? "" : " (" + pct + "%)");
    }
}
