# Bitácora del proyecto - FarmaciaYa

Proyecto del curso Fundamentos de Sistemas Operativos. Aquí voy anotando lo de cada semana: lo que corrí, lo que salió y lo que entendí de cada tema.

> Después de la revisión 1 reacomodé toda la bitácora por semanas porque estaba revuelta. Lo de las semanas 1 y 2 es lo mismo que ya tenía, solo lo ordené y le puse títulos.

## Semana 1 - Encuadre y configuración del entorno

### Entorno y repositorio (U1)

- Instalé WSL2 con Ubuntu en mi laptop y ahí trabajo todo el proyecto.
- Instalé el JDK y comprobé que funcionaran `java -version` y `javac -version`.
- Configuré git con mi nombre y correo de la universidad, cloné el repositorio `so-proyecto` en `~/so-proyecto` y desde ahí hago `git add`, `commit`, `pull` y `push`.
- Para ejecutar el servidor dejé un script chiquito en la raíz (`servidor`) que solo hace `java ServidorPedidos.java`.

---

## Semana 2 - Procesos y arquitectura del sistema

### Bloque 1 - Árbol de procesos observado

Salida completa en `evidencias/procesos.txt` (`ps -ef` en mi WSL).

| PID | PPID | STAT | Qué creo que es y por qué está en ese estado |
|:---:|:----:|:----:|:---------------------------------------------|
| 1   | 0    | Ss   | Es el proceso `init` (o `systemd`), la raíz de todos los procesos. Su PPID es 0 porque fue creado directamente por el kernel. Está en estado durmiente (S) porque se mantiene en segundo plano esperando señales para administrar los servicios del sistema. |
| 250 | 1    | Ss   | Es una instancia secundaria de init. Está en estado durmiente (S) porque está esperando iniciar algo. |
| 251 | 250  | S    | Es la shell de bash del usuario y está durmiendo (S) esperando la entrada del usuario (teclado/comandos en la terminal). |
| 4   | 1    | Sl   | Es el servicio de sistema de archivos `plan9` de WSL. Está durmiente (S) esperando alguna petición y corre en varios hilos (`l`). |

**El proceso con PID 1, ¿quién es y qué PPID tiene?**
El proceso con `PID 1` es el proceso de inicialización del sistema (`systemd` o `init` en Linux). Al buscarlo con `ps -ef | head -3` se ve que **su PPID es 0**. El 0 significa que no tiene un proceso padre en el espacio de usuario, sino que lo arrancó directamente el kernel.

**¿Por qué ese proceso es el único que no pudo ser creado por otro proceso?**
Por la cadena de arranque. Cuando el kernel ya está cargado en memoria e inicializó el hardware, necesita levantar el "espacio de usuario". Para eso ejecuta él mismo el primer programa (`init`/`systemd`) y le da el primer identificador (`PID 1`). Como es literalmente el primer proceso, no había ningún otro antes que pudiera crearlo con `fork()`.

### Bloque 2 - Servidor corriendo como proceso

Salida en `evidencias/servidor.txt`.

- **Mi PID y mi PPID, y quién es el padre de mi servidor:**
  Al buscar el proceso `ServidorPedidos` con `ps`, su **PID era 2195** y su **PPID 335**. El padre (335) es la sesión de bash en la pseudo-terminal `pts/0` desde donde arranqué el programa en Java (en `evidencias/procesos.txt` se ve `335 ... pts/0 ... -bash`).

- **En qué estado lo encontré y por qué en ese y no en otro:**
  Estaba en **Sl**. La **S** (sueño interrumpible) significa que el proceso está "durmiendo" esperando un evento: el servidor hace `Thread.sleep(5000)` entre cada mensaje de "En espera de pedidos", así que casi todo el tiempo está esperando. La **l** minúscula indica que el proceso tiene varios hilos, cosa normal en la JVM. No está en **R** (ejecutando) porque no tiene nada que calcular y suelta el procesador en vez de gastarlo.

- **Qué %cpu tenía y por qué ese número es el correcto para un servidor que "no está haciendo nada":**
  Tenía **0.4 %**. Es lo esperado para un servidor ocioso: está en reposo y no necesita ciclos del procesador. Ese poquito sale de tareas internas de Java (recolector de basura, compilador JIT, etc.). Si saliera 100 % querría decir que está en espera activa (un ciclo vacío preguntando la hora), que es justo lo que no queremos.

### Avance del proyecto

**Dominio:** Farmacia ("FarmaciaYa").

**Qué se pide:** un mostrador o una sucursal manda un pedido de un medicamento (`ID;PRODUCTO;CANTIDAD`) y el servidor revisa si hay existencia, lo vende y descuenta del inventario.

**Por qué el mostrador no puede tocar el disco directamente:** si cada cajero escribiera el inventario por su cuenta, dos podrían escribir al mismo tiempo y el archivo quedaría corrupto o con existencias que no son. Solo el servidor (el que recibe los pedidos, los valida y lleva el inventario) debe leer y escribir los datos; así hay un solo responsable de que los números cuadren.

#### Capas del sistema

1. **Presentación:** la pantalla del mostrador donde el empleado captura el medicamento y la cantidad.
2. **Aplicación:** el servidor de pedidos. Valida el pedido, revisa existencia, descuenta y genera el ticket.
3. **Datos:** el catálogo con precios y existencias, y el registro de ventas.

#### Mapa del servidor

| Unidad | Qué hará el servidor | Qué se rompe en el SO si no funciona |
|--------|----------------------|--------------------------------------|
| U1 | Arranca como un proceso y queda esperando pedidos | El servidor nunca arranca y ningún mostrador puede vender |
| U2 | Atiende varios pedidos a la vez con hilos y protege el inventario | Dos cajeros venden la última caja del mismo medicamento y el inventario queda negativo |
| U3 | Mantiene el catálogo en RAM para responder rápido | Cada consulta iría al disco y la fila en el mostrador crecería |
| U4 | Escribe tickets/recibos y el log de pedidos | No hay comprobante de la venta ni forma de auditar qué se vendió |
| U5 | Guarda en disco el inventario y las ventas del día | Si se apaga la máquina se pierde lo vendido y las existencias reales |
| U6 | Recibe pedidos de otras sucursales por la red | Las sucursales quedan incomunicadas y no pueden pedir producto |

---

## Semana 3 - Contenedores y concepto de proceso

### Antes de la clase - Bloque 1

**Cambio de contexto y por qué el descriptor guarda los registros del CPU**

El cambio de contexto es cuando el SO le quita el procesador a un proceso para dárselo a otro. Un núcleo solo ejecuta una cosa a la vez, entonces el SO va turnando a todos los procesos listos y como lo hace muy rápido parece que todos corren al mismo tiempo.

El detalle es que a un proceso no se le quita el CPU "en un punto limpio": se le quita a media ejecución, con valores en los registros (el contador de programa, el apuntador de pila, los registros generales). Si el SO no guardara eso en el descriptor del proceso (el PCB), cuando le regrese el CPU el proceso no sabría en qué instrucción iba ni con qué datos estaba trabajando. Por eso el descriptor guarda una copia de los registros: para restaurarlos y que el proceso siga como si nada.

Así se ve el descriptor de mi servidor desde `/proc/PID/status` (servidor esperando pedidos):

| Campo | Qué es | Valor |
|:---|:---|:---|
| Name | El nombre del ejecutable (no dice ServidorPedidos) | `java` |
| State | El estado, con su nombre completo | `S (sleeping)` |
| Pid / PPid | El suyo y el de su padre (el bash que lo lanzó) | `3664` / `3663` |
| Threads | Cuántos hilos tiene | `18` |
| VmSize | Memoria virtual reservada | `4183032 kB` |
| VmRSS | Memoria física que de verdad ocupa | `45872 kB` |

Me sorprendió que tenga 18 hilos sin haber creado yo ninguno; todos son de la JVM.

**Mi servidor dentro de un contenedor (namespace de PID y de red, cgroup de 256 MB)**

| Pregunta | Qué respondería mi servidor |
|---|---|
| ¿Qué PID crees que tienes? | Uno muy bajito, el 1 si es lo primero que arranca. Dentro de su namespace de PID el kernel le da otra numeración que empieza en 1, aunque afuera tenga su PID real. |
| ¿Cuántos procesos hay en la máquina? | Solo ve los de su contenedor (él y quizá un par más). Los demás procesos del host existen pero no los ve. |
| ¿Qué pasa si pide 400 MB de memoria? | No se los dan. El cgroup tiene tope de 256 MB y cuando lo rebasa el kernel lo mata (OOM killer), aunque la máquina tenga RAM libre. |

**Contenedor vs máquina virtual**

Una máquina virtual simula hardware completo y arriba corre otro sistema operativo con su propio kernel; por eso pesa gigas y tarda en arrancar. Un contenedor no tiene kernel propio: es un proceso normal del host al que el kernel le "pone lentes" con los namespaces (ve sus propios PIDs, su red, su hostname) y le pone límites con los cgroups (memoria, CPU). Por eso arranca en milisegundos y pesa lo que pesa la aplicación.

### Antes de la clase - Bloque 2 (proceso hijo)

Mi servidor lanza al generador como hijo con `ProcessBuilder` (`java -cp src ServidorPedidos --generador 2000000`) y lee lo que el hijo imprime. Mientras corría saqué `ps -ef | grep java` (`evidencias/hijo.txt`):

```text
root      3178  3158 99 15:57 ?        00:00:02 java -Dpool=4 -cp src ServidorPedidos --generador 2000000
root      3197  3178 39 15:57 ?        00:00:00 /usr/lib/jvm/java-21-openjdk-amd64/bin/java -cp src GeneradorPedidos 2000000
```

- **PID del padre y del hijo:** el servidor tiene PID **3178** y el generador **3197**. La columna PPID del generador dice 3178, o sea que el kernel lo registró como hijo directo de mi servidor. El propio servidor lo dice en su log: `Generador lanzado con PID 3197`.
- **Qué pasaría si quito el `waitFor()`:** el padre ya no esperaría a que el hijo termine ni sabría con qué código salió. Si el hijo termina y nadie lo recoge con `wait()`, se queda como **zombi** (estado `Z`) en la tabla de procesos hasta que el padre muera; y si el padre muere primero, el hijo queda huérfano y lo adopta el PID 1 (eso lo probé con `Zombi.java`, que lanza un `sleep 1` y no lo espera).
- **Por qué el hijo no puede modificar una variable de mi servidor:** cada proceso tiene su propio espacio de direcciones. Aunque los dos son `java`, son dos procesos distintos y el SO no deja que uno lea o escriba la memoria del otro. Lo único que comparten es lo que el kernel les presta, en este caso la tubería por donde viajan los pedidos.

### Bloque extra - Servidor en contenedor

Hice el `Dockerfile` en la raíz y lo construí con `docker build -t mi-servidor .`. Para poder medir, dentro del contenedor dejé corriendo un `sleep 300` y el servidor:

```text
UID          PID    PPID  C STIME TTY          TIME CMD
root           1       0  1 21:58 ?        00:00:00 bash -c sleep 300 & (sleep 600 | java -cp src ServidorPedidos)
root           7       1  0 21:58 ?        00:00:00 sleep 300
root           8       1  0 21:58 ?        00:00:00 bash -c sleep 300 & (sleep 600 | java -cp src ServidorPedidos)
root           9       8  0 21:58 ?        00:00:00 sleep 600
root          10       8  3 21:58 ?        00:00:00 java -cp src ServidorPedidos
```

