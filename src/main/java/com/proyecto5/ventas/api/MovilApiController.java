package com.proyecto5.ventas.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.proyecto5.ventas.service.ReportesService;
import com.proyecto5.ventas.service.RecomendacionesService;

/** API de solo lectura, protegida por X-API-Key en AccesoLocalFilter. */
@RestController
@RequestMapping("/api/mobile")
public class MovilApiController {
    private final ReportesService reportes;
    private final RecomendacionesService recomendaciones;
    public MovilApiController(ReportesService reportes,RecomendacionesService recomendaciones) {
        this.reportes=reportes;this.recomendaciones=recomendaciones;
    }
    private ReportesService.Filtros todos() {
        return new ReportesService.Filtros(null,null,null,null,null,null);
    }
    @GetMapping("/resumen")
    public Map<String,Object> resumen() {
        return Map.of("indicadores",reportes.indicadores(todos()),
                      "topProductos",reportes.productosTop(todos()),
                      "ventasMensuales",reportes.meses(todos()),
                      "metodosEnvio",reportes.envios(todos()));
    }
    @GetMapping("/recomendaciones")
    public RecomendacionesService.Resultado recomendaciones() {
        return recomendaciones.generar(todos());
    }
}
