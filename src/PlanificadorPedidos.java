// PlanificadorPedidos.java (semana 10) - la cola de pedidos con politica elegible.
//   FIFO: el que llego primero.
//   SJF:  el pedido mas chico (menos piezas). Con envejecimiento: tamano efectivo = cantidad - espera/divisor
import java.util.ArrayList;
import java.util.List;

public class PlanificadorPedidos implements ColaPedidos {

    public enum Politica { FIFO, SJF }

    private final List<Pedido> cola = new ArrayList<>();
    private final Politica politica;
    private final long divisor;     // 0 = SJF puro (sin envejecimiento)

    // Estadisticas para comparar las politicas
    private long esperaTotal = 0;
    private long esperaMaxima = 0;
    private Pedido masPerjudicado = null;
    private int atendidos = 0;

    public PlanificadorPedidos(Politica politica, long divisor) {
        this.politica = politica;
        this.divisor = divisor;
    }

    public synchronized void encolar(Pedido p) {
        cola.add(p);
        notifyAll();   // despierta a algun trabajador que este esperando
    }

    // Saca el siguiente pedido segun la politica. Si no hay, el trabajador se duerme (espera pasiva).
    public synchronized Pedido siguiente() throws InterruptedException {
        while (cola.isEmpty()) {     // while y no if: al despertar hay que volver a revisar
            wait();                  // suelta el candado mientras duerme
        }

        Pedido elegido = cola.get(0);
        if (politica == Politica.SJF) {
            long ahora = System.currentTimeMillis();
            double mejor = tamanoEfectivo(elegido, ahora);
            for (Pedido p : cola) {
                double t = tamanoEfectivo(p, ahora);
                if (t < mejor) {
                    mejor = t;
                    elegido = p;
                }
            }
        }
        cola.remove(elegido);

        long espera = System.currentTimeMillis() - elegido.getHoraLlegada();
        esperaTotal += espera;
        atendidos++;
        if (espera > esperaMaxima) {
            esperaMaxima = espera;
            masPerjudicado = elegido;
        }
        return elegido;
    }

    // Para usarlo como ColaPedidos desde el servidor (semana 12)
    @Override public boolean ofrecer(Pedido p) { encolar(p); return true; }
    @Override public Pedido tomar() throws InterruptedException { return siguiente(); }
    @Override public int tamano() { return pendientes(); }
    @Override public synchronized String resumen() {
        return String.format("politica=%s%s atendidos=%d espera_promedio=%.2f ms espera_maxima=%d ms%s",
                politica, divisor > 0 ? " envejecimiento=/" + divisor : "", atendidos, esperaPromedio(),
                esperaMaxima, masPerjudicado != null ? " (pedido " + masPerjudicado + ")" : "");
    }

    private double tamanoEfectivo(Pedido p, long ahora) {
        if (divisor <= 0) return p.getCantidad();
        return p.getCantidad() - (double) (ahora - p.getHoraLlegada()) / divisor;
    }

    public synchronized int pendientes() { return cola.size(); }
    public synchronized int getAtendidos() { return atendidos; }
    public synchronized double esperaPromedio() { return atendidos == 0 ? 0 : (double) esperaTotal / atendidos; }
    public synchronized long getEsperaMaxima() { return esperaMaxima; }
    public synchronized Pedido getMasPerjudicado() { return masPerjudicado; }
    public Politica getPolitica() { return politica; }
    public long getDivisor() { return divisor; }
}