| | Dentro del contenedor | Fuera (mi Ubuntu) |
|---|:---:|:---:|
| Líneas de `ps -ef \| wc -l` | 9 | 83 |
| PID del `sleep 300` | 7 | 3335 |
| PID del servidor | 10 | 3338 |
| `whoami` | root | root |

Es el mismo proceso visto desde dos namespaces: el kernel le lleva dos números.

### Durante la clase

Las dos muertes por memoria con `Tragon.java` (que pide bloques de 1 MB sin parar). Salidas en `evidencias/contenedor.txt`.

| Configuración | Hasta cuántos MB llegó | Qué mensaje salió | Quién lo mató |
|:---|:---:|:---|:---|
| Sin contenedor, `java -Xmx128m Tragon` | 62 MB | `java.lang.OutOfMemoryError: Java heap space` (código de salida 1) | La propia JVM |
| Contenedor `--memory=64m` con `-Xmx256m` | 45 MB | `Killed` (código de salida 137) | El kernel (OOM killer del cgroup) |

En el segundo caso Java ni se entera: en `dmesg` aparece `Memory cgroup out of memory: Killed process 3516 (java)`.

**¿Cuál PID es el "verdadero"?** La pregunta está mal planteada: los dos son verdaderos. El proceso es uno solo y el kernel le asigna un número en cada namespace de PID al que pertenece; el de afuera es el del namespace raíz y el de adentro es el que ve el contenedor.

La grabación de la sesión quedó en `evidencias/sesion-aula.txt`.

### Avance del proyecto

- **Qué es un contenedor y por qué no es una VM:** es un proceso aislado con namespaces y limitado con cgroups que usa el mismo kernel del host. Una VM trae su propio kernel sobre hardware simulado.
- **Qué guarda el SO en el descriptor de proceso:** PID y PPID, estado, registros del CPU guardados (contador de programa, pila), información de memoria (tabla de páginas), archivos abiertos, prioridad y contabilidad de tiempo.
- **Qué datos tiene un pedido en mi farmacia y por qué:** `ID;PRODUCTO;CANTIDAD`. El ID para poder rastrear el pedido y darle su ticket, el producto es el nombre del medicamento tal como está en el catálogo (así lo busco en el inventario) y la cantidad es cuántas cajas se llevan. Lo modelé en `src/Pedido.java` y el catálogo quedó en `datos/catalogo.txt` con 8 medicamentos (`ID;NOMBRE;PRECIO;EXISTENCIA`), existencias entre 5 y 15. El `GeneradorPedidos` toma los nombres de ese mismo archivo para que siempre coincidan.

---

## Semana 4 - Hilos

### Antes de la clase - Bloque 1

**1. Recorrido de estados de un pedido en mi servidor**

1. Llega la línea `3;amoxicilina;2` por la tubería y el servidor crea un hilo `pedido-3` y le hace `start()` → el hilo queda **Listo**, formado para que le den CPU.
2. El planificador lo escoge → pasa a **Ejecutando**: parte la línea y arma el objeto `Pedido`.
3. Hace `Thread.sleep(2000)` (simula buscar el medicamento y cobrar) → pasa a **Bloqueado**. Mientras está así no compite por el procesador y otros pedidos pueden correr.
4. Se cumplen los 2 s → vuelve a **Listo** y espera turno.
5. Otra vez **Ejecutando**: llama a `inventario.vender(...)`. Si en ese momento se le acaba el quantum, el kernel lo regresa a **Listo** aunque no haya terminado (eso es lo que hace que dos hilos puedan intercalarse en la sección crítica).
6. Registra `CONFIRMADO` o `RECHAZADO` y el hilo termina.

**2. Tabla pila/montón**

| Cosa de mi servidor | ¿Pila o montón? | ¿La comparten los hilos? |
|:---|:---:|:---:|
| El objeto `GestorInventario` con las existencias | Montón | Sí, es el mismo para todos |
| La variable local con el pedido que estoy atendiendo | Pila | No, cada hilo tiene la suya |
| El archivo de log abierto (`System.out`) | Es del proceso | Sí |

**3. Predicción (antes de la grieta)**

Si quedan 3 cajas de salbutamol y dos hilos atienden a la vez un pedido de 2 cada uno, los dos pueden leer "3" antes de que el otro descuente. Los dos dicen "sí hay", los dos venden y el inventario termina en 1 cuando en realidad vendí 4 cajas que no tenía. Creo que el inventario va a quedar mal o con ventas de más.

### Antes de la clase - Bloque 2 (un hilo por pedido)

- **Hilos en reposo:** 18 (`NLWP` con el servidor arrancado y sin pedidos).
- **Hilos con 5 pedidos en curso:** 23 (`evidencias/hilos.txt`):

```text
  PID NLWP STAT CMD
 3737   23 Sl   java -cp src ServidorPedidos
```

La diferencia son exactamente mis 5 hilos `pedido-1` ... `pedido-5` (en `top -H -p 3737` aparecen con esos nombres). Los otros 18 no los creé yo: son de la JVM (recolector de basura, compilador JIT, el hilo `main`, el que maneja señales, etc.).

**Tres líneas del log donde se ve que los pedidos se atienden al mismo tiempo:**

```text
[16:00:15.306] pedido-1 empieza a atender: 1;omeprazol;2
[16:00:15.309] pedido-2 empieza a atender: 2;ibuprofeno;4
[16:00:15.310] pedido-3 empieza a atender: 3;metformina;2
```

Empiezan con 4 ms de diferencia y los cinco `termino` salen juntos dos segundos después (`16:00:17.317` - `16:00:17.318`). Si fuera uno por uno, el último habría terminado 10 s después.

**Por qué `ps -ef` muestra una sola línea:** `ps -ef` lista procesos, y todos los hilos viven dentro del mismo proceso con el mismo PID. Para ver los hilos hay que pedirlo: `ps -o nlwp`, `ps -L` o `top -H`.

### Durante la clase

| | Tiempo real | Cada pedido | 10 pedidos deberían tardar… |
|---|---|---|---|
| ServidorSecuencial | 20.2 s | 2 s | 20 s (uno tras otro) |
| ServidorPedidos (hilos) | 2.2 s | 2 s | 2 s (todos juntos) |

**¿De dónde salió el tiempo?** No hicimos menos trabajo. Durante los `sleep` el procesador estaba sin hacer nada; con hilos esas esperas se traslapan. Si `atender` calculara en lugar de dormir, la mejora estaría limitada por los núcleos (tengo 2 en esta máquina), no por el número de hilos.

- Con 200 pedidos (`evidencias/carga200.txt`) el máximo fue **219 hilos** y **0.8 %** de memoria. Tardó como 2.1 s en atender los 200.
- La grieta: `ContadorCarrera` (1000 hilos que suman 1000 veces cada uno, debería dar 1,000,000):

| Corrida | Obtenido | Perdidos |
|:---:|---:|---:|
| 1 | 992,817 | 7,183 |
| 2 | 997,320 | 2,680 |
| 3 | 997,412 | 2,588 |
| 4 | 996,265 | 3,735 |
| 5 | 994,879 | 5,121 |

Ninguna corrida dio el millón y ninguna dio lo mismo.

### Avance del proyecto

**Qué es un hilo y en qué se diferencia de un proceso**

Un proceso es un programa en ejecución con su propio espacio de memoria. Un hilo es una línea de ejecución dentro de un proceso: varios hilos del mismo proceso comparten casi todo y solo tienen propio lo necesario para ejecutar.

| Recurso | ¿Lo comparten los hilos del mismo proceso? |
|:---|:---:|
| Montón (objetos, el inventario) | Sí |
| Pila (variables locales) | No |
| Archivos abiertos y sockets | Sí |
| Registros del CPU y contador de programa | No |
| PID | Sí, es el mismo |

**Por qué hilos y no un proceso por pedido (dos razones medidas)**

1. **Cuesta mucho menos.** Un proceso nuevo de Java arranca con ~46 MB de RSS (lo vi en la semana 3) y tarda decenas de milisegundos; un hilo solo necesita su pila. Con 200 pedidos en curso el servidor tuvo 219 hilos y apenas 0.8 % de memoria.
2. **Comparten el inventario.** Todos los hilos ven el mismo `GestorInventario`. Con procesos tendría que pasar las existencias por una tubería o un archivo, porque un proceso no puede tocar la memoria de otro.

**Mi hipótesis del contador:** `piezasVendidas++` no es una sola instrucción, son tres: leer, sumar y escribir. Si el SO interrumpe a un hilo entre leer y escribir, otro hilo lee el mismo valor viejo y cuando los dos escriben uno pisa al otro. Por eso se pierden sumas y cada corrida da algo diferente.

### Extra - Pool de 4 hilos vs un hilo por pedido

| | Un hilo por pedido | Pool de 4 (`-Dpool=4`) |
|:---|:---:|:---:|
| `nlwp` con 10 pedidos en curso | 28 (18 + 10) | 22 (18 + 4) |
| Cuántos empiezan al mismo tiempo | los 10 | 4 |
| Cuánto tarda el último en terminar | ~2.2 s | ~6.2 s (tandas de 4, 4 y 2) |
| Qué pasa con 10,000 pedidos | En mi máquina no tronó pero llegó a **5,141 hilos** vivos al mismo tiempo; con menos RAM sale `OutOfMemoryError: unable to create native thread` | Siempre 4 trabajando y el resto esperando en la cola; la memoria se queda estable |

**¿Cuántos hilos debería tener el pool?** Depende de qué hacen los pedidos. Si casi todo el tiempo esperan (disco, red, `sleep`) conviene tener más hilos que núcleos (`nproc`), porque mientras unos esperan otros usan el CPU. Si los pedidos calculan, más hilos que núcleos no ayuda, solo agrega cambios de contexto; ahí lo bueno es más o menos `nproc`. En la farmacia casi todo es espera (consultar, cobrar, imprimir), así que me iría por un pool de varias veces `nproc`, pero con tope.

---

## Semana 5 - Condición de carrera

### Antes de la clase - Bloque 1

**1. Tabla de intercalado (quedan 3 cajas de salbutamol, llegan dos pedidos de 2)**

| Instante | Hilo A (mostrador 1, pide 2) | Hilo B (mostrador 2, pide 2) | Existencia en memoria |
|:---:|:---|:---|:---:|
| 1 | LEE existencia → 3 | | 3 |
| 2 | | LEE existencia → 3 | 3 |
| 3 | Comprueba 3 >= 2 → sí | | 3 |
| 4 | | Comprueba 3 >= 2 → sí | 3 |
| 5 | ESCRIBE 3 - 2 = 1 | | 1 |
| 6 | | ESCRIBE 3 - 2 = 1 | **1** |

**Número imposible: 1.** Se confirmaron dos ventas de 2 (4 cajas) y solo había 3. Si se hubieran atendido uno tras otro, el segundo pedido se rechaza y queda 1 caja con 2 vendidas; o, si de verdad salieron 4 cajas, la existencia tendría que ser -1. Que diga 1 con 4 cajas vendidas no corresponde a ningún orden real: se perdió un descuento.

**2. Mi sección crítica**

```java
public boolean vender(String producto, int cantidad) {
    Integer disponible = existencias.get(producto);      // <- empieza aqui
    if (disponible == null) return false;
    if (disponible >= cantidad) {
        existencias.put(producto, disponible - cantidad);
        ventasConfirmadas++;                              // <- termina aqui
        return true;
    }
    ventasRechazadas++;
    return false;
}
```

