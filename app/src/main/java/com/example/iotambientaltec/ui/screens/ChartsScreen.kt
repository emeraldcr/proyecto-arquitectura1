package com.example.iotambientaltec.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.iotambientaltec.data.model.EnvironmentalData
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

@Composable
fun ChartsScreen(factory: AppViewModelFactory) {
    val vm: ChartsViewModel = viewModel(factory = factory)
    val state by vm.state.collectAsState()
    
    // Debug para ver si llegan datos al estado de la UI
    LaunchedEffect(state.data) {
        android.util.Log.d("CHARTS_UI_DEBUG", "Datos en UI: ${state.data.size} items para ${state.variable}")
    }

    val selected = state.data
        .filter { it.variable == state.variable }
        .sortedBy { it.timestamp }
        .takeLast(192) // 4 días (48 slots/día)

    val comparison = state.data // La comparación recorta cada sensor por separado para no sesgar la muestra
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { 
            Column {
                Text("Gráficos Ambientales", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Fuente: Firestore Real-Time v2", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { 
            val variablesEncontradas = state.data.map { it.variable }.distinct().filter { it != "sin_variable" }.joinToString(", ")
            val sinVariableCount = state.data.count { it.variable == "sin_variable" }
            
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(
                    "Conectado a Firebase: ${state.data.size} registros encontrados.", 
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.data.isNotEmpty()) Color(0xFF0B6E4F) else Color.Red
                )
                if (variablesEncontradas.isNotEmpty()) {
                    Text("Variables: $variablesEncontradas", style = MaterialTheme.typography.labelSmall)
                }
                if (sinVariableCount > 0) {
                    Text("⚠️ $sinVariableCount documentos tienen mal el nombre del campo 'variable'", 
                         color = Color.Red, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item { VariableDropdown(state.variable, vm::setVariable) }
        item { ChartCard("Evolución temporal - ${variableLabels[state.variable]}") { LineChart(selected) } }
        item { ChartCard("Comparación de tendencias entre sensores") { ComparisonChart(comparison) } }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) = ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text(title, fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(12.dp)); content() } }

@Composable
private fun LineChart(data: List<EnvironmentalData>) {
    val stats = remember(data) {
        val values = data.map { it.value }
        val rawMin = values.minOrNull() ?: 0.0
        val rawMax = values.maxOrNull() ?: 1.0
        val avg = if (values.isNotEmpty()) values.average() else 0.0

        val padding = ((rawMax - rawMin) * 0.1).coerceAtLeast(1.0)
        val min = rawMin - padding
        val max = rawMax + padding
        Triple(min, max, avg)
    }
    val min = stats.first
    val max = stats.second
    val avg = stats.third
    val range = (max - min).takeIf { it > 0 } ?: 1.0
    val axisDates = remember(data) { data.map { it.date } }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            // EJE Y a la izquierda
            YAxisLabels(min = min, max = max)
            
            Canvas(Modifier.weight(1f).height(220.dp).background(Color(0xFFF1F3F4).copy(alpha = 0.3f))) {
                if (data.size < 2) return@Canvas

                // Líneas de cuadrícula horizontales
                val gridLines = 4
                for (i in 0..gridLines) {
                    val y = i * size.height / gridLines
                    drawLine(Color.Gray.copy(alpha = 0.1f), Offset(0f, y), Offset(size.width, y), 1f)
                }

                val timestamps = data.map { it.timestamp }
                val minTs = timestamps.minOrNull() ?: 0L
                val maxTs = timestamps.maxOrNull() ?: 1L
                val tsRange = (maxTs - minTs).coerceAtLeast(1L)

                val yAvg = size.height - (((avg - min) / range).toFloat() * size.height)
                drawLine(
                    color = Color.Gray.copy(alpha = 0.3f),
                    start = Offset(0f, yAvg),
                    end = Offset(size.width, yAvg),
                    strokeWidth = 2f,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(15f, 15f))
                )

                val path = Path()
                data.forEachIndexed { i, d ->
                    val x = ((d.timestamp - minTs).toFloat() / tsRange) * size.width
                    val y = size.height - (((d.value - min) / range).toFloat() * size.height)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    drawCircle(Color(0xFF0B6E4F), radius = 5f, center = Offset(x, y))
                }
                drawPath(path, Color(0xFF0B6E4F), style = Stroke(4f))
                drawLine(Color.Black.copy(alpha = 0.5f), Offset(0f, size.height), Offset(size.width, size.height), 2f)
            }
        }
        
        if (data.isNotEmpty()) {
            // Ajustamos las fechas para que se alineen con el canvas (considerando el ancho del eje Y)
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(45.dp))
                DateAxisLabels(dates = axisDates, modifier = Modifier.weight(1f))
            }

            val last = data.last()
            val first = data.first()
            Spacer(Modifier.height(16.dp))

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📊 Análisis de Evolución", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Rango detectado: ${"%.1f".format(data.map { it.value }.minOrNull() ?: 0.0)} a ${"%.1f".format(data.map { it.value }.maxOrNull() ?: 0.0)} ${last.unit}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val trend = when {
                        last.value > first.value + 0.5 -> "📈 Tendencia al alza"
                        last.value < first.value - 0.5 -> "📉 Tendencia a la baja"
                        else -> "➡️ Estado estable"
                    }
                    Text(trend, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}



