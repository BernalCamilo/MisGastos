# Mis Gastos

App Android para administrar el dinero del mes. Registra los pagos automáticamente leyendo las
notificaciones de pago (Google Wallet, bancos, SMS y correos), compara con los extractos del
banco y muestra cuánto te queda del mes, con bolsillos, categorías y límites.

En Play Store se publicará como **Bolsillo: control de gastos**.

## Funciones

- **Diseño "Billetes"**: fondo casi negro, tarjetas sólidas y los colores de los billetes
  colombianos (verde del de $100.000 para la marca; rojo, naranja, azul, morado y ocre para las
  categorías). Letra Manrope. Cada categoría tiene su ícono (comida, bus, carrito, café…),
  que se elige por el nombre, también en las categorías que crees.
- **Logo**: un billete saliendo del bolsillo trasero de un jean, sobre fondo crema. Con ícono
  temático para Android 13 o superior.
- **Resumen del mes**: arriba, el billete "Te quedan $X" con cuánto puedes gastar por día
  (verde si vas bien, rojo si te pasaste); luego bolsillos, lo que te deben, límites del mes,
  "En qué se te fue" (barra por categoría), dinero acumulado y mes anterior. Se puede navegar
  a cualquier mes.
- **Límite por categoría** (Ajustes → Categorías): aviso al llegar al 80 % y al 100 % del
  límite del mes, y panel "Límites del mes" en el Resumen, con colores verde, ámbar y rojo.
- **Nuevo gasto** en una hoja desde abajo: el valor es el campo principal; luego comercio,
  categoría, bolsillo (con lo que le queda), medio de pago, préstamos, nota, "Recordar
  categoría" para el comercio y un resumen "Así queda". Al crear se guarda con la fecha de hoy;
  la fecha se cambia al editar. La hoja se cierra si se baja más del 25 % o con un
  deslizamiento rápido y decidido; si no, vuelve a subir. Si hay cambios sin guardar,
  pregunta "¿Descartar cambios?" en vez de cerrarse.
- **Bolsillos**: el principal es el presupuesto del mes. Un ajuste define si los demás
  (ej. Almuerzos) van aparte, con su propio presupuesto y sobrante que se pierde, o si se
  descuentan del presupuesto del mes.
- **Préstamos**: desde un gasto se presta todo, en partes iguales (eligiendo cuántas partes
  pagas tú) o con montos a mano. Solo cuenta como gasto tu parte. Las personas se eligen de
  una lista (sin duplicados: "julian" = "Julián") y se pueden unir. La pestaña "Me deben"
  agrupa por persona, permite marcar "Pagó" y guarda un historial.
- **Gastos**: búsqueda y filtros por categoría, bolsillo, medio de pago y origen. El resumen
  muestra lo filtrado (tu parte), lo prestado y el total.