Empieza en el `get` porque ahí leo el dato con el que voy a decidir si vendo. Termina cuando ya escribí la nueva existencia y conté la venta. Si otro hilo entra en medio, decide con un dato que ya no es cierto. No basta con proteger solo el `put`: el problema es que la decisión (`if`) y el descuento tienen que pasar juntos.

**3. El costo en mi negocio**

- **"Dice 3 y hay 0":** le cobro al cliente un medicamento que no tengo. Hay que devolverle el dinero, se va molesto y, en una farmacia, alguien se puede quedar sin su tratamiento ese día.
- **"Dice 0 y hay 3":** el sistema rechaza la venta y el cliente se va a otra farmacia teniendo yo el producto en el anaquel. Pierdo la venta.

No cuestan lo mismo: sobrevender es peor porque además de perder dinero afecta al paciente.

### Antes de la clase - Bloque 2 (carrera reproducida)

Con la versión sin candado (`versiones/GestorInventario_roto.java.txt`) y `./scripts/s05_carrera_rota.sh 50 10`: 50 cajeros intentan vender 1 caja de paracetamol cada uno y solo hay 10. Salida en `evidencias/carrera.txt`.

| Corrida | Confirmadas | Rechazadas | Existencia final | ¿Cuadra? |
|:---:|:---:|:---:|:---:|:---:|
| 1 | 50 | 0 | 5 | No |
| 2 | 50 | 0 | 2 | No |
| 3 | 50 | 0 | 2 | No |
| 4 | 50 | 0 | 1 | No |
| 5 | 50 | 0 | 4 | No |

- **Cuál de los dos síntomas me salió:** los dos. Se confirmaron 50 ventas con solo 10 cajas (más ventas que existencia) y además `10 - 50` no da la existencia final que quedó (descuentos perdidos). Se ve más claro en la corrida 4.
- **Qué configuración necesité:** falló desde la primera vez. Con 10 cajeros y 10 cajas también falla (me daba 10 confirmadas y existencia final 9), pero con 50 cajeros el desastre es más obvio.
- **Cuánto habría cobrado de más:** en la corrida 4 confirmé 50 ventas teniendo 10 cajas, o sea 40 cajas de paracetamol vendidas sin existir. A $25.50 cada una son **$1,020** cobrados por producto que no tengo y que tendría que devolver.

### Extra - Tasa de fallo con y sin `sleep`

`./scripts/s05_barrido.sh roto` y `./scripts/s05_barrido.sh sinpausa` (20 corridas por configuración, existencia 10):

| Cajeros | Fallos con `sleep(1)` | Fallos sin `sleep` |
|:---:|:---:|:---:|
| 2 | 20/20 | 5/20 |
| 5 | 20/20 | 3/20 |
| 10 | 20/20 | 4/20 |
| 50 | 20/20 | 4/20 |
| 100 | 20/20 | 4/20 |
| 500 | 20/20 | 0/20 |

El `sleep` no crea el error, solo hace más ancha la ventana entre leer y escribir. Sin él sigue fallando, nada más que menos seguido. Y que una configuración dé 0/20 (500 cajeros sin pausa) no quiere decir que sea segura: ahí los hilos tardan tanto en crearse que casi no coinciden, pero la probabilidad no es cero. Con más núcleos o más carga va a pasar.

### Durante la clase

En el pizarrón nadie obtuvo el mismo resultado dos veces, y a los que tienen más núcleos les fallaba más. Conclusión: una prueba que pasa no demuestra que el código esté bien.

Las 3 ideas para arreglarlo y mi apuesta:

1. **Esperar un poco antes de vender:** solo cambia la probabilidad, no quita la ventana. Es la que *solo parece funcionar*.
2. **Volver a comprobar después de descontar:** entre la segunda comprobación y la escritura sigue habiendo ventana. También solo parece funcionar.
3. **Que un solo hilo atienda el inventario (o un candado):** esta sí funciona, pero es la *cara*, porque los pedidos pasan de uno en uno por esa parte.

### Avance del proyecto

- **Qué es una condición de carrera:** cuando el resultado depende del orden en que el SO intercala a los hilos que tocan un dato compartido. Si el orden "malo" pasa, el dato queda mal.
- **Mi sección crítica:** desde el `get` de la existencia hasta el `put` y el contador (código arriba).
- **Por qué este error es distinto a los demás:** no truena, no sale excepción, no es reproducible a voluntad y el código "se ve bien". Puede pasar en producción y no pasar cuando lo estás revisando.
- **Mi apuesta:** proteger `vender` completo con `synchronized`, porque así la consulta y el descuento pasan juntos.

---

## Semana 6 - Exclusión mutua, espera activa y semáforos

### Antes de la clase - Bloque 1

**1. Por qué la bandera `boolean ocupado` no funciona**

```java
while (ocupado) { }   // espero
ocupado = true;       // entro
```

| Instante | Hilo A | Hilo B | `ocupado` |
|:---:|:---|:---|:---:|
| 1 | Lee `ocupado` → false, sale del while | | false |
| 2 | | Lee `ocupado` → false, sale del while | false |
| 3 | Escribe `ocupado = true` y entra | | true |
| 4 | | Escribe `ocupado = true` y entra | true |

Los dos están adentro. Entre revisar la bandera y ponerla hay otra ventana, igual que con el inventario. Para que funcione, revisar y poner tienen que ser una sola operación atómica del hardware (test-and-set o compare-and-swap), que es lo que usan por dentro `synchronized` y `Semaphore`.

**2. Respuesta a la semana 2: ciclo vacío vs bloqueo**

El ciclo vacío (`EstadoR.java`) se queda en estado **R** y el SO le sigue dando turnos porque no tiene forma de saber que el ciclo no hace nada útil: 100 % de un núcleo. Con `Thread.sleep` o esperando un candado de `synchronized`, el hilo queda **bloqueado** (S): el SO lo saca de la cola de listos y no le da CPU hasta que pase lo que espera (que se cumpla el tiempo o que liberen el candado): ~0 %. `synchronized` hace eso mismo con los hilos que no pueden entrar: los duerme en vez de dejarlos preguntando.

**3. Mi decisión**

Uso `synchronized` en `vender()` del `GestorInventario`, porque la consulta y el descuento deben pasar juntos y solo un hilo a la vez puede tocar las existencias. También los métodos que leen (`existencia`, contadores) para que no lean a medias.

`Semaphore(N)` con N > 1 me sirve para lo que se ocupa y se libera, por ejemplo las **cajas de cobro del mostrador**: si tengo 3 cajas, `Semaphore(3)`; el cuarto cliente espera bloqueado hasta que una caja se libere (`-Dventanillas=3` en mi servidor). El `release()` siempre va en un `finally`.

### Antes de la clase - Bloque 2 (inventario protegido)

`./scripts/s06_carrera_resuelta.sh 50 10` (misma prueba de la semana 5, ahora con `src/GestorInventario.java`). Salida en `evidencias/carrera_resuelta.txt`.

| Corrida | Antes: confirmadas | Antes: final | Después: confirmadas | Después: final |
|:---:|:---:|:---:|:---:|:---:|
| 1 | 50 | 5 | 10 | 0 |
| 2 | 50 | 2 | 10 | 0 |
| 3 | 50 | 2 | 10 | 0 |
| 4 | 50 | 1 | 10 | 0 |
| 5 | 50 | 4 | 10 | 0 |

Ahora las cinco corridas dan `CUADRA = true` y exactamente lo mismo: 10 vendidas, 40 rechazadas, existencia 0.

**Dónde empieza y termina mi sección crítica**

```java
public synchronized boolean vender(String producto, int cantidad) {
    Integer disponible = existencias.get(producto);   // empieza: leo el dato con el que decido
    if (disponible == null) { ventasRechazadas++; return false; }
    if (disponible >= cantidad) {
        existencias.put(producto, disponible - cantidad);
        vendidas.put(producto, vendidas.get(producto) + cantidad);
        ventasConfirmadas++;                          // termina: ya quedó todo actualizado
        return true;
    }
    ventasRechazadas++;
    return false;
}
```

Si protejo solo el descuento (`put`), dos hilos pueden seguir leyendo la misma existencia y pasar el `if` al mismo tiempo. Lo probé en clase (abajo).

**Por qué ahora las 5 corridas dan lo mismo:** ya no puede pasar que dos hilos estén entre la consulta y el descuento al mismo tiempo. El orden en que el SO los intercale ya no cambia el resultado.

**¿`cargarDesde` necesita `synchronized`?** En mi versión no le puse uno propio: se llama una sola vez al arrancar, cuando solo existe el hilo `main`, y cada producto entra por `agregar()`, que sí está protegido. Si algún día se recargara el catálogo con el servidor atendiendo, ahí sí habría que protegerlo completo para que nadie vea un inventario a medio cargar.

Servidor completo con 200 pedidos (`evidencias/servidor_protegido.txt`): 31 confirmadas, 169 rechazadas (se acabó la existencia) y todas las líneas con `cuadra=true`.

### Extra - Rendimiento con y sin candado

`./scripts/s06_rendimiento.sh` (1000 ventas por hilo, sin la pausa de 1 ms):

| Hilos | Sin candado (ms) | Con candado (ms) |
|:---:|:---:|:---:|
| 1 | 1 | 2 |
| 2 | 4 | 3 |
| 4 | 2 | 5 |
| 8 | 5 | 10 |
| 16 | 13 | 18 |
| 32 | 9 | 18 |

Los tiempos son tan chicos que bailan mucho, pero la tendencia sí se ve: la versión protegida tarda más conforme hay más hilos porque atiende de uno en uno; la rota va más rápido pero da resultados incorrectos. Mi propuesta para que escale es **un candado por producto**: vender paracetamol no debería bloquear a quien vende omeprazol. El riesgo es que si un pedido necesita dos productos se pueden trabar (semana 7).

### Durante la clase (rompe tu solución)

- **Candado solo en el descuento** (`synchronized` alrededor del `put` nada más), 50 cajeros y 3 cajas: confirmó 32, 18 y 28 ventas con 3 cajas. Vuelve a fallar. **Regla: la sección crítica empieza donde se lee el dato con el que se decide.**
- **`synchronized` en todo `atender`**, 10 pedidos: **20.2 s** en lugar de 2.2 s, igual que el servidor secuencial. Correcto pero sin paralelismo. **Regla: lo más chica posible, pero no más chica que lo que tiene que pasar junto.**
- **`Semaphore(3)`** (`-Dventanillas=3`): en el log entran `pedido-1`, `2` y `3` con "libres: 2, 1, 0", y el `pedido-4` entra justo 2 s después, cuando se libera una. Los que esperan están bloqueados, no gastan CPU.

### Avance del proyecto

- **Exclusión mutua:** que solo un hilo a la vez ejecute la sección crítica. Una solución correcta tiene que dar **exclusión mutua**, **progreso** (si nadie está adentro, alguien que quiera entrar debe poder hacerlo) y **espera acotada** (nadie espera para siempre).
- **Mecanismo elegido y dónde:** `synchronized` en los métodos de `GestorInventario` (`agregar`, `vender`, `existencia`, contadores, `resumen`).
- **Antes/después:** 50 confirmadas con 10 cajas → 10 confirmadas y `cuadra=true` en las cinco corridas.
- **Las dos reglas:** el candado no puede ser tan chico que deje fuera la consulta, ni tan grande que meta el `sleep` de atender adentro.

---

## Semana 7 - Interbloqueo

