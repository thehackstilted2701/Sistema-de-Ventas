package com.proyecto5.ventas.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reglas reproducibles + integración opcional con un LLM local Ollama. */
@Service
public class RecomendacionesService {
    private final ReportesService reportes;
    private final JsonMapper json;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    @Value("${ventas.ia.provider:reglas}") private String provider;
    @Value("${ventas.ia.ollama-url:http://127.0.0.1:11434/api/generate}") private String ollamaUrl;
    @Value("${ventas.ia.model:llama3.2:1b}") private String modelo;

    public RecomendacionesService(ReportesService reportes, JsonMapper json) {
        this.reportes=reportes;this.json=json;
    }

    public record Resultado(String origen, String modelo, String texto) {}

    // Reutiliza respuestas recientes para no volver a cargar Ollama en cada consulta.
    // Las métricas de la base pueden tener hasta 10 minutos de antigüedad en esta vista.
    private static final long CACHE_NANOS = Duration.ofMinutes(10).toNanos();
    private ReportesService.Filtros filtrosCache;
    private Resultado resultadoCache;
    private long momentoCache;

    public synchronized Resultado generar(ReportesService.Filtros filtros) {
        long ahora = System.nanoTime();
        if (resultadoCache != null && filtros.equals(filtrosCache)
                && ahora - momentoCache < CACHE_NANOS) {
            return resultadoCache;
        }
        Map<String,Object> kpis=reportes.indicadores(filtros);
        List<Map<String,Object>> top=reportes.productosTop(filtros);
        List<Map<String,Object>> meses=reportes.meses(filtros);
        List<Map<String,Object>> envios=reportes.envios(filtros);
        String reglas=generarReglas(kpis,top,meses,envios);
        if (!"ollama".equalsIgnoreCase(provider))
            return new Resultado("Reglas de negocio (no es IA generativa)","Sin modelo",reglas);
        try {
            // Solo enviamos métricas agregadas: nunca direcciones, emails ni datos personales.
            String prompt="Eres analista comercial. Explica en español 3 recomendaciones breves, "
                +"con fundamento en las cifras y sin inventar causalidad. "
                +"Usa estos datos agregados de AdventureWorks: KPIs="+kpis+
                "; top productos="+top.stream().limit(5).map(m->Map.of("producto",m.get("nombre"),"ventas",m.get("ventas"))).toList()+
                "; meses recientes="+meses.stream().skip(Math.max(0,meses.size()-6)).toList()+
                ". Reglas iniciales: "+reglas;
            String cuerpo=json.writeValueAsString(Map.of("model",modelo,"prompt",prompt,"stream",false));
            HttpRequest solicitud=HttpRequest.newBuilder(URI.create(ollamaUrl))
                .header("Content-Type","application/json")
                .timeout(Duration.ofSeconds(40))
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
            HttpResponse<String> respuesta=http.send(solicitud,HttpResponse.BodyHandlers.ofString());
            if(respuesta.statusCode()!=200)throw new IllegalStateException("Ollama HTTP "+respuesta.statusCode());
            JsonNode nodo=json.readTree(respuesta.body());
            String texto=nodo.path("response").asText("").trim();
            if(texto.isBlank()) throw new IllegalStateException("Sin texto generado");
            Resultado generado = new Resultado("Modelo local de IA (Ollama)",modelo,texto);
            filtrosCache = filtros;
            resultadoCache = generado;
            momentoCache = System.nanoTime();
            return generado;
        } catch (Exception ex) {
            return new Resultado("Reglas de negocio; IA local no disponible",modelo,
                reglas+"\n\nNota: para activar IA generativa comprueba que Ollama esté instalado, ejecutándose y con el modelo descargado.");
        }
    }

    private String generarReglas(Map<String,Object> k, List<Map<String,Object>> productos,
                                 List<Map<String,Object>> meses,List<Map<String,Object>> envios) {
        long pedidos=((Number)k.get("pedidos")).longValue();
        if(pedidos==0)return "No hay ventas para los filtros seleccionados. Amplía el rango de fechas o revisa los filtros antes de tomar decisiones.";
        StringBuilder s=new StringBuilder();
        s.append("Se analizaron ").append(pedidos).append(" pedidos, con ")
         .append(k.get("ventas")).append(" de ingresos de líneas (sin impuestos ni flete).\n\n");
        if(!productos.isEmpty()) {
            Map<String,Object> lider=productos.get(0);
            s.append("1. Prioriza revisar inventario y disponibilidad de «")
             .append(lider.get("nombre")).append("», que encabeza este ranking con ")
             .append(lider.get("ventas")).append(" en ventas del filtro.\n");
        }
        if(meses.size()>=2) {
            Map<String,Object> reciente=meses.get(meses.size()-1), anterior=meses.get(meses.size()-2);
            java.math.BigDecimal a=new java.math.BigDecimal(anterior.get("ventas").toString());
            java.math.BigDecimal b=new java.math.BigDecimal(reciente.get("ventas").toString());
            s.append("2. Compara los periodos ").append(anterior.get("nombre")).append(" y ")
             .append(reciente.get("nombre")).append(": ")
             .append(b.compareTo(a)>=0?"la venta mensual aumentó o se mantuvo":"la venta mensual disminuyó")
             .append(". Investiga estacionalidad y días cubiertos antes de inferir una tendencia.\n");
        } else s.append("2. Aún no hay dos meses distintos para estudiar evolución mensual.\n");
        if(!envios.isEmpty()) {
            s.append("3. Compara el coste logístico del método «").append(envios.get(0).get("nombre"))
             .append("», que concentra más importe vendido en esta selección; volumen no implica mayor rentabilidad.\n");
        }
        return s.toString();
    }
}
