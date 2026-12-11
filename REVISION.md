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

### Calificacion final

| Rubro | Peso | Calificación |
|---|---|---|
| **Prácticas** | **35%** | **68.24** |
| Revisión 1 (semana 9) | 33% | 12.00 |
| Revisión 1: evidencias | 50% | 0.00 (Insuficiente) |
| Revisión 1: bitácora | 30% | 0.00 (Insuficiente) |
| Revisión 1: preguntas | 20% | 60.00 (Suficiente) |
| Revisión 2 (semana 14) | 34% | 92.00 |
| Revisión 2: evidencias | 50% | 100.00 (Excelente) |
| Revisión 2: bitácora | 30% | 100.00 (Excelente) |
| Revisión 2: preguntas | 20% | 60.00 (Suficiente) |
| Revisión 3 (semana 17) | 33% | 100.00 |
| **Proyecto integrador** | **50%** | **81.23** |
| Revisión 1 (semana 9) | 33% | 12.00 |
| Revisión 1: evidencias del equipo | 45% | 0.00 (Insuficiente) |
| Revisión 1: bitácora del equipo | 25% | 0.00 (Insuficiente) |
| Revisión 1: tus preguntas | 20% | 60.00 (Suficiente) |
| Revisión 1: autoevaluación de tus compañeros | 10% | 0.00 (no subiste tu archivo) |
| Revisión 2 (semana 14) | 34% | 63.00 |
| Revisión 2: evidencias del equipo | 45% | 80.00 (Bueno) |
| Revisión 2: bitácora del equipo | 25% | 60.00 (Suficiente) |
| Revisión 2: tus preguntas | 20% | 60.00 (Suficiente) |
| Revisión 2: autoevaluación de tus compañeros | 10% | 0.00 (no subiste tu archivo) |
| Revisión 3 (semana 17) | 33% | 100.00 |
| Asistencia | 10% | 100.00 |
| Actividades integradoras | 5% | 100.00 |
| **Final** | | **79.50** |

```
Prácticas  = 0.33 * Revisión 1 + 0.34 * Revisión 2 + 0.33 * Revisión 3
           = 0.33 * 12.00 + 0.34 * 92.00 + 0.33 * 100.00 = 68.24

Integrador = la mayor de estas dos:
  con las 3 revisiones: 0.33 * 12.00 + 0.34 * 63.00 + 0.33 * 100.00 = 58.38
  sin la revisión 1:    (0.34 * 63.00 + 0.33 * 100.00) / 0.67 = 81.23
           = 81.23

Final = 0.35 * Prácticas + 0.50 * Proyecto integrador
      + 0.10 * Asistencia + 0.05 * Actividades integradoras

Final = 0.35 * 68.24 + 0.50 * 81.23 + 0.10 * 100.00 + 0.05 * 100.00
      = 79.50
```

En el integrador, las preguntas que cuentan son las tuyas (las mismas de tus prácticas), no las de tus compañeros. Y se toma la mejor de las dos opciones: con la revisión 1 o sin ella.