### Antes de la clase - Bloque 1 (condiciones de Coffman)

**1. Escenario de interbloqueo en mi farmacia**

Recursos: `INVENTARIO` (candado de las existencias) y `LOG` (candado del registro de ventas).

```text
Hilo A (vender un pedido)                 Hilo B (corte de caja / reporte)
1. Toma INVENTARIO                        1. Toma LOG
2. Descuenta las cajas vendidas           2. Escribe el encabezado del reporte
3. Pide LOG para anotar la venta          3. Pide INVENTARIO para leer existencias
   -> se queda esperando a B                 -> se queda esperando a A
```

Ninguno suelta lo que tiene, así que los dos se quedan esperando para siempre. El servidor no truena ni marca error; simplemente los mostradores dejan de recibir respuesta.

**2. Tabla de Coffman**

| Condición | ¿Se cumple? ¿Por qué? |
|:---|:---|
| Exclusión mutua | Sí. Cada candado (`synchronized`) solo lo puede tener un hilo a la vez. |
| Retención y espera | Sí. A se queda con INVENTARIO mientras pide LOG, y B se queda con LOG mientras pide INVENTARIO. |
| Sin expropiación | Sí. Nadie le puede quitar un monitor a un hilo; solo él lo suelta al salir del bloque. |
| Espera circular | Sí. A espera a B y B espera a A. |

**3. Orden global de recursos**

1. `INVENTARIO`
2. `LOG` de ventas
3. Contadores / estadísticas
4. Archivo de recibos

Regla: si un hilo necesita varios, los pide siempre en orden creciente (nunca pide el 1 teniendo el 2).

En mi servidor actual solo se toma **un** candado (el del inventario dentro de `vender`; `registrar` no toma ninguno propio), así que hoy no puede trabarse. Lo revisé método por método. El orden queda para cuando agregue los recibos y el log (semana 13).

### Antes de la clase - Bloque 2 (interbloqueo provocado)

`./scripts/s07_deadlock.sh`, que corre `PruebaBloqueo` (dos cajeros que piden los candados en orden cruzado), saca `ps` y `jstack`. El volcado completo quedó en `evidencias/deadlock.txt`.

La salida del programa se queda así y ya no avanza:

```text
cajero-1: tomo INVENTARIO
cajero-2: tomo LOG
cajero-1: quiero LOG
cajero-2: quiero INVENTARIO
```

**Las líneas de `jstack` que prueban el ciclo**

```text
"cajero-1":
	- waiting to lock <0x00000000a5f18bf8> (a java.lang.Object)
	- locked <0x00000000a5f18be8> (a java.lang.Object)
"cajero-2":
	- waiting to lock <0x00000000a5f18be8> (a java.lang.Object)
	- locked <0x00000000a5f18bf8> (a java.lang.Object)
```

- `cajero-1` **tiene** `...be8` (INVENTARIO) y **espera** `...bf8` (LOG).
- `cajero-2` **tiene** `...bf8` (LOG) y **espera** `...be8` (INVENTARIO).
- Cruzando los números se cierra el ciclo: cada uno espera justo el que tiene el otro. Arriba de eso `jstack` lo dice directo: `Found one Java-level deadlock`.

**Mi `ps` del proceso trabado y por qué se ve sano** (`evidencias/ps_bloqueado.txt` a los 2 s; lo volví a ver a los 15 s):

```text
  PID NLWP STAT %CPU %MEM     ELAPSED CMD
20807   20 Sl    0.6  0.5       00:15 java -cp src PruebaBloqueo
```

Estado `S` y casi 0 % de CPU, que es exactamente como se ve un servidor sano esperando pedidos. Los hilos trabados están dormidos esperando un monitor, no gastan procesador, no hay excepción ni nada en el log. Con `ps` no se puede saber; hace falta `jstack`.

**Qué condición rompí al arreglarlo:** la **espera circular**. Con `java -cp src PruebaBloqueo ordenado` los dos cajeros piden primero INVENTARIO y luego LOG, y los dos llegan a "tengo los dos". Escogí esa porque las otras tres no se pueden quitar sin romper algo: la exclusión mutua es la que protege el inventario, pedir todo por adelantado (retención y espera) desperdicia recursos y quitarle un candado a la fuerza a un hilo dejaría el inventario a medio actualizar.

### Extra - Orden global vs `tryLock`

`java -cp src PruebaTryLock`:

```text
cajero-2: no pude, reintento 1
cajero-1: no pude, reintento 1
cajero-2: no pude, reintento 2
cajero-1: tengo los dos
cajero-2: tengo los dos
```

| | Orden global | `tryLock` con tiempo límite |
|:---|:---|:---|
| Qué hace | Previene: el ciclo no se puede formar | Evita: si no consigue el segundo candado, suelta el primero y reintenta |
| Costo | Casi nada | Reintentos y esperas |
| Con código de terceros | No sirve si no controlo en qué orden piden | Sí funciona |
| Riesgo | Que alguien no respete el orden | Livelock |

**Livelock:** los hilos no están bloqueados, están "trabajando" (toman, fallan, sueltan, reintentan) pero ninguno avanza y sí gastan CPU. Por eso el reintento lleva una espera aleatoria, para que no vuelvan a chocar al mismo tiempo.

### Durante la clase

- `java -cp src PruebaTransferencia` (un candado por producto y transferencias de paracetamol a ibuprofeno y al revés al mismo tiempo) se trabó; lo tuve que cortar con `timeout`. Aquí el orden de los candados lo ponen los datos, no el código. Con `ordenado` (siempre primero el nombre menor con `compareTo`) terminó: `Listo: {ibuprofeno=102, paracetamol=98}`.
- **Diagnóstico a ciegas:** con el `jstack` de un compañero se buscan los hilos que dicen `waiting to lock`, se anota qué tiene cada uno en `locked` y se cruzan los números. La línea donde está trabado sale en el `at ...(Archivo.java:linea)`; en el mío era `PruebaBloqueo.java:22` para cajero-1 y `:37` para cajero-2.
- Sobre matar al proceso trabado: en mi prueba con `kill` (SIGTERM) **sí murió**. La JVM recibe la señal en su propio hilo, no en los cajeros, y como `PruebaBloqueo` no tiene shutdown hook que necesite esos candados, termina. Si el hook necesitara el candado del inventario, ahí sí se quedaría trabado y solo quedaría `kill -9`.

### Avance del proyecto

- **Qué es un interbloqueo:** un grupo de hilos donde cada uno espera un recurso que tiene otro del grupo, y por eso ninguno avanza. Necesita las 4 condiciones de Coffman al mismo tiempo.
- **Cómo se diagnostica:** `ps -o pid,stat,%cpu` (se ve sano, así que no sirve para detectarlo) y luego `jstack PID` buscando `Found one Java-level deadlock` y los `locked` / `waiting to lock`.
- **Qué condición rompo:** espera circular, con el orden global de arriba.
- **`ps` trabado vs ocioso:** son iguales (S, ~0 % CPU). La diferencia es que el ocioso responde si le mandas un pedido y el trabado no.

---

## Semana 8 - Señales y comunicación entre procesos

### Antes de la clase - Bloque 1

**1. Por qué `SIGKILL` no se puede atrapar y qué le pasó a mi proceso trabado**

`SIGKILL` (9) no se le entrega al programa: la ejecuta el kernel directamente y borra el proceso sin preguntarle nada. Por eso no hay manejador, no corre el shutdown hook y no se ejecuta ninguna limpieza; es la garantía de último recurso para matar algo que no responde. `SIGSTOP` tampoco se puede atrapar.

Con el `PruebaBloqueo` trabado de la semana 7, un `kill` normal (SIGTERM) sí lo terminó en mi máquina, porque la señal la atiende un hilo de la JVM que no estaba trabado y el programa no tiene un hook que necesite los candados. Si mi servidor tuviera un hook que pidiera el candado del inventario y el inventario estuviera trabado, el hook se quedaría esperando y ahí `kill` no serviría: solo `kill -9`.

**2. Mi plan de apagado ordenado**

Si el servidor muere en seco puede quedar una venta cobrada sin descontar del inventario, un ticket sin imprimir o el registro del día sin guardar.

1. **Dejar de aceptar pedidos nuevos** (bandera `apagando = true`; el ciclo que lee la tubería ya no despacha).
2. **Terminar los pedidos que ya empezaron** (esperar a los hilos con `join`, con tope de 10 s para no quedarse colgado).
3. **Guardar lo pendiente y cerrar archivos** (log, recibos; esto lo completé en la semana 13).
4. **Imprimir el resumen** (recibidos, confirmados, rechazados y si cuadra el inventario) y salir.

**3. Tabla de mecanismos**

| Necesito… | Mecanismo | Por qué |
|:---|:---|:---|
| Avisarle a mi servidor que se apague | Señal (`SIGTERM` / `SIGINT`) | Solo necesito un aviso, no mandar datos. Es la forma estándar en Linux (`kill`, `systemctl stop`, Ctrl+C). |
| Mandarle pedidos desde el generador | Tubería (`\|` o `ProcessBuilder`) | Es un flujo de líneas en un solo sentido entre procesos emparentados en la misma máquina. |
| Que un mostrador en otra máquina me mande pedidos | Socket | Ni la tubería ni la FIFO cruzan de una máquina a otra; para eso se necesita la red. |

### Antes de la clase - Bloque 2 (apagado ordenado y tubería)

`./scripts/s08_senales.sh` arranca el servidor con 20 pedidos en curso (cada uno tarda 2 s) y le manda una señal distinta a los 2 s. Salida en `evidencias/senales.txt`.

> Atorón: la primera vez el SIGINT "no hacía nada". Era porque bash, cuando corre un script sin control de trabajos, hace que los procesos en segundo plano ignoren SIGINT. Le agregué `set -m` al script y ya funcionó igual que un Ctrl+C en la terminal.

- **Las tres salidas comparadas:** con SIGTERM y SIGINT aparece `Senal de apagado recibida. No se aceptan pedidos nuevos.`, después terminan los pedidos que estaban a medias (`pedido-2 termino`, etc.) y al final el `Resumen final` con todo cuadrando. Con SIGKILL el log se corta en seco en la última línea que alcanzó a escribir: `pedido-20 empieza a atender: 20;paracetamol;1`. No hay mensaje de apagado ni resumen.
- **Qué se perdió con SIGKILL en mi farmacia:** los 20 pedidos que se estaban atendiendo. Ninguno llegó a descontar inventario ni a confirmarse, pero el cliente ya estaba en el mostrador esperando. Si hubiera tenido ventas a medio guardar o recibos en el buffer, también se habrían perdido.
- **Por qué la bandera es `volatile`:** el hook de apagado corre en otro hilo. Sin `volatile`, el hilo que lee pedidos podría quedarse con una copia vieja de `apagando` (en un registro o en la caché del núcleo) y nunca ver que cambió a `true`. `volatile` obliga a que todos lean y escriban la variable en memoria principal.

**Generador como hijo por tubería y SIGINT a media carga.** Corrí `java -Dpausa_ms=100 -cp src ServidorPedidos --generador 200` (el hijo manda un pedido cada 100 ms) y a los 3.5 s le mandé SIGINT:

```text
  PID  PPID STAT CMD
21413 21393 Sl   java -Dpausa_ms=100 -cp src ServidorPedidos --generador 200
21432 21413 Sl   /usr/lib/jvm/java-21-openjdk-amd64/bin/java -Dpausa_ms=100 -cp src GeneradorPedidos 200
```

