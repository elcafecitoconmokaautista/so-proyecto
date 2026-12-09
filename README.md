# so-proyecto

# Servidor de Pedidos - FarmaciaYa

Proyecto del curso Fundamentos de Sistemas Operativos.

- Alumno: Jose Jafed Bautista Garcia
- Código: 221886432
- Dominio: Farmacia

## Descripción

Servidor que recibe pedidos de medicamentos de varios mostradores (`ID;PRODUCTO;CANTIDAD`) y los atiende con un grupo de trabajadores que comparten el inventario de la farmacia. Revisa si hay existencia, descuenta, emite un recibo por cada venta y registra todos los pedidos. Fue creciendo semana a semana con los temas del curso: procesos, hilos, condición de carrera, exclusión mutua, interbloqueo, señales, planificación, memoria y E/S.

Lo que voy haciendo cada semana (comandos, salidas y lo que entendí) está en [`BITACORA.md`](BITACORA.md). Las retroalimentaciones del asesor están en `REVISION.md`.

## Estructura

```
src/          código Java
  Pedido.java              un pedido (ID;PRODUCTO;CANTIDAD, estado, hora de llegada)
  Producto.java            una línea del catálogo en memoria
  GeneradorPedidos.java    genera pedidos al azar con los productos del catálogo
  GestorInventario.java    inventario compartido (HashMap, métodos synchronized)
  PlanificadorPedidos.java cola FIFO / SJF con envejecimiento (semana 10)
  BufferPedidos.java       cola acotada BLOQUEAR / RECHAZAR / DESCARTAR_VIEJO (semana 12)
  ColaPedidos.java         interfaz común de las dos colas
  GestorArchivos.java      recibos y log de pedidos (semana 13)
  ServidorPedidos.java     el servidor
  ServidorSecuencial.java  versión sin hilos, solo para comparar tiempos (semana 4)
  PruebaCarrera, ContadorCarrera, PruebaRendimiento, PruebaBloqueo,
  PruebaTransferencia, PruebaTryLock, EstadoR, Zombi, Tragon,
  ConsultaLenta, Vacio     programas de prueba de cada semana
datos/        catalogo.txt, catalogo_original.txt, pedidos.log y recibos/ de ejemplo
evidencias/   salidas que pide cada semana (hilos, carrera, deadlock, señales, ...)
scripts/      compilar.sh y un script por semana que genera las evidencias
versiones/    GestorInventario sin candado (semana 5) y el servidor como quedó en la semana 8
despliegue/   servidor-pedidos.service (systemd, semana 8 extra)
Dockerfile    el servidor en un contenedor (semana 3 extra)
```

## Cómo compilar y correr

```bash
cd ~/so-proyecto
./scripts/compilar.sh              # o: javac src/*.java

# lo normal: RECHAZAR, 2 trabajadores, cola de 50
java -cp src GeneradorPedidos 50 | java -cp src ServidorPedidos

# otras configuraciones
java -cp src GeneradorPedidos 2000 | java -cp src ServidorPedidos BLOQUEAR 2 50   # politica trabajadores capacidad
java -cp src GeneradorPedidos 50   | java -cp src ServidorPedidos SJF 100         # planificador con envejecimiento
java -cp src ServidorPedidos RECHAZAR 2 50 --generador 20                         # el generador como proceso hijo
```

Opciones con `-D`: `-Dunidad=200` (ms que tarda cada pieza), `-Dpausa_ms=100` (el generador manda poco a poco), `-Dflushlog=false` (para ver el log vacío de la semana 13).

Para repetir las pruebas de las semanas 4 a 8 (un hilo por pedido, `-Dpool`, `-Dventanillas`) hay que usar la versión de esa semana: `cp versiones/ServidorPedidos_semana8.java.txt src/ServidorPedidos.java`.

## Formato de los datos

- Pedido: `ID;PRODUCTO;CANTIDAD` (por ejemplo `7;paracetamol;2`).
- Catálogo `datos/catalogo.txt`: `ID;NOMBRE;PRECIO;EXISTENCIA`, 8 medicamentos.
- Log `datos/pedidos.log`: `fecha;id;producto;cantidad;ATENDIDO|RECHAZADO`.
- Recibos: `datos/recibos/recibo-<id>.txt`.

## Decisiones del proyecto

| Tema | Decisión | Por qué |
|:---|:---|:---|
| Hilos (S4) | 2 trabajadores fijos que sacan pedidos de una cola | Con un hilo por pedido llegué a 5,141 hilos con 10,000 pedidos; con pool la memoria se queda estable. |
| Inventario (S6) | `synchronized` en todo `vender()` | La consulta y el descuento tienen que pasar juntos. Con candado: 10 ventas con 10 cajas y `cuadra=true` en 5 de 5 corridas; sin candado: 50 ventas con 10 cajas. |
| Interbloqueo (S7) | Orden global: INVENTARIO → LOG → contadores → recibos | Rompe la espera circular. Hoy el servidor nunca toma dos candados a la vez. |
| Apagado (S8) | Shutdown hook: deja de aceptar, vacía la cola (tope 10 s), cierra archivos e imprime resumen | Con SIGTERM/SIGINT no se pierde ningún pedido en curso; con SIGKILL no hay forma de evitarlo. |
| Planificación (S10) | SJF con envejecimiento disponible (`SJF 100`) | En la farmacia la mayoría de pedidos son cortos; SJF bajó la espera promedio de 6870 a 4292 ms. El envejecimiento evita que una receta grande espere para siempre. |
| Memoria (S11) | Catálogo completo en un `HashMap`, cargado una vez | ~832 bytes por producto; consultar en memoria fue ~7700 veces más rápido que leer el archivo. |
| Cola (S12) | Buffer acotado de **50** con política **RECHAZAR** | Al cliente se le avisa en el momento; una cola más grande solo hace más larga la espera. La cola sin límite tronó con `OutOfMemoryError` a los 624,315 pedidos en espera. |
| E/S (S13) | Recibo por venta (se abre, escribe y cierra) y `flush()` en cada línea del log | No perder lo vendido si se cae el servidor; el log se puede seguir con `tail -f`. |

## Mediciones para el integrador (semana 4)

`java -cp src GeneradorPedidos 200 | java -cp src ServidorPedidos` con la versión de un hilo por pedido (2 s por pedido):

| Pedidos | Tiempo | `nlwp` máximo | `%mem` |
|:---:|:---:|:---:|:---:|
| 200 | ~2.1 s | 219 | 0.8 % |