@Composable
private fun DateAxisLabels(
    dates: List<String>,
    modifier: Modifier = Modifier,
    maxLabels: Int = 4
) {
    val outputDateFormat = remember { SimpleDateFormat("dd MMM", Locale.US) }
    val inputDateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val labels = remember(dates, maxLabels) {
        val validDates = dates.filter { it.isNotBlank() }
        if (validDates.isEmpty()) emptyList()
        else {
            val unique = validDates.distinct().map { rawDate ->
                try {
                    inputDateFormat.parse(rawDate)?.let(outputDateFormat::format) ?: rawDate
                } catch (e: Exception) {
                    "Dato" // Texto genérico si la fecha está corrupta
                }
            }
            if (unique.size <= maxLabels && unique.size >= 4) unique
            else if (unique.size < 4) {
                unique
            }
            else {
                val steps = (maxLabels - 1).coerceAtLeast(1)
                (0..steps).map { step ->
                    val idx = (step * (unique.lastIndex.toFloat() / steps)).toInt()
                    unique[idx]
                }.distinct()
            }
        }
    }

    if (labels.isNotEmpty()) {
        Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { date ->
                Text(
                    text = date,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ComparisonChart(data: List<EnvironmentalData>) {
    val colors = mapOf(
        "temperature" to Color(0xFFE53935),
        "humidity" to Color(0xFF1E88E5),
        "wind" to Color(0xFF43A047)
    )
    val variableOrder = listOf("temperature", "humidity", "wind")
    val analysis = remember(data) { buildComparisonAnalysis(data, variableOrder) }

    Column(Modifier.fillMaxWidth()) {
        Text(
            "Escala comparativa normalizada: 0 = mínimo reciente y 100 = máximo reciente de cada sensor.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth()) {
            NormalizedYAxisLabels()

            Canvas(Modifier.weight(1f).height(220.dp).background(Color(0xFFF8F9FA))) {
                val gridLines = 4
                for (i in 0..gridLines) {
                    val y = i * size.height / gridLines
                    drawLine(Color.LightGray.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 1f)
                }

                if (analysis.series.any { it.points.size >= 2 }) {
                    analysis.series.forEach { serie ->
                        if (serie.points.size < 2) return@forEach
                        val color = colors[serie.variable] ?: Color.DarkGray
                        val path = Path()

                        serie.points.forEachIndexed { i, point ->
                            val x = ((point.timestamp - analysis.minTimestamp).toFloat() / analysis.timestampRange) * size.width
                            val y = size.height - ((point.normalizedValue / 100.0).toFloat() * size.height)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }

                        drawPath(path = path, color = color.copy(alpha = 0.88f), style = Stroke(width = 4f))
                        val last = serie.points.last()
                        val lastX = ((last.timestamp - analysis.minTimestamp).toFloat() / analysis.timestampRange) * size.width
                        val lastY = size.height - ((last.normalizedValue / 100.0).toFloat() * size.height)
                        drawCircle(color = color, radius = 5f, center = Offset(lastX, lastY))
                    }
                }
                drawLine(Color.Gray, Offset(0f, size.height), Offset(size.width, size.height), 1.5f)
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(45.dp))
            DateAxisLabels(dates = analysis.timelineDates, modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            analysis.series.forEach { serie ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(colors[serie.variable] ?: Color.DarkGray))
                    Spacer(Modifier.width(4.dp))
                    Text(variableLabels[serie.variable] ?: serie.variable, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Conclusión comparativa:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                if (analysis.series.isEmpty()) {
                    Text("No hay datos suficientes de Firebase para comparar sensores.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(analysis.summary, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Últimas lecturas: ${analysis.latestValuesText}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Tendencias: ${analysis.trendsText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private data class NormalizedPoint(
    val timestamp: Long,
    val date: String,
    val rawValue: Double,
    val normalizedValue: Double
)

private data class ComparisonSeries(
    val variable: String,
    val unit: String,
    val points: List<NormalizedPoint>,
    val minValue: Double,
    val maxValue: Double,
    val latestValue: Double,
    val rawDelta: Double,
    val normalizedDelta: Double
)

private data class ComparisonAnalysis(
    val series: List<ComparisonSeries>,
    val minTimestamp: Long,
    val timestampRange: Long,
    val timelineDates: List<String>,
    val latestValuesText: String,
    val trendsText: String,
    val summary: String
)

private fun buildComparisonAnalysis(
    data: List<EnvironmentalData>,
    variableOrder: List<String>
): ComparisonAnalysis {
    val validData = data
        .filter { it.variable in variableOrder && it.date.isNotBlank() }
        .sortedBy { it.timestamp }

    val grouped = variableOrder.mapNotNull { variable ->
        val points = validData.filter { it.variable == variable }.takeLast(192)
        if (points.isEmpty()) null else variable to points
    }

    val allWindowPoints = grouped.flatMap { it.second }
    val minTimestamp = allWindowPoints.minOfOrNull { it.timestamp } ?: 0L
    val maxTimestamp = allWindowPoints.maxOfOrNull { it.timestamp } ?: 1L
    val timestampRange = (maxTimestamp - minTimestamp).coerceAtLeast(1L)

    val series = grouped.map { (variable, points) ->
        val minValue = points.minOf { it.value }
        val maxValue = points.maxOf { it.value }
        val valueRange = (maxValue - minValue).takeIf { it > 0.0 }
        val normalizedPoints = points.map { point ->
            val normalized = valueRange?.let { ((point.value - minValue) / it) * 100.0 } ?: 50.0
            NormalizedPoint(
                timestamp = point.timestamp,
                date = point.date,
                rawValue = point.value,
                normalizedValue = normalized.coerceIn(0.0, 100.0)
            )
        }
        ComparisonSeries(
            variable = variable,
            unit = points.lastOrNull()?.unit?.ifBlank { unitFor(variable) } ?: unitFor(variable),
            points = normalizedPoints,
            minValue = minValue,
            maxValue = maxValue,
            latestValue = points.last().value,
            rawDelta = points.last().value - points.first().value,
            normalizedDelta = normalizedPoints.last().normalizedValue - normalizedPoints.first().normalizedValue
        )
    }

    val latestValuesText = series.joinToString(" | ") { serie ->
        "${variableLabels[serie.variable] ?: serie.variable}: ${"%.1f".format(serie.latestValue)} ${serie.unit}"
    }
    val trendsText = series.joinToString(" | ") { serie ->
        "${variableLabels[serie.variable] ?: serie.variable}: ${trendLabel(serie.normalizedDelta)} (${"%+.1f".format(serie.rawDelta)} ${serie.unit})"
    }
    val summary = buildComparisonSummary(series)

    return ComparisonAnalysis(
        series = series,
        minTimestamp = minTimestamp,
        timestampRange = timestampRange,
        timelineDates = allWindowPoints.sortedBy { it.timestamp }.map { it.date },
        latestValuesText = latestValuesText,
        trendsText = trendsText,
        summary = summary
    )
}

private fun trendLabel(delta: Double): String = when {
    delta > 12.0 -> "sube"
    delta < -12.0 -> "baja"
    else -> "estable"
}

private fun buildComparisonSummary(series: List<ComparisonSeries>): String {
    if (series.size < 2) return "Se necesita información de al menos dos sensores para obtener una relación comparativa."

    val temperature = series.firstOrNull { it.variable == "temperature" }
    val humidity = series.firstOrNull { it.variable == "humidity" }
    val wind = series.firstOrNull { it.variable == "wind" }

    val messages = mutableListOf<String>()
    if (temperature != null && humidity != null) {
        val oppositeDirection = temperature.normalizedDelta * humidity.normalizedDelta < 0
        val bothStable = abs(temperature.normalizedDelta) <= 12.0 && abs(humidity.normalizedDelta) <= 12.0
        messages += when {
            bothStable -> "Temperatura y humedad permanecen relativamente estables en el periodo mostrado."
            oppositeDirection -> "Temperatura y humedad muestran un comportamiento inverso, útil para identificar periodos más secos o más húmedos."
            else -> "Temperatura y humedad se movieron en la misma dirección; conviene revisar si hubo una condición ambiental común durante ese lapso."
        }
    }

    if (wind != null) {
        val windTrend = trendLabel(wind.normalizedDelta)
        messages += "El viento ${if (windTrend == "estable") "se mantiene estable" else windTrend}, lo que ayuda a interpretar si los cambios se dispersan o se concentran localmente."
    }

    return messages.joinToString(" ")
}

@Composable
private fun NormalizedYAxisLabels() {
    Column(
        Modifier.height(220.dp).width(45.dp).padding(end = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End
    ) {
        Text("100", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text("50", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text("0", style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun YAxisLabels(min: Double, max: Double) {
    val mid = (min + max) / 2.0
    Column(
        Modifier.height(220.dp).width(45.dp).padding(end = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End
    ) {
        Text("%.1f".format(max), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text("%.1f".format(mid), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text("%.1f".format(min), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ValueScale(min: Double, max: Double) {
    // Componente obsoleto, ahora usamos YAxisLabels a la izquierda
}