```text
[16:07:03.618] Senal de apagado recibida. No se aceptan pedidos nuevos.
[16:07:03.619] Recibido el pedido 34. Hilos vivos: 22
[16:07:03.631] El generador termino con codigo 143
[16:07:05.520] Resumen final:
[16:07:05.521]   Pedidos recibidos:  34
[16:07:05.521]   Ventas confirmadas: 24
[16:07:05.521]   Ventas rechazadas:  9
```

El servidor dejó de leer, mató al hijo (código 143 = 128 + 15, o sea que el hijo recibió SIGTERM con `destroy()`), esperó a los pedidos en curso y sacó el resumen. Pero 24 + 9 = 33, no 34: **el pedido 34 se perdió**. Llegó un milisegundo después de la señal, justo cuando el hook ya había copiado la lista de hilos que iba a esperar, entonces nadie lo esperó y la JVM terminó antes de que acabara. Es otra pequeña carrera, ahora entre el hilo que lee y el hook. Lo corregí después: en la versión final del servidor (semana 12) los pedidos entran a una cola y el apagado espera a que la cola y los trabajadores queden vacíos.

### Extra A - Tubería con nombre (FIFO)

```text
$ mkfifo datos/cajero.pipe
prw-r--r-- 1 root root 0 Dec  9 16:07 datos/cajero.pipe
$ java -cp src ServidorPedidos --fifo datos/cajero.pipe &
$ echo "1;paracetamol;2" > datos/cajero.pipe
```

El servidor recibió los pedidos de dos `echo` distintos (procesos no emparentados) y con `salir` terminó. La `p` al inicio de `ls -l` dice que es una tubería, no un archivo normal: no guarda nada en disco.

| | Tubería anónima (`\|`) | FIFO (`mkfifo`) | Socket |
|:---|:---:|:---:|:---:|
| Procesos no emparentados | No | Sí | Sí |
| Entre máquinas | No | No | Sí |
| Tiene nombre en el sistema de archivos | No | Sí | Puerto/dirección |

### Durante la clase

| | Recibidos | Terminados | Perdidos | ¿Resumen final? |
|:---|:---:|:---:|:---:|:---:|
| SIGTERM | 20 | 20 | 0 | Sí |
| SIGINT | 20 | 20 | 0 | Sí |
| SIGKILL | 20 | 0 | 20 | No |

### Avance del proyecto

- **Qué es una señal:** un aviso asíncrono que el kernel le entrega a un proceso; solo lleva un número (2 = SIGINT, 9 = SIGKILL, 15 = SIGTERM, 17 = SIGCHLD...). El proceso puede atraparla con un manejador, ignorarla o dejar la acción por defecto, salvo SIGKILL y SIGSTOP.
- **Qué hace mi servidor al apagarse y por qué en ese orden:** primero deja de aceptar (para que la cola no siga creciendo mientras cierro), luego termina lo que ya empezó (para no dejar ventas a medias), luego guarda y cierra archivos, y al final imprime el resumen (ya con los números finales).
- **Cómo se comunican procesos sin memoria compartida:** por canales que presta el kernel: señales para avisos, tuberías y FIFOs para flujos de datos en la misma máquina y sockets para otra máquina.
- **Pedidos perdidos con cada señal:** SIGTERM 0, SIGINT 0, SIGKILL 20 de 20 (y con el generador como hijo, 1 de 34 por la carrera del hook).

---

## Semana 9 - Revisión 1

Semana de revisión (ver `REVISION.md`). Lo que me marcaron: el repositorio se quedó en la semana 3 y la bitácora no tenía estructura. A partir de aquí me puse al corriente con las semanas 4 a 8 (arriba) y reacomodé la bitácora por semanas.

---

## Semana 10 - Planificación

### Antes de la clase - Bloque 1

Ejercicio a mano: P1 = 8, P2 = 2, P3 = 4, P4 = 1, todos llegan en 0.

- **FIFO:** terminan en 8, 10, 14, 15. Espera = 0, 8, 10, 14 → promedio **8**. Retorno promedio (8 + 10 + 14 + 15) / 4 = **11.75**.
- **SJF:** orden P4, P2, P3, P1; terminan en 1, 3, 7, 15. Espera = 0, 1, 3, 7 → promedio **2.75**. Retorno promedio (1 + 3 + 7 + 15) / 4 = **6.5**.
- **Round Robin con quantum 2:**

| Tiempo | Corre | Le queda |
|:---:|:---:|:---|
| 0 - 2 | P1 | 6 |
| 2 - 4 | P2 | 0 → termina en 4 |
| 4 - 6 | P3 | 2 |
| 6 - 7 | P4 | 0 → termina en 7 |
| 7 - 9 | P1 | 4 |
| 9 - 11 | P3 | 0 → termina en 11 |
| 11 - 13 | P1 | 2 |
| 13 - 15 | P1 | 0 → termina en 15 |

Espera (retorno - duración): P1 = 15 - 8 = 7, P2 = 4 - 2 = 2, P3 = 11 - 4 = 7, P4 = 7 - 1 = 6 → promedio 22 / 4 = **5.5**. Retorno promedio (15 + 4 + 11 + 7) / 4 = **9.25**.

| Política | Espera promedio | Retorno promedio | Quién sale perjudicado |
|:---|:---:|:---:|:---|
| FIFO | 8 | 11.75 | Los cortos que llegan detrás de uno largo (efecto convoy: P2, P3 y P4 esperan a P1) |
| SJF | 2.75 | 6.5 | Los largos (P1); si siguen llegando cortos pueden no atenderse nunca |
| Round Robin (q=2) | 5.5 | 9.25 | Los largos (P1 y P3) que se parten en varios turnos, y todos pagan los cambios de contexto |

**Qué política conviene a mi farmacia**

SJF con envejecimiento. La mayoría de los pedidos del mostrador son cortos (una caja de paracetamol, un antigripal) y con FIFO un cliente que solo quiere una caja se queda formado detrás de alguien que está surtiendo una receta grande de 5 medicamentos. Consecuencia concreta: el de la caja de paracetamol espera varios minutos por algo que se cobra en segundos, se desespera y se va a la farmacia de enfrente. El envejecimiento es para que la receta grande no se quede esperando para siempre.

**Cambios de contexto de mi servidor** (100 pedidos con SJF, a los 10 s de arrancar):

```text
$ grep ctxt /proc/21707/status
voluntary_ctxt_switches:	102
nonvoluntary_ctxt_switches:	0
```

Ese archivo solo cuenta el hilo principal (el que lee la tubería), por eso sumé los de todos los hilos en `/proc/21707/task/*/status`:

```text
voluntary: 1774  nonvoluntary: 325
trabajador-1 voluntary_ctxt_switches: 58 nonvoluntary_ctxt_switches: 7
trabajador-2 voluntary_ctxt_switches: 62 nonvoluntary_ctxt_switches: 16
```

Mi servidor tiene 1774 cambios voluntarios contra 325 no voluntarios (más o menos 5.5 a 1, y en los trabajadores 120 contra 23). Los voluntarios pasan cuando el hilo suelta el CPU por su cuenta: `Thread.sleep`, `wait()` en el planificador o esperando a leer de la tubería. Los no voluntarios son cuando el kernel se lo quita porque se le acabó el quantum. Casi siempre mis hilos están dormidos esperando, así que es un servidor orientado a E/S, no a CPU. Los no voluntarios que sí hay son sobre todo de la JVM al arrancar (compilador JIT y recolector).

### Antes de la clase - Bloque 2 (planificador en Java)

Hice `src/PlanificadorPedidos.java`: una lista con `encolar()` (agrega y hace `notifyAll()`) y `siguiente()`, que si la cola está vacía hace `wait()` dentro de un `while` y si no, saca el primero (FIFO) o el de menor cantidad (SJF). A `Pedido` le agregué `horaLlegada` (`System.currentTimeMillis()` al crearlo) para medir la espera. El servidor ahora tiene 2 trabajadores fijos que sacan pedidos del planificador, la política se elige con `args[0]` (FIFO por omisión) y atender tarda 200 ms por pieza.

```bash
{
  echo "===== FIFO ====="
  java -cp src GeneradorPedidos 50 | java -cp src ServidorPedidos FIFO
  echo "===== SJF ====="
  java -cp src GeneradorPedidos 50 | java -cp src ServidorPedidos SJF
} > evidencias/planificacion.txt 2>&1
```

| | FIFO | SJF |
|:---|:---:|:---:|
| Espera promedio | 6869.96 ms | 4291.70 ms |
| Espera máxima | 13249 ms | 12247 ms |
| Pedido más perjudicado | pedido 50 (naproxeno, cantidad 4) | pedido 50 (loratadina, cantidad 5) |

- **¿Coincide con el cálculo a mano?** Sí en la tendencia: SJF bajó la espera promedio de 6870 a 4292 ms (en el ejercicio de 8 a 2.75). La magnitud es distinta porque aquí hay 2 trabajadores en lugar de un procesador, son 50 pedidos con cantidades al azar de 1 a 5 y en cada corrida el generador da pedidos diferentes.
- **¿Cuál es el pedido que más esperó con SJF y cuánto?** El 50, de 5 cajas de loratadina, esperó 12.2 s. Es el que sufre la inanición: SJF siempre prefiere a los chicos, entonces los de 5 piezas se quedan al final de la cola mientras haya pedidos más pequeños.

### Bloque extra - Prioridades con nice

Saturé la máquina (tengo 2 núcleos) con 6 copias de `EstadoR`, dos con cada prioridad, y a los 15 s:

```text
  PID  NI %CPU     TIME CMD
22043 -10 88.1 00:00:13 java EstadoR
22044 -10 87.7 00:00:13 java EstadoR
22045   0  9.6 00:00:01 java EstadoR
22046   0  9.6 00:00:01 java EstadoR
22047  19  0.4 00:00:00 java EstadoR
22048  19  0.2 00:00:00 java EstadoR
```

| Prioridad (nice) | Tiempo de CPU que obtuvo en 15 s | %CPU |
|:---:|:---:|:---:|
| -10 (alta) | 13 s | ~88 % |
| 0 (normal) | 1 s | ~9.6 % |
| 19 (baja) | casi 0 | ~0.3 % |

(`EstadoR` espera por reloj 60 s, así que no termina antes; lo que cambia es cuánto CPU le toca.)

- **¿Con la máquina descargada cambia algo el nice?** No. Una sola copia con `nice -n 19` y sin competencia sacó 99.2 %. El nice solo importa cuando hay más procesos listos que núcleos.
- **¿A qué le pondría nice alto y bajo en producción?** Al respaldo nocturno del inventario le pondría `nice -n 19`: puede tardar más pero no le debe quitar CPU al servidor. Al servidor de pedidos lo dejaría en 0 (o negativo), porque cada milisegundo que espera lo siente el cliente en el mostrador.

### Durante la clase

**La carrera de políticas (los mismos 100 pedidos para las dos):**

| Espera promedio FIFO | Espera promedio SJF | Espera máxima SJF |
|:---:|:---:|:---:|
| 16037.53 ms | 11738.91 ms | 31057 ms |

SJF mejora el promedio de todos pero al pedido 100 (5 cajas de naproxeno) le tocó esperar 31 s.

**Inanición provocada** (`java -cp src GeneradorPedidos 60 gigante | java -cp src ServidorPedidos SJF`): el pedido 999 (50 cajas de amoxicilina) esperó **10264 ms** antes de que lo empezaran a atender, mientras se despachaban todos los pedidos de 1 y 2 piezas que iban llegando.

