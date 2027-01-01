# Publicar Bolsillo en Google Play

Todo lo que está en esta carpeta ya está listo. Lo único que falta y solo puedes hacer tú es crear la cuenta de desarrollador y seguir los pasos de Play Console.

## Lo que ya está hecho en la app

- **Apunta a Android 16 (API 36)**, como exige Play para apps nuevas desde el 31 de agosto de 2026.
- **Versión para Play firmada con tu clave de subida.** Se genera con `./gradlew bundlePlay` y queda en `app/build/outputs/bundle/play/app-play.aab`. La clave vive en `.android-keys` de tu carpeta de usuario y nunca entra al repositorio.
- **Aviso destacado** antes de pedir el acceso a notificaciones. Explica qué lee, qué guarda y que nada sale del teléfono. Play lo exige para cualquier permiso sensible.
- **Sin permiso de Internet.** Por eso la sección de seguridad de los datos queda como "no recopila datos".
- **Política de privacidad** en `docs/privacidad/index.html`, publicada en https://bernalcamilo.github.io/MisGastos/privacidad/
- **Gráficos de la ficha** en `play-store/graficos/`.

## Pasos que haces tú

1. **Crea la cuenta** en https://play.google.com/console como cuenta personal. Cuesta USD 25 una sola vez y Google te pide cédula, un teléfono y verificar tu identidad. Puede tardar unos días.
2. **Crea la app**: nombre "Bolsillo: control de gastos", idioma español (Latinoamérica), tipo App, gratis.
3. **Llena la ficha** con los textos de abajo y sube los gráficos de `play-store/graficos/`.
4. **Llena "Contenido de la app"** con las respuestas de abajo.
5. **Prueba cerrada obligatoria**: las cuentas personales nuevas deben tener **al menos 12 personas** inscritas en una prueba cerrada **durante 14 días seguidos** antes de poder publicar. Crea la prueba cerrada, sube `app-play.aab` y comparte el enlace de inscripción con 12 o más personas (correos de Gmail). Pídeles que instalen la app y la mantengan instalada los 14 días.
6. **Solicita el acceso a producción** desde el panel cuando se cumplan los 14 días. Google hace unas preguntas sobre la prueba; luego revisa la app (de unas horas a unos días).

Cuando subas el primer AAB, Play te ofrece **Firma de apps de Google Play**: acéptala. Así, si algún día pierdes tu clave de subida, Google te deja cambiarla.

## Ficha de la tienda

**Nombre (máx. 30):** Bolsillo: control de gastos

**Descripción corta (máx. 80):** Tus gastos se registran solos al pagar. Sin cuentas y sin enviar tus datos.

**Descripción completa (máx. 4000):**

> Bolsillo registra tus gastos solo. Cuando pagas con Nequi, Nu, Bancolombia, RappiCard, Google Wallet u otra app de tu banco, la app lee el aviso de compra y anota el valor, el comercio, la fecha y el medio de pago. Tú solo eliges la categoría, y si ya le enseñaste un comercio, ni eso.
>
> **Sabes cuánto te queda**
> Al abrir la app ves cuánto te queda este mes y cuánto puedes gastar por día. Si te pasas, lo notas de inmediato.
>
> **Bolsillos como los de tu billetera**
> Separa tu plata en bolsillos, como Almuerzos o Mercado, cada uno con su presupuesto. Puedes elegir si se descuentan del presupuesto del mes o van aparte.
>
> **Límites por categoría**
> Ponle un tope mensual a Comida, Transporte o Gasto hormiga, y recibe un aviso al llegar al 80 % y al 100 %.
>
> **Lo que prestas, a la vista**
> Marca qué parte de un gasto pagaste por otra persona y lleva la cuenta de quién te debe.
>
> **Pregúntale a tu IA en qué se te va la plata**
> Con un toque armas un resumen de tus gastos y lo compartes con el asistente que prefieras para que te aconseje. El resumen no incluye números de tarjeta, notas ni nombres.
>
> **Widgets**
> Mira en la pantalla de inicio lo que llevas gastado, tus bolsillos y tus últimos gastos, o agrega uno con un toque.
>
> **Tus datos no salen del teléfono**
> Bolsillo no pide acceso a Internet, no tiene cuentas, publicidad ni analítica. Todo se guarda en tu teléfono.
>
> Para registrar los gastos solos, la app necesita que le des acceso a las notificaciones. Antes de pedirlo te explica qué lee y qué guarda, y puedes quitarlo cuando quieras.

**Categoría:** Finanzas. **Correo de contacto:** el que elijas para la ficha (Play lo muestra en público; puede ser uno solo para la app).

**Gráficos** (`play-store/graficos/`):
- Ícono: `icono-512.png` (512 × 512)
- Gráfico de funciones: `grafico-1024x500.png`
- Capturas de teléfono: `captura-1.png` a `captura-5.png` (1200 × 2400, datos de prueba)

## Contenido de la app (respuestas)

- **Política de privacidad:** https://bernalcamilo.github.io/MisGastos/privacidad/
- **Acceso a la app:** "Toda la funcionalidad está disponible sin restricciones" (no hay inicio de sesión).
- **Anuncios:** No contiene anuncios.
- **Clasificación de contenido:** categoría "Utilidad, productividad, comunicación u otros". Responde No a violencia, sexo, lenguaje, drogas, apuestas e interacción entre usuarios. Resultado esperado: apta para todos (3+ / E).
- **Público objetivo:** 18 años o más.
- **Apps de noticias:** No.
- **Apps del gobierno:** No.
- **Funciones financieras:** marca solo "Seguimiento de finanzas personales / presupuesto" (o la opción equivalente). La app **no** ofrece préstamos, inversión, pagos, banca ni criptomonedas.
- **Apps de salud:** No.
- **Seguridad de los datos:**
  - ¿Recopila o comparte datos de usuario? **No.** La app no tiene permiso de Internet; los datos se procesan solo en el teléfono, y Play no cuenta como recopilación lo que nunca sale del dispositivo.
  - Compartir con IA: lo hace la persona, con el menú de compartir de Android y eligiendo la app destino. Eso no cuenta como que la app comparta datos.
- **Permisos sensibles:** el acceso a notificaciones no tiene formulario propio en Play Console. Si el revisor pregunta, la justificación es: "La función principal es registrar gastos automáticamente a partir de los avisos de compra de bancos y billeteras. Antes de enviar a los ajustes, la app muestra un aviso destacado que explica qué se lee, qué se guarda y que nada sale del teléfono."
- **Video de demostración:** si Play lo pide para el acceso a notificaciones, graba la pantalla mostrando el aviso, el acceso concedido y un gasto que se registra solo.

## Generar el AAB para subir

```powershell
.\gradlew bundlePlay
```

Queda en `app\build\outputs\bundle\play\app-play.aab`. Antes de cada subida, aumenta `versionCode` en `app/build.gradle.kts`: Play rechaza un número repetido.

## Ojo con tus teléfonos actuales

La app instalada hoy en tu POCO y en el Honor está firmada con la clave de depuración. La versión de Play tendrá otra firma, así que Android no deja instalarla encima: hay que desinstalar la actual, y eso **borra los gastos guardados**. Antes de pasarte a la versión de Play hay que agregar a la app una forma de exportar e importar los datos.