- **Subir extracto** (botón en Gastos): se elige el PDF del extracto de la tarjeta de crédito y
  la app detecta el banco. Por ahora lee **Nu**, **Banco de Occidente (Credencial)** y
  **RappiCard**.
  - Si el PDF tiene contraseña (los bancos usan la cédula), la app la pide. Se puede recordar
    en el teléfono, cifrada con el almacén de claves de Android, y olvidar desde Ajustes →
    Extractos bancarios. La cédula no se incluye en la copia de seguridad de Android.
  - Compara las compras del extracto con los gastos de esa tarjeta en el periodo (mismo valor
    y hasta 3 días de diferencia). Nu se compara por banco, porque su extracto no dice con cuál
    tarjeta se hizo cada compra.
  - Si todo coincide, no cambia nada. Si hay diferencias, muestra una ventana para confirmar:
    gastos que faltan en la app, valores distintos, cargos del banco (van a "Cargos
    bancarios") y gastos sin medio de pago. Los gastos que están en la app pero no en el
    extracto solo se informan: la app nunca borra nada por su cuenta.
  - Recuerda qué extractos ya subiste y avisa si subes el mismo otra vez.
- **Analizar con IA** (al final del Resumen): arma un resumen financiero del periodo elegido
  (este mes, últimos 3 o 6) con tablas por bolsillo, categoría, comercio y medio de pago, y lo
  comparte o copia para pegarlo en Claude, ChatGPT u otra IA que haga de asesor. No incluye el
  texto de las notificaciones, números de tarjeta, notas ni nombres de las personas.
- **Medios de pago**: se detectan del nombre de la tarjeta en la notificación
  (ej. "COP4,300.00 con Rappi" → Rappi). Si no trae nombre ("tarjeta terminada en 1178"),
  se usa la app que notificó (ej. Nu).
- **Captura automática** con `NotificationListenerService`:
  - Fuentes por defecto: Google/Samsung Wallet, Nu, Nequi, Bancolombia y la app de Rappi
    (RappiCard). En Ajustes → Apps monitoreadas → **Agregar** se suman Mensajes (SMS), Gmail,
    Outlook y otras; muchos bancos (Occidente, Davivienda) avisan por SMS o correo.
  - Recibos por correo (Gmail, Outlook, Correo Samsung): RappiCard, DiDi, PSE, Temu… El
    comercio sale de la etiqueta ("Comercio", "Empresa"), de "compra en X por" o del
    remitente. Los correos de publicidad, créditos y extractos se ignoran.
  - **No se registran**: promociones ("aprovecha", "descuento"…), cupos que ofrecen ("Addi:
    tu compra activó un cupo de $600.000… Aplican T&C"), planes de operador, compras
    rechazadas o fallidas, pagos a la tarjeta ("Gracias por tu pago"), reversos y
    devoluciones, plata recibida, envíos de Nequi y retiros. Las compras en otra moneda
    ("USD 15,99") tampoco, porque el valor en pesos llega después con el extracto; el registro
    lo explica.
  - Cada notificación se identifica por app + id + tag (Google Wallet usa un tag fijo por
    compra), así que una compra republicada nunca se registra dos veces. En SMS la
    identidad incluye el texto, porque la app de mensajes reutiliza la misma notificación
    para toda la conversación.
  - Si dos apps avisan de la misma compra (ej. Wallet y el banco), se guarda una sola y se
    completa con lo que traiga la segunda (comercio, medio de pago). Se consideran la misma
    compra si tienen el mismo valor, llegaron con menos de 10 minutos de diferencia y el
    comercio se parece ("RAPPI RESTAURANTES" y "Rappi"), o si alguna no trae comercio. Así dos
    compras distintas del mismo valor no se unen.
  - En Wallet el valor se toma del texto del aviso, no del título: así un comercio con
    números en el nombre ("CARULLA CALLE 85") no cambia el valor.
  - "Rappi" y "RappiCard" se reconocen como la misma tarjeta, sin crear dos medios de pago.
  - El gasto y la identificación de su notificación se guardan en una sola operación de la
    base de datos. Si algo falla al guardar, la app no se cierra: reintenta una vez y, si
    vuelve a fallar, lo deja en el registro para intentarlo de nuevo al reconectarse.
  - Si el servicio estuvo detenido, al reconectarse recupera las compras de la barra.
  - Reconexión automática: si Android deja el servicio desconectado (tras actualizar, una
    detención forzada o el limpiador de Xiaomi), la app lo detecta al abrirse y lo reconecta.
    El estado se ve en Ajustes y hay un aviso en el Resumen si no se pudo.
  - **Avisos que Android ocultó**: desde Android 15, Android esconde a las apps que leen
    notificaciones las que cree que traen un código, y a veces se equivoca con compras
    ("tarjeta terminada en 1234"). Pasa en cualquier marca, no solo en Honor. La app no puede
    leer el valor, pero manda un aviso ("Aviso de Nu sin leer… toca aquí para registrarla")
    que abre "Nuevo gasto" con la hora del aviso y el medio de pago ya puestos. Se puede
    apagar desde los ajustes de notificaciones del teléfono (canal "Avisos que Android
    ocultó").
  - Registro de notificaciones en Ajustes para revisar qué se capturó y por qué se ignoró algo.
    Si una compra llegó de una app no monitoreada, "Monitorear esta app y registrar" activa la
    app y registra esas compras sin duplicarlas.
- **Widgets** para la pantalla de inicio (Jetpack Glance), de vidrio translúcido: se ve el
  fondo de pantalla, el vidrio toma su color y tiene un canto iluminado. Se adaptan al fondo:
  vidrio oscuro con texto blanco o vidrio claro con texto oscuro. (Android no permite
  desenfocar el fondo detrás de un widget.) Con vista previa real:
  - *Gasto por categoría*: porcentaje de cada categoría.
  - *Resumen del mes*: gastado, presupuesto, % y balance.
  - *Bolsillos*: lo que queda en cada bolsillo (barra roja si se excede).
  - *Últimos movimientos*: los 5 gastos más recientes.
  - *Agregar gasto*: abre directo el formulario de nuevo gasto.
- **Privado**: los datos se guardan solo en el teléfono (Room/SQLite). La app no pide
  permiso de Internet. Política de privacidad: [docs/privacidad](docs/privacidad/index.html).

## Stack

Kotlin · Jetpack Compose (Material 3) · Room · Glance (widgets) · PdfBox-Android (extractos) ·
minSdk 26 · targetSdk 36

## Compilar

Requiere JDK 17 y el Android SDK (plataforma 36). Crear `local.properties` con la ruta del SDK:

```
sdk.dir=C\:/Users/<usuario>/AppData/Local/Android/Sdk
```

```bash
./gradlew testDebugUnitTest   # pruebas del parser, extractos y cálculos (el esquema de Room queda en app/schemas)
./gradlew assembleRelease     # APK para instalar a mano: app/build/outputs/apk/release/app-release.apk
./gradlew bundlePlay          # paquete para Play Store: app/build/outputs/bundle/play/app-play.aab
```

- `assembleRelease` se firma con la clave de depuración local, para poder instalarlo
  directamente.
- `bundlePlay` se firma con la clave de subida, que vive fuera del repositorio en
  `~/.android-keys/` (se crea con [tools/crear-clave-subida.ps1](tools/crear-clave-subida.ps1)).
  Las claves, los `.apk` y los `.aab` nunca se suben al repositorio.
- La versión de depuración trae un simulador que publica avisos como si vinieran de otra app
  (Wallet, Nu, Rappi, Mensajes, Gmail), para probar la captura en el emulador. No existe en
  `assembleRelease` ni en `bundlePlay`:

  ```bash
  adb shell am broadcast -n com.misgastos/.debug.SimulateNotificationReceiver \
    --es pkg com.nu.production --ei id 7 --es title "Nu" --es text "Tu compra en D1 por \$8.500 ..."
  ```
- Lo necesario para publicar en Play Store (textos de la ficha, respuestas de Play Console,
  gráficos y pasos) está en [play-store/GUIA.md](play-store/GUIA.md).

## Instalar en el teléfono

1. Instalar el APK (permitir "instalar apps desconocidas").
2. En la app: **Ajustes → Dar acceso a notificaciones**. La app explica antes qué lee y qué no.
   Si Android dice que es un *ajuste restringido*: **Ajustes del teléfono → Apps → Mis Gastos →
   ⋮ → Permitir ajustes restringidos**, y volver a intentarlo.
3. En Xiaomi/Huawei/Oppo: **Ajustes → Excluir de optimización de batería** e
   *Inicio automático*.
4. **Android 15 o superior**: para que la app pueda leer también los avisos que Android oculta
   (ver "Avisos que Android ocultó"), con el teléfono conectado por ADB (depuración USB):

   ```bash
   adb shell appops set com.misgastos RECEIVE_SENSITIVE_NOTIFICATIONS allow
   ```

   El ajuste se mantiene al actualizar la app y se pierde si se desinstala. Con él la app
   también recibe los códigos de verificación, pero no los guarda ni los envía a ningún lado
   (no tiene permiso de Internet). Para quitarlo, usar `ignore` en vez de `allow`.