**Envejecimiento** (`... ServidorPedidos SJF <divisor>`; tamaño efectivo = cantidad - espera/divisor):

| Constante | Espera promedio | Espera máxima | Cuándo empezó el 999 |
|:---|:---:|:---:|:---:|
| Sin envejecimiento (SJF puro) | 2112.98 ms | 10264 ms | 10264 ms |
| /1000 (1 punto por segundo) | 2317.51 ms | 10058 ms | 10058 ms |
| /100 (10 puntos por segundo) | 2122.25 ms | 7857 ms | 7857 ms |
| /10 (100 puntos por segundo) | 5112.33 ms | 8556 ms | 1426 ms |

Con /1000 casi no se nota porque el 999 necesitaría esperar 50 s para "igualarse" a los chicos. Con /10 el 999 entra casi luego luego, pero se lleva 10 s a un trabajador y a los demás les sube mucho la espera (el promedio pasa de 2.1 a 5.1 s): se parece cada vez más a FIFO. El envejecimiento es una perilla entre SJF y FIFO.

### Avance del proyecto

1. **Qué es el quantum y por qué existe.** Es el tiempo máximo que un proceso puede usar el CPU antes de que el SO se lo quite. Existe gracias a un temporizador de hardware que interrumpe al procesador y le regresa el control al kernel. Sin quantum, un proceso como `EstadoR` (ciclo infinito) se quedaría con el CPU para siempre y nadie podría quitárselo. Es lo que hace posible la planificación expropiativa.
2. **Las políticas con mis números:**

| Política | Espera promedio | Espera máxima | Quién sale perjudicado |
|:---|:---:|:---:|:---|
| FIFO | 6869.96 ms | 13249 ms | Los cortos detrás de uno largo (efecto convoy) |
| SJF | 4291.70 ms | 12247 ms | Los largos (inanición) |
| Round Robin | (no la implementé; a mano: 5.5) | | Los largos, por los cambios de contexto |

3. **Inanición:** cuando un trabajo no se atiende nunca (o casi) porque siempre pasan otros antes. La provoqué con el pedido 999 de 50 piezas en medio de una lluvia de pedidos chicos y SJF puro: esperó 10.3 s. La resolví con envejecimiento; con divisor 100 empezó a los 7.9 s y con divisor 10 a los 1.4 s, a costa de subir la espera promedio.
4. **Relación con el kernel:** mis 2 trabajadores son como los núcleos, la cola del planificador es la cola de listos y `siguiente()` es el planificador que decide quién corre. La diferencia es que el mío no es expropiativo: un pedido que empieza corre hasta terminar; el kernel sí le quita el CPU a mitad por el quantum. El `nice` es el equivalente real de mi envejecimiento: los dos mueven la prioridad para repartir el tiempo.

Para el proyecto dejé **SJF con envejecimiento** como opción (`ServidorPedidos SJF 100`); la explicación está en el README.

---

## Semana 11 - Memoria virtual y catálogo en memoria

### Antes de la clase - Bloque 1

Tamaño de página: `getconf PAGESIZE` → **4096** bytes (4 KB). Medí el servidor con 20 pedidos atendiéndose:

```text
  PID  MINFL  MAJFL CMD
22228   8754      2 java -cp src ServidorPedidos
VmSize:	 4185080 kB
VmRSS:	   56820 kB
VmData:	  196320 kB
VmStk:	     148 kB
Threads:	20
```

**1. Tabla de memoria de mi servidor**

| Medida | Valor | Qué significa en mi servidor |
|:---|:---:|:---|
| VmSize | 4185080 kB (~4 GB) | Todo el espacio de direcciones virtuales que la JVM reservó: el heap máximo, las pilas de los 20 hilos, las bibliotecas. Casi nada de eso está en RAM. |
| VmRSS | 56820 kB (~55 MB) | Lo que de verdad ocupa en RAM física en ese momento (0.6 % de la memoria). |
| Proporción | ~74 a 1 | Por cada MB real, la JVM tiene unos 74 MB "apartados" en direcciones virtuales. |
| Fallos menores (MINFL) | 8754 | Veces que tocó una página nueva y el kernel le dio un marco de RAM sin ir al disco. |
| Fallos mayores (MAJFL) | 2 | Veces que hubo que traer una página del disco. Prácticamente nada. |

**2. Por qué `VmSize` es mucho mayor que `VmRSS` y por qué no es problema**

Porque reservar direcciones no es lo mismo que usar RAM. Al arrancar, la JVM le pide al kernel un rango enorme de direcciones (para que el heap pueda crecer hasta su máximo, 1536 MB en esta máquina, más pilas y metadatos), pero el kernel solo anota esos rangos en la tabla de páginas. Los marcos de RAM se asignan hasta que el programa toca cada página de 4 KB (asignación bajo demanda), y cada vez que eso pasa cuenta como un fallo menor. Lo que no se toca no gasta RAM, así que no le quita memoria a nadie.

**3. Dónde vive cada cosa**

| Cosa | Zona | Por qué ahí |
|:---|:---|:---|
| El `HashMap` con mi catálogo | Montón (heap) | Se crea con `new` en tiempo de ejecución y lo comparten todos los hilos; vive mientras el `GestorInventario` lo referencie. |
| La variable local `cantidad` dentro de `vender` | Pila del hilo que llama | Es un `int` local; existe solo mientras corre el método y cada hilo tiene la suya. |
| La constante `NEGOCIO = "FarmaciaYa"` | Área de datos / de clases | Es `static final`: pertenece a la clase, se carga una vez y dura todo el proceso. |
| La pila del hilo que atiende el pedido 7 | Pila (una por hilo) | Cada hilo tiene su propia pila con sus llamadas y variables locales; es la parte que no se comparte. |

### Antes de la clase - Bloque 2 (catálogo en memoria)

Hice `src/Producto.java` (id, nombre, precio, existencia) y cambié `GestorInventario` a un `HashMap<String, Producto>` indexado por nombre. `cargarDesde` (synchronized) lee el archivo una sola vez, brinca líneas vacías y las que empiezan con `#`, y dice cuántos cargó y en cuánto tiempo. También tiene `precio(nombre)` y `memoria(etiqueta)`.

Comando para el catálogo grande (no lo subo al repo, está en `.gitignore`):

```bash
cp datos/catalogo.txt datos/catalogo_original.txt
for i in $(seq 1 50000); do
  echo "$i;producto$i;$((RANDOM % 500 + 10)).50;$((RANDOM % 100))"
done > datos/catalogo_grande.txt
wc -l datos/catalogo_grande.txt     # 50000
ls -lh datos/catalogo_grande.txt    # 1.4M
```

Medí con `java -cp src GestorInventario <archivo>` (lee `VmRSS` de `/proc/self/status` antes y después de cargar). Las salidas con el catálogo grande cargado están en `evidencias/memoria.txt`.

| Archivo | Productos | VmRSS antes | VmRSS después | Diferencia | Tiempo de carga |
|:---|:---:|:---:|:---:|:---:|:---:|
| `catalogo.txt` | 8 | 43616 kB | 44848 kB | +1232 kB | 2 ms |
| `catalogo_grande.txt` | 50000 | 43584 kB | 84216 kB | +40632 kB (~40 MB) | 271 ms |

- **Costo en RAM por producto:** 40632 kB / 50000 ≈ **832 bytes por producto**, contra ~29 bytes que ocupa cada línea en el archivo (1.4 MB / 50000). En RAM cuesta unas 28 veces más porque en el archivo es puro texto seguido, y en Java cada producto es un objeto `Producto` con su encabezado, dos `String` (id y nombre) cada uno con su propio arreglo de bytes, el nodo del `HashMap` (clave, valor, hash, siguiente) y el arreglo de cubetas. Además el recolector de basura aparta más páginas de las que se usan en ese momento (el heap usado subió solo 14 MB; el resto de RSS es espacio que la JVM ya tocó).
- **¿Cuántos productos podría tener en 2 GB?** Quitando los ~43 MB que ocupa la JVM sola quedan ~2005 MB. A 40632 kB por cada 50000 productos, me alcanzaría para unos **2.5 millones de productos**. Una farmacia real tiene unos cuantos miles, así que sobra.

### Bloque extra - Caché contra archivo

`java -cp src ConsultaLenta datos/catalogo_grande.txt`: 10000 consultas de precio al azar (`Random(42)`), primero leyendo el archivo en cada consulta y luego con el `HashMap`.

| Forma | Tiempo total | Por consulta | Consultas por segundo |
|:---|:---:|:---:|:---:|
| Archivo, caché del kernel caliente | 38288 ms | 3.83 ms | 261 |
| Archivo, caché vacía (`drop_caches`) | la primera consulta tardó 68.6 ms | 68.6 ms (solo la primera) | 15 |
| `HashMap` | 5.0 ms | 0.0005 ms | ~2,000,000 |

El `HashMap` fue unas **7700 veces** más rápido. Con la caché vacía solo la primera consulta es lenta (va al disco); después el kernel ya tiene el archivo en su caché y las demás van como en la fila de "caliente". Aun así, recorrer 1.4 MB de texto en cada consulta es lo que mata el tiempo.

**Propuesta para actualizar la caché si cambia `catalogo.txt`:** recargar al detectar que cambió la fecha de modificación del archivo (revisar `Files.getLastModifiedTime` cada minuto). Es barato (un `stat` por minuto) y los precios nuevos se ven pronto. Para no perder las existencias que ya se vendieron, la recarga solo actualizaría precios y productos nuevos, y se haría bajo el mismo candado del inventario para que nadie vea el catálogo a medias.

### Durante la clase

**Experimento con `-Xmx`** (cargando los 50000 productos):

| `-Xmx` | ¿Carga? | Tiempo de carga | Error |
|:---:|:---:|:---:|:---|
| 512m | Sí | 188 ms | |
| 128m | Sí | 232 ms | |
| 64m | Sí | 245 ms | |
| 32m | Sí | 298 ms | |
| 24m | Sí | 320 ms | |
| 20m | Sí | 490 ms | |
| 18m | No | | `OutOfMemoryError: Java heap space` |
| 8m | No | | `OutOfMemoryError: Java heap space` |

Antes de fallar el tiempo casi se triplica (188 → 490 ms): con el heap casi lleno el recolector de basura trabaja sin parar.

**Pregunta para la semana 12:** con `-Xmx64m` el servidor muere con un `OutOfMemoryError` que escribe Java (la JVM se quedó sin heap); en un contenedor con `--memory=64m` el mensaje es `Killed` y lo pone el shell, porque lo mató el kernel (lo vi en la semana 3).

### Avance del proyecto

- El servidor carga el catálogo una sola vez al arrancar en el `HashMap` y dice cuántos productos cargó y en cuánto tiempo. Para uso diario regresé a `catalogo.txt` (8 medicamentos).
- Instrumenté el servidor: imprime el heap usado al arrancar, con el catálogo cargado y al apagar:

```text
[16:14:51.347] [MEM] al arrancar: 3 MB de heap usados (max 1536 MB)
[16:14:51.369] [MEM] con el catalogo cargado: 3 MB de heap usados (max 1536 MB)
[16:14:57.440] [MEM] al apagar: 5 MB de heap usados (max 1536 MB)
```

