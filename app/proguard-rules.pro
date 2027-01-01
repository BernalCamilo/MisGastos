# Glance identifica cada widget por el nombre de su clase. Si R8 fusiona o renombra las clases de
# los widgets (son muy parecidas), varios widgets quedan con el mismo nombre y un widget puede
# dibujarse en el espacio de otro (ej. "Resumen del mes" encima de "Gasto por categoría").
-keep class com.misgastos.widget.** extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class com.misgastos.widget.** extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }

# PdfBox-Android (lectura de extractos): clases opcionales que no se usan y carga por reflexión.
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
