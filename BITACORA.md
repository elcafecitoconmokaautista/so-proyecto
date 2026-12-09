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

