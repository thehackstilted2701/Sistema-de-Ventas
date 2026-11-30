package com.proyecto5.ventas.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import com.proyecto5.ventas.service.ReportesService;
import com.proyecto5.ventas.service.RecomendacionesService;

@Controller
public class RecomendacionesController {
    private final RecomendacionesService recomendaciones;
    private final ReportesService reportes;
    public RecomendacionesController(RecomendacionesService recomendaciones,ReportesService reportes) {
        this.recomendaciones=recomendaciones;this.reportes=reportes;
    }
    @GetMapping("/recomendaciones")
    public String ver(Model model) {
        var filtro=new ReportesService.Filtros(null,null,null,null,null,null);
        model.addAttribute("resultado",recomendaciones.generar(filtro));
        model.addAttribute("indicadores",reportes.indicadores(filtro));
        return "recomendaciones";
    }
}
