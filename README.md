# Mis Gastos

App Android para administrar el dinero del mes. Registra los pagos automáticamente leyendo las
notificaciones de pago (Google Wallet, bancos) y muestra el resumen del mes con presupuesto,
bolsillos y categorías.

## Funciones

- **Diseño de vidrio** (inspirado en "Liquid Glass"): fondo azul noche con manchas de color,
  tarjetas translúcidas, barra de pestañas flotante solo para navegar, botón "+" flotante
  aparte (encima de la barra, a la derecha) y cifras tabulares.
- **Resumen del mes**: arriba, lo disponible del mes y cuánto puedes gastar por día; luego
  bolsillos, lo que te deben, dona por categoría, dinero acumulado y mes anterior.
  Se puede navegar a cualquier mes.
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
- **Medios de pago**: se detectan del nombre de la tarjeta en la notificación
  (ej. "COP4,300.00 con Rappi" → Rappi). Si no trae nombre ("tarjeta terminada en 1178"),
  se usa la app que notificó (ej. Nu).
- **Captura automática** con `NotificationListenerService`:
  - Fuentes: Google/Samsung Wallet, Nu, Nequi, Bancolombia, la app de Rappi (RappiCard) y
    SMS de bancos (ej. "Banco de Occidente informa que realizaste Compra en …"). Se ignoran
    las promociones ("aprovecha", "descuento", "de regalo"…), los cupos que ofrecen
    ("Addi: tu compra activó un cupo de $600.000… Aplican T&C") y los planes de operador.
  - Recibos por correo (Gmail, Outlook, Correo Samsung): RappiCard, DiDi, PSE, Temu… El
    comercio sale de la etiqueta ("Comercio", "Empresa"), de "compra en X por" o del
    remitente. Los correos de publicidad, créditos y extractos se ignoran.
  - Cada notificación se identifica por app + id + tag (Google Wallet usa un tag fijo por
    compra), así que una compra republicada nunca se registra dos veces. En SMS la
    identidad incluye el texto, porque la app de mensajes reutiliza la misma notificación
    para toda la conversación.
  - Si dos apps avisan de la misma compra (ej. Wallet y el banco), se guarda una sola.
  - Las compras rechazadas, declinadas o fallidas no se registran.
  - Si el servicio estuvo detenido, al reconectarse recupera las compras de la barra.
  - Reconexión automática: si Android deja el servicio desconectado (tras actualizar, una
    detención forzada o el limpiador de Xiaomi), la app lo detecta al abrirse y lo reconecta.
    El estado se ve en Ajustes y hay un aviso en el Resumen si no se pudo.
  - Registro de notificaciones en Ajustes para revisar qué se capturó. Si una compra llegó
    de una app no monitoreada, "Monitorear esta app y registrar" activa la app y registra
    esas compras sin duplicarlas. Las notificaciones que Android ocultó también aparecen ahí.
- **Widgets** para la pantalla de inicio (Jetpack Glance), de vidrio translúcido ("liquid
  glass"): se ve el fondo de pantalla, el vidrio toma su color y tiene un canto iluminado.
  Se adaptan al fondo: vidrio oscuro con texto blanco o vidrio claro con texto oscuro.
  (Android no permite desenfocar el fondo detrás de un widget.) Con vista previa real:
  - *Gasto por categoría*: dona con el porcentaje de cada categoría.
  - *Resumen del mes*: gastado, presupuesto, % y balance.
  - *Bolsillos*: lo que queda en cada bolsillo.
  - *Últimos movimientos*: los 5 gastos más recientes.
  - *Agregar gasto*: abre directo el formulario de nuevo gasto.
- **Privado**: los datos se guardan solo en el teléfono (Room/SQLite). La app no pide
  permiso de Internet.

## Stack

Kotlin · Jetpack Compose (Material 3) · Room · Glance (widgets) · minSdk 26 · targetSdk 34

## Compilar

Requiere JDK 17 y el Android SDK (plataforma 34). Crear `local.properties` con la ruta del SDK:

```
sdk.dir=C\:/Users/<usuario>/AppData/Local/Android/Sdk
```

```bash
./gradlew testDebugUnitTest   # pruebas del parser y de los cálculos
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

> El build `release` se firma con la clave de depuración local para poder instalarlo
> directamente. Para distribuirlo, crear una clave propia y configurarla en `app/build.gradle.kts`.

## Instalar en el teléfono

1. Instalar el APK (permitir "instalar apps desconocidas").
2. En la app: **Ajustes → Dar acceso a notificaciones**. Si Android dice que es un
   *ajuste restringido*: **Ajustes del teléfono → Apps → Mis Gastos → ⋮ →
   Permitir ajustes restringidos**, y volver a intentarlo.
3. En Xiaomi/Huawei/Oppo: **Ajustes → Excluir de optimización de batería** e
   *Inicio automático*.
4. **Android 15 o superior**: Android oculta a las apps que leen notificaciones las que cree
   que traen un código (ej. "No. de autorización 123456"), y llegan como "Datos
   confidenciales ocultos". Algunas compras de Nu y RappiCard se pierden por eso. Para
   permitirlo, con el teléfono conectado por ADB (depuración USB):

   ```bash
   adb shell appops set com.misgastos RECEIVE_SENSITIVE_NOTIFICATIONS allow
   ```

   El ajuste se mantiene al actualizar la app. Con él la app también recibe los códigos de
   verificación, pero no los guarda ni los envía a ningún lado (no tiene permiso de
   Internet). Para quitarlo, usar `ignore` en vez de `allow`.
