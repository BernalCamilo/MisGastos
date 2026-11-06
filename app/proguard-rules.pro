# Glance identifica cada widget por el nombre de su clase. Si R8 fusiona o renombra las clases de
# los widgets (son muy parecidas), varios widgets quedan con el mismo nombre y un widget puede
# dibujarse en el espacio de otro (ej. "Resumen del mes" encima de "Gasto por categoría").
-keep class com.misgastos.widget.** extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class com.misgastos.widget.** extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