- **Memoria virtual:** cada proceso cree que tiene todo un espacio de direcciones para él solo; el kernel traduce esas direcciones a marcos de RAM reales con la tabla de páginas, en bloques de 4 KB.
- **Fallo de página:** cuando el proceso toca una página que no está en RAM. Es *menor* si el kernel solo tiene que asignarle un marco (rápido, microsegundos) y *mayor* si hay que traerla del disco (lento, milisegundos). Mi servidor tuvo 8754 menores y 2 mayores.
- **Por qué difieren `VmSize` y `VmRSS` en mi servidor:** 4 GB reservados contra ~55 MB usados, por la asignación bajo demanda.
- **Costo y beneficio del catálogo en memoria:** cuesta ~832 bytes por producto (40 MB para 50000), y a cambio cada consulta pasa de 3.8 ms a menos de un microsegundo.

---

## Semana 12 - Fugas, OOM killer y contrapresión

### Antes de la clase - Bloque 1

**1. Las dos muertes**

| | `OutOfMemoryError` (JVM) | OOM killer (kernel) |
|:---|:---|:---|
| Quién mata al proceso | La propia JVM | El kernel de Linux |
| Qué se acabó | El heap de Java (`-Xmx`) | La RAM de la máquina o el límite del cgroup/contenedor |
| Qué se ve | `java.lang.OutOfMemoryError: Java heap space` con su stack trace | Solo `Killed` en la terminal; en el log de Java no queda nada |
| Código de salida (`echo $?`) | 1 | 137 (128 + 9, o sea SIGKILL) |
| ¿Corre el shutdown hook? | Normalmente sí | No, es un SIGKILL |

Cómo las distingo: primero `echo $?` (1 = Java, 137 = SIGKILL); luego busco `OutOfMemoryError` en el log del servidor; y si el proceso desapareció sin dejar nada, reviso el kernel:

```bash
dmesg | grep -i -E "killed process|out of memory"
```

En la semana 3 me salió justo eso: `Memory cgroup out of memory: Killed process 3516 (java)`.

**Puntaje del OOM killer de mi servidor:**

```text
$ cat /proc/22813/oom_score
670
$ cat /proc/22813/oom_score_adj
0
```

Mientras más alto el `oom_score`, más candidato es a que el kernel lo mate. Con `oom_score_adj` se ajusta: subirlo a 500 me dejó hacerlo y el puntaje pasó a **1003**. Bajarlo (`echo -500 | sudo tee /proc/PID/oom_score_adj`) necesita privilegios (`CAP_SYS_RESOURCE`); en mi prueba me salió `Permission denied`, así que solo pude comprobar el efecto subiéndolo. La idea en producción es bajarle el puntaje al servidor para que, si falta memoria, el kernel mate primero a otra cosa.

**2. Análisis de riesgo de mi servidor** (como estaba en la semana 11)

| Estructura | ¿Crece sin límite? | Qué pasaría en 6 meses |
|:---|:---:|:---|
| La cola del planificador (`List<Pedido>` en `PlanificadorPedidos`) | Sí | Si llegan más pedidos de los que los 2 trabajadores despachan (una hora pico, una sucursal que manda de golpe), la lista crece hasta llenar el heap y truena con `OutOfMemoryError`. |
| El catálogo (`HashMap<String, Producto>`) | No | Se carga una vez con los medicamentos y no crece; solo cambian las existencias. |
| Los mapas `inicial` y `vendidas` del inventario | No | Tienen una entrada por producto, igual que el catálogo. |
| La lista de trabajadores | No | Son 2 hilos fijos. |
| (Semana 8) la lista `hilos` de un hilo por pedido | Sí | Guardaba cada hilo creado para el `join` y nunca se limpiaba: una fuga clásica. Ya no existe en la versión con trabajadores fijos. |

**3. Estrategia cuando la cola se llene: `RECHAZAR`**

En la farmacia prefiero decirle al cliente de inmediato "en este momento hay mucha demanda, intente en un momento" a dejarlo esperando sin saber.

- `BLOQUEAR` detendría al que lee los pedidos: el mostrador se congela y no puede ni cobrar otra cosa.
- `DESCARTAR_VIEJO` es lo peor para un cliente: el que llegó primero y ya estaba esperando desaparece de la cola sin que nadie le avise.
- `RECHAZAR` le da una respuesta honesta al momento y protege al servidor para los que ya están en la cola.

### Antes de la clase - Bloque 2 (buffer acotado)

Hice `src/BufferPedidos.java`: una `ArrayDeque` con `capacidad` y una política (`BLOQUEAR`, `RECHAZAR`, `DESCARTAR_VIEJO`). `ofrecer()` aplica la política si está llena y hace `notifyAll()` al meter; `tomar()` hace `wait()` si está vacía y `notifyAll()` al sacar para despertar al productor (sin ese segundo `notifyAll` un productor bloqueado se quedaría dormido para siempre). Para que los trabajadores puedan usar cualquiera de las dos colas hice la interfaz `ColaPedidos`, que implementan `BufferPedidos` y `PlanificadorPedidos`.

En el servidor cambié la lista sin límite por el buffer (por omisión `RECHAZAR`, 2 trabajadores, capacidad 50; se cambia con `ServidorPedidos <politica> <trabajadores> <capacidad>`). Si `ofrecer` devuelve false se registra `RECHAZADO por saturacion` y se marca el pedido; el resumen del apagado imprime `buffer.resumen()`.

```bash
for pol in BLOQUEAR RECHAZAR DESCARTAR_VIEJO; do
  echo "===== $pol ====="
  java -cp src GeneradorPedidos 2000 | java -Dunidad=20 -cp src ServidorPedidos $pol 2
done > evidencias/buffer.txt 2>&1
# y la version sin limite
java -cp src GeneradorPedidos 2000 | java -Xmx64m -Dunidad=20 -cp src ServidorPedidos SIN_LIMITE 2
```

(Con `-Dunidad=20` cada pieza tarda 20 ms en lugar de 200, para que 2000 pedidos terminen en un minuto.)

| Política | Aceptados | Rechazados | Descartados | Ocupación máxima | Tiempo total |
|:---|:---:|:---:|:---:|:---:|:---:|
| `BLOQUEAR` | 2000 | 0 | 0 | 50 (100 %) | 60470 ms |
| `RECHAZAR` | 54 | 1946 | 0 | 50 (100 %) | 1975 ms |
| `DESCARTAR_VIEJO` | 2000 | 0 | 1946 | 50 (100 %) | 1852 ms |
| Sin límite (2000 pedidos) | 2000 | 0 | 0 | 1998 | 61007 ms |
| Sin límite (2,000,000 pedidos, `-Xmx64m`) | 624402 | 0 | 0 | 624315 | truena a los ~29 s |

Con 2000 pedidos la versión sin límite no alcanzó a tronar (los 2000 pedidos caben en 64 MB), así que la volví a correr con 2,000,000: la cola llegó a 624,315 pedidos esperando y la JVM murió con `java.lang.OutOfMemoryError: Java heap space`. Esa es la fuga: nadie saca pedidos tan rápido como entran y la lista nunca deja de crecer.

- **¿Por qué `BLOQUEAR` tarda más y a quién le pasa el problema?** Porque atiende los 2000 pedidos completos, sin tirar ninguno, al ritmo de los trabajadores (60 s). El problema se lo pasa al productor: el generador (el mostrador) se queda bloqueado en `wait()` cada vez que la cola llega a 50 y no puede seguir mandando. Es contrapresión: el que va rápido tiene que ir al paso del lento.
- **¿Qué le diría al cliente rechazado y qué pasa con el descartado?** Al rechazado: "En este momento tenemos mucha demanda y no pudimos tomar su pedido; por favor intente de nuevo en unos minutos". Al menos sabe que no se registró. El descartado nunca se entera: su pedido ya estaba aceptado, se borra de la cola para meter uno nuevo y él se queda esperando un medicamento que nadie va a surtir.
- **¿Qué capacidad le pondría en producción?** **50** con `RECHAZAR`. En todas las pruebas la ocupación llegó al 100 % sin importar el tamaño (ver la tabla de abajo): una cola más grande no hace que los trabajadores vayan más rápido, solo hace más larga la espera de los que están adentro. Con el tiempo real (200 ms por pieza, ~3 piezas por pedido, 2 trabajadores) el servidor despacha unos 3 pedidos por segundo, así que 50 en espera son como 15 s de fila. Eso alcanza para aguantar un pico corto (llegan varias recetas juntas) y si se llena es mejor avisar.

### Durante la clase

**Dimensionar el buffer** (`ServidorPedidos RECHAZAR 2 <capacidad>`, 2000 pedidos, `-Dunidad=20`):

| Capacidad | Rechazados | Ocupación máxima | VmRSS máximo | Tiempo |
|:---:|:---:|:---:|:---:|:---:|
| 10 | 1984 | 10 (100 %) | 64324 kB | 574 ms |
| 50 | 1945 | 50 (100 %) | 55580 kB | 1970 ms |
| 200 | 1796 | 200 (100 %) | 57700 kB | 6567 ms |
| 1000 | 996 | 1000 (100 %) | 60876 kB | 30592 ms |
| 5000 | 0 | 1998 (39 %) | 62336 kB | 61123 ms |

Con más capacidad se rechaza menos pero se tarda mucho más: la cola absorbe picos, no arregla que la capacidad de atención sea insuficiente. La memoria casi no cambia aquí porque un `Pedido` es chiquito; el problema real es el tiempo de espera.

**El OOM killer escogiendo víctima:** lancé un `Tragon -Xmx1g` y un `Tragon -Xmx64m`. Al segundo los dos tenían `oom_score` 671 (los dos con ~65 MB); a los 8 s el goloso ya iba en 683 con 205 MB, y el chico ya había muerto solo por su `OutOfMemoryError` antes de que el kernel tuviera que escoger. El puntaje sube con la memoria que ocupa cada proceso, así que el kernel mataría al que más memoria tiene (a menos que le bajes el `oom_score_adj`).

**Shutdown hook que no corre:** si el OOM killer mata a mi servidor es un SIGKILL, así que se pierde todo lo que estaba en la cola y en proceso, igual que en la semana 8 con `kill -9` (ahí fueron 20 de 20 pedidos). Con la cola de 50, en el peor caso serían 50 pedidos en espera más 2 atendiéndose.

### Avance del proyecto

- El servidor quedó con el buffer acotado (`RECHAZAR`, capacidad 50, 2 trabajadores) y la línea del buffer en el resumen del apagado. El rechazo es visible: el pedido queda con estado `RECHAZADO` y se registra el motivo.
- Quité la estructura sin límite (la cola del planificador ya no se usa por omisión; sigue disponible con `FIFO`/`SJF` para las pruebas de la semana 10).
- **Qué es una fuga en Java:** memoria que sigue referenciada aunque ya no sirva. El recolector solo libera lo que nadie apunta, entonces una lista que solo crece (como la cola sin límite o la lista de hilos de la semana 8) nunca se libera.
- **Las dos muertes y sus comandos:** `OutOfMemoryError` (la JVM, código 1, queda en el log) contra OOM killer (el kernel, código 137, `Killed`, se ve en `dmesg`).
- **Política elegida:** `RECHAZAR`, porque a un cliente de farmacia hay que decirle la verdad al momento.
- **Capacidad final:** 50 (tabla de dimensionamiento arriba).

---

## Semana 13 - Entrada/salida y llamadas al sistema

### Antes de la clase - Bloque 1

**1. El log vacío de la semana 2**

Hay dos niveles de buffer entre mi `println` y el disco:

