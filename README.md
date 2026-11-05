# Mis Gastos

App Android para administrar el dinero del mes. Registra los pagos automáticamente leyendo las
notificaciones de pago (Google Wallet, bancos) y muestra el resumen del mes con presupuesto,
bolsillos y categorías.

## Funciones

- **Resumen del mes**: dona por categoría, presupuesto, gasto, balance y dinero acumulado.
  Se puede navegar a cualquier mes.
- **Bolsillos**: el bolsillo principal es el presupuesto del mes; los demás (ej. Almuerzos)
  tienen su propio presupuesto y su sobrante se pierde al terminar el mes.
- **Movimientos**: búsqueda y filtros por categoría, bolsillo, medio de pago y origen.
- **Medios de pago**: se detectan del nombre de la tarjeta en la notificación
  (ej. "COP4,300.00 con Rappi" → Rappi). Si no trae nombre ("tarjeta terminada en 1178"),
  se usa la app que notificó (ej. Nu).
- **Captura automática** con `NotificationListenerService`:
  - Cada notificación se identifica por app + id + tag (Google Wallet usa un tag fijo por
    compra), así que una compra republicada nunca se registra dos veces.
  - Las compras rechazadas, declinadas o fallidas no se registran.
  - Si el servicio estuvo detenido, al reconectarse recupera las compras de la barra.
  - Reconexión automática: si Android deja el servicio desconectado (tras actualizar, una
    detención forzada o el limpiador de Xiaomi), la app lo detecta al abrirse y lo reconecta.
    El estado se ve en Ajustes y hay un aviso en el Resumen si no se pudo.
  - Registro de notificaciones en Ajustes para revisar qué se capturó.
- **Widgets** para la pantalla de inicio (Jetpack Glance), con vista previa real:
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
