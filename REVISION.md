# Retroalimentacion

Esto lo llena tu asesor despues de cada revision de avances (semanas 9, 14 y
17). Lo ves haciendo un `git pull` normal de tu repositorio. No lo edites:
crece con una seccion nueva en cada revision, las anteriores no se borran.

Los niveles son los de la rubrica de `evaluacion/practicas`: **Excelente**,
**Bueno**, **Suficiente**, **Insuficiente**.

---

### Nota rapida (2026-09-07)
Bloques de la semana 1 entregados con el formato correcto y sin nada que corregir. Vas bien, sigue asi.

### Nota rapida semana 2 (2026-09-07)
Tu explicacion del estado `Sl` y del `%cpu` de tu servidor en la bitacora esta mejor que el promedio del grupo: no solo dices el numero, explicas por que ese numero es el correcto para un servidor que "no hace nada" (recolector de basura, puerto de escucha, etc). Sigue asi.

### Nota rapida semana 3 (2026-09-07)
Esta semana solo veo un commit ("s03 proyecto: evidencia de la sesion de aula") y el archivo que agrega, `evidencias/sesion-aula.txt`, esta vacio (0 bytes). No hay bloque 1 ni bloque 2, ni codigo ni texto en la bitacora sobre contenedores o proceso hijo. Es un cambio fuerte respecto a las dos semanas anteriores, donde tu trabajo estuvo por encima del promedio del grupo. Si tuviste un problema esta semana, cuentamelo (aunque sea como atoron: que intentaste y donde te quedaste) para que quede registrado y no se pierda el avance.

### Nota rapida semana 4 (2026-09-21)
No veo commits de la semana 4 (`s04 bloque 1`/`s04 bloque 2`), ni nada nuevo en tu repositorio desde la semana 3. Si tuviste un problema, cuentamelo para que quede en la bitacora.

### Nota rapida semana 5 (2026-09-21)
No veo commits de la semana 5 (`s05 bloque 1`/`s05 bloque 2`), y tampoco de la semana 4: tu ultimo trabajo en el repositorio es de la semana 3. Si tuviste un problema, cuentamelo para que quede en la bitacora y vemos como ponerte al corriente.

### Nota rápida (2026-10-06)
No veo commits de la semana 06 (`s06 bloque 1`/`s06 bloque 2`). Si tuviste un problema, cuéntamelo para que quede en la bitácora.

## Revision 1 (semana 9)

| Instrumento | Peso | Nivel |
|---|---|---|
| Evidencias | 50% | Insuficiente |
| BITACORA.md | 30% | Insuficiente |
| Preguntas | 20% | Suficiente |

### Evidencias

El repositorio se detuvo prácticamente en la semana 3: el último commit de
contenido es del 2026-09-02 ("s03 proyecto: evidencia de la sesión de
aula"). No existe `datos/catalogo.txt`, ni `evidencias/hilos.txt`, ni
`carrera.txt`, ni `carrera_resuelta.txt`, ni `deadlock.txt`, ni
`senales.txt`. No hay evidencia de hilos, condición de carrera ni
interbloqueo: faltan los puntos 4, 5, 6, 7 y 8 de la lista completos.

### BITACORA.md

Prácticamente no existe: 35 líneas sin estructura de semanas ni
subsecciones. No permite verificar qué se entendió de las unidades 1 y 2.

### Preguntas

Falló la pregunta fácil sobre cambio de contexto (la confundió con cambiar
de sistema de archivos entre Windows y Linux en WSL2), pero en la pregunta
sobre por qué su servidor usa hilos y no procesos contestó con buena idea,
aunque le faltó precisión (Bueno).

### Para la siguiente revisión

Esto necesita una conversación directa, no solo una lista de pendientes: el
proyecto está detenido desde la semana 3. Si hay algo que impidió seguir
(técnico, de tiempo, personal), es el momento de decirlo. Si va a continuar,
tiene que ponerse al corriente con las semanas 4 a 8 completas antes de la
revisión 2.

## Revision 2 (semana 14)

| Instrumento | Peso | Nivel |
|---|---|---|
| Evidencias | 50% | Excelente |
| BITACORA.md | 30% | Excelente |
| Preguntas | 20% | Suficiente |

### Evidencias

Todo lo de las semanas 3 a 13 se subió el día de la revisión, durante la sesión. Aun así
se tomó en cuenta. El contenido es completo: las cuatro semanas, y el servidor corre con
SJF con envejecimiento, buffer acotado, recibos, `pedidos.log` y un cierre que verifica
que el inventario cuadre producto por producto. Las mediciones son de tu máquina y de ese
día.

### BITACORA.md

Semanas 10 a 13 bien escritas, con tablas llenas (la comparación de `write` con y sin
buffer es de las mejores del grupo).

### Preguntas

- S11-03 (qué es un fallo de página): **incorrecta**. Es tocar una página que no está en
  RAM: el menor se resuelve sin disco, el mayor tiene que leer de disco. No es un sector
  dañado.
- S13-06 (por qué tu log salía vacío en la semana 2): correcta.

### Autoevaluacion entre pares

No hay archivo `<codigo>.csv` de autoevaluación en tu `so-proyecto`, así que pierdes ese
10% del integrador en esta revisión.