- **Buffer de la aplicación:** vive en la memoria de mi proceso (por ejemplo un `BufferedWriter` de 8 KB). Mientras los datos están ahí, el kernel ni sabe que existen, así que ningún otro proceso (`cat`, `tail`, `git add`) los puede ver. Se vacía con `flush()`, `close()` o cuando se llena.
- **Caché del kernel:** cuando el programa hace la llamada al sistema `write`, los datos pasan a la caché de páginas del kernel. Desde ese momento cualquier proceso que lea el archivo ya los ve, aunque todavía no estén físicamente en el disco (eso pasa después, o con `fsync`).

Entonces si un archivo se ve vacío mientras el programa corre, las líneas están en el primer nivel, el buffer de la aplicación: todavía no se ha hecho el `write`. En la semana 2 mi `evidencias/servidor.txt` se subió con 0 bytes (commit `d525fe1`); el kernel no esconde nada que ya recibió, así que cuando hice el `git add` esas líneas todavía no habían salido de mi proceso.

Algo que me sorprendió al revisar con `strace`: en Java, `System.out.println` hace el `write` en cada línea aunque la salida vaya a un archivo (37 líneas de log = 37 `write(1, ...)`), porque `System.out` tiene autoflush. Donde sí lo pude reproducir fue con mi propio `BufferedWriter` del log de pedidos (bloque 2): corriendo con `-Dflushlog=false`, a mitad de la corrida `datos/pedidos.log` tenía **0 bytes** aunque ya había 9 recibos escritos, y al apagar (que hace `close()`) aparecieron las 10 líneas de golpe.

**2. Descriptores de archivo de mi servidor**

`ulimit -n` → 20000 descriptores como máximo por proceso.

```text
$ java -cp src ServidorPedidos < <(sleep 6) > /tmp/srv13.log 2>&1 &
$ ls -l /proc/26534/fd
lr-x------ 1 root root 64 Dec  9 16:25 0 -> pipe:[15069]
l-wx------ 1 root root 64 Dec  9 16:25 1 -> /tmp/srv13.log
l-wx------ 1 root root 64 Dec  9 16:25 2 -> /tmp/srv13.log
lr-x------ 1 root root 64 Dec  9 16:25 3 -> /usr/lib/jvm/java-21-openjdk-amd64/lib/modules
l-wx------ 1 root root 64 Dec  9 16:25 4 -> /home/jafed/so-proyecto/datos/pedidos.log
lr-x------ 1 root root 64 Dec  9 16:25 63 -> pipe:[15069]
```

- **0** (`stdin`): la tubería que viene del `<(sleep 6)`.
- **1** (`stdout`): redirigida a `/tmp/srv13.log` (permiso `w`).
- **2** (`stderr`): el mismo archivo, porque `2>&1` significa "haz que el 2 apunte a donde ya apunta el 1".
- **3:** el archivo `modules` de la JVM, abierto de solo lectura para cargar las clases del JDK.
- **4:** mi `datos/pedidos.log`, que el `GestorArchivos` abre al arrancar en modo append y deja abierto toda la vida del servidor.
- **63:** es la misma tubería del 0 (`pipe:[15069]`); la abrió bash para el `<( )` y el proceso la heredó.

Los recibos no aparecen porque cada uno se abre, se escribe y se cierra en el momento.

**3. Decisión de buffering por tipo de dato**

| Qué escribe mi servidor | ¿Se puede perder si se apaga la máquina? | ¿Buffer o flush? |
|:---|:---|:---|
| El log de actividad (`System.out`) | Sí. Si se pierden las últimas líneas de traza no pasa nada con el negocio. | Buffer está bien (en Java de todos modos sale por línea). |
| El recibo de una venta | No. El cliente se lleva su comprobante y yo necesito poder aclarar cobros. | Se escribe completo y se cierra en el momento (`Files.writeString`). |
| El descuento del inventario / registro de lo vendido | No. Si se pierde, las existencias del día no cuadran. | Flush inmediato: `pedidos.log` hace `flush()` en cada línea. |

### Antes de la clase - Bloque 2 (recibos con strace)

Hice `src/GestorArchivos.java`:

- El constructor crea `datos/recibos/` con `Files.createDirectories` y abre `datos/pedidos.log` en modo append con un `BufferedWriter` que se queda abierto.
- `escribirRecibo(Pedido, precio)` escribe `datos/recibos/recibo-<id>.txt` con encabezado de la farmacia, fecha y hora, producto, cantidad, precio unitario y total.
- `registrarPedido(Pedido, atendido)` escribe `fecha;id;producto;cantidad;ATENDIDO|RECHAZADO`.
- `cerrar()` hace `flush()` y `close()`; lo llamo desde el shutdown hook después de vaciar la cola.

En el servidor: se crea al arrancar, cada venta confirmada escribe su recibo, todos los pedidos (incluso los rechazados por saturación) van al log, y respeté el orden de candados de la semana 7: `vender()` suelta el candado del inventario antes de que se pida el de `GestorArchivos`, nunca se tienen los dos.

Ejemplo de `datos/recibos/recibo-2.txt`:

```text
========================================
              FarmaciaYa
     Recibo de venta - folio 2
========================================
Fecha:       2026-12-09 16:27:35
Producto:    salbutamol
Cantidad:    4
P. unitario: $96.00
Total:       $384.00
----------------------------------------
Gracias por su compra. Conserve su ticket.
```

```bash
cd src && strace -f -e trace=openat,read,write,close java Vacio 2>&1 | wc -l    # 247 lineas sin hacer nada
cd ..
strace -f -e trace=openat,write,close -o evidencias/strace.txt \
  java -cp src ServidorPedidos < <(java -cp src GeneradorPedidos 5)
wc -l evidencias/strace.txt                  # 278
grep -c "recibo-" evidencias/strace.txt      # 5
grep "write(1," evidencias/strace.txt | wc -l   # 38
```

(En `evidencias/strace.txt` dejé la parte desde que el servidor abre el catálogo; lo de antes es la JVM arrancando. `Vacio.java` es un `main` vacío y aun así hace 247 llamadas solo para que arranque la JVM.)

**Las tres líneas de un recibo:**

```text
27166 openat(AT_FDCWD, "datos/recibos/recibo-1.txt", O_WRONLY|O_CREAT|O_TRUNC, 0666) = 5
27166 write(5, "================================"..., 335) = 335
27166 close(5)                          = 0
```

- `27166` es el hilo (trabajador) que hizo la llamada; con `-f` strace sigue a todos los hilos.
- `openat(...) = 5`: abre el archivo para escritura, creándolo si no existe (`O_CREAT`) y vaciándolo si ya existía (`O_TRUNC`), con permisos `0666` (menos la umask). El kernel le da el descriptor **5** (el 0-4 ya estaban ocupados).
- `write(5, ..., 335) = 335`: manda los 335 bytes del recibo al descriptor 5 en una sola llamada, y el kernel confirma que aceptó los 335.
- `close(5) = 0`: suelta el descriptor; el 0 significa que todo salió bien.

**Cuántos `write` para 5 pedidos:** 58 en total. 38 fueron al descriptor 1 (las líneas de mi log en pantalla), 5 a los recibos (uno por recibo), 5 al `pedidos.log` (uno por pedido, por el `flush`), 2 más al descriptor 4 que hizo la JVM al arrancar antes de que yo lo usara y 8 de un byte `\0` al descriptor 6, que es una tubería interna de la JVM (no la abrí yo). O sea: la salida a pantalla es la que más llamadas hace, mucho más que los recibos.

**El `flush` del log:** decidí hacer `flush()` en cada línea de `pedidos.log`. Cuesta una llamada `write` por pedido, pero si se cae el servidor o se va la luz no pierdo el registro de lo que ya se vendió, y además se puede seguir con `tail -f datos/pedidos.log`. El riesgo de no hacerlo es perder hasta 8 KB (como 180 pedidos) que se quedan en el buffer de Java, como se vio con `-Dflushlog=false`. El riesgo que queda con mi decisión es más chico: el dato llega a la caché del kernel pero no hago `fsync`, así que un apagón justo en ese instante todavía podría perder la última línea.

**Una llamada `futex`** (corrí aparte con `strace -f -e trace=futex`, salieron 4214):

```text
26957 futex(0x7f64e4263df8, FUTEX_WAIT_BITSET_PRIVATE|FUTEX_CLOCK_REALTIME, 0, NULL, FUTEX_BITSET_MATCH_ANY <unfinished ...>
26955 futex(0x7f64eba7a7bc, FUTEX_WAKE_PRIVATE, 2147483647) = 0
```

`futex` es la llamada que usan por debajo `synchronized`, `wait()` y `notifyAll()` (semana 6): `FUTEX_WAIT` es un hilo que se duerme esperando un candado o un `wait()` (por ejemplo un trabajador con la cola vacía), y `FUTEX_WAKE` es otro hilo despertándolo (el `notifyAll()` cuando entra un pedido). Solo se va al kernel cuando de verdad hay que dormir o despertar a alguien; si el candado está libre se resuelve sin llamada al sistema.

### Bloque extra - Contar llamadas

`strace -f -c -e trace=write` con 2000 pedidos (`-Dunidad=1`, `BLOQUEAR 2 50`, mismo archivo de pedidos para las dos):

| | A: flush en cada línea | B: buffer de 8 KB sin flush |
|:---|:---:|:---:|
| Llamadas `write` (todo el proceso) | 6070 | 4082 |
| Tiempo dentro de `write` | 66.9 ms | 43.8 ms |
| Tiempo total | 4328 ms | 4191 ms |
| Bytes por `write` en el log | ~47 (una línea) | ~8 KB (94890 bytes en ~12 llamadas) |

La diferencia son casi exactamente las 2000 líneas del log (6070 - 4082 = 1988). La llamada al sistema es cara por la cantidad, no por el tamaño: escribir 8 KB cuesta casi lo mismo que escribir 47 bytes. Aun así, en mi servidor el costo total es chico (23 ms en 2000 pedidos), por eso me quedé con el flush en cada línea. No hice la medición de `fsync`; para los recibos no lo pondría (con que estén en la caché del kernel me basta para un ticket), pero si fuera el corte de caja del día sí.

### Avance del proyecto

- El servidor escribe un recibo por cada venta confirmada en `datos/recibos/` y registra todos los pedidos en `datos/pedidos.log`. En el repo dejé solo `recibo-1`, `2` y `3` de ejemplo (el resto está en `.gitignore`).
- Todos los recursos se cierran: cada recibo se abre y se cierra en el momento y el log se cierra en el shutdown hook. Lo comprobé con carga: con 300 pedidos el servidor tuvo **6 descriptores** abiertos a los 1, 3 y 5 segundos, no crece.
- El log de pedidos funciona con `tail -f` porque hace `flush()` en cada línea (de las tres formas, escogí arreglarlo en el código porque no depende de cómo lo arranque).
- **Qué es una syscall:** mi programa no puede tocar el disco directamente. Pone los argumentos en registros, ejecuta una instrucción especial (trap) que cambia el CPU a modo kernel, el kernel revisa permisos y hace la operación con el hardware, deja el resultado (por ejemplo los bytes escritos o un descriptor) y regresa a modo usuario. Ese cambio de modo es lo caro.
- **Descriptores 0, 1, 2 y `2>&1`:** 0 es la entrada, 1 la salida y 2 los errores; `2>&1` hace que el 2 apunte al mismo lugar que el 1 (por eso en `/proc/PID/fd` los dos van a `/tmp/srv13.log`).
- **Conteo de un recibo:** 3 llamadas (`openat`, `write`, `close`).

---

