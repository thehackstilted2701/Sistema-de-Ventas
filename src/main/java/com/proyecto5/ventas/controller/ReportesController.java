package com.proyecto5.ventas.controller;

import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.proyecto5.ventas.service.ReportesService;

@Controller
public class ReportesController {
    private final ReportesService service;
    public ReportesController(ReportesService service) {this.service=service;}

    @GetMapping("/reportes")
    public String reportes(
       @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate desde,
       @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate hasta,
       @RequestParam(required=false) Integer producto,
       @RequestParam(required=false) Integer cliente,
       @RequestParam(required=false) Integer empleado,
       @RequestParam(required=false) Integer envio,
       Model model) {
        var filtros=new ReportesService.Filtros(desde,hasta,producto,cliente,empleado,envio);
        model.addAttribute("filtros",filtros);
        model.addAttribute("productos",service.listaProductos());
        model.addAttribute("vendedores",service.listaVendedores());
        model.addAttribute("transportes",service.listaTransportes());
        model.addAttribute("kpis",service.indicadores(filtros));
        model.addAttribute("topProductos",service.barras(service.productosTop(filtros)));
        model.addAttribute("meses",service.barras(service.meses(filtros)));
        model.addAttribute("envios",service.barras(service.envios(filtros)));
        model.addAttribute("clientes",service.barras(service.clientesTop(filtros)));
        model.addAttribute("filas",service.filas(filtros));
        return "reportes";
    }

    @GetMapping("/reportes/exportar.csv")
    public ResponseEntity<byte[]> csv(
       @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate desde,
       @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate hasta,
       @RequestParam(required=false) Integer producto,
       @RequestParam(required=false) Integer cliente,
       @RequestParam(required=false) Integer empleado,
       @RequestParam(required=false) Integer envio) {
        List<Map<String,Object>> filas=service.filas(new ReportesService.Filtros(desde,hasta,producto,cliente,empleado,envio));
        StringBuilder sb=new StringBuilder("\ufeffPedido,Fecha,Cliente,Empleado,MetodoEnvio,Producto,Cantidad,Importe\r\n");
        String[] campos={"pedido","fecha","cliente","empleado","transporte","producto","cantidad","importe"};
        for(Map<String,Object> f:filas) {
            for(int i=0;i<campos.length;i++) {
                if(i>0) sb.append(',');
                sb.append(escaparCsv(f.get(campos[i])));
            }
            sb.append("\r\n");
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=reportes_adventureworks.csv")
            .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
            .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private String escaparCsv(Object dato) {
        String s = dato==null?"":dato.toString();
        if(!s.isBlank() && "=+-@\t\r".indexOf(s.charAt(0))>=0) s="'"+s;
        return '"'+s.replace("\"","\"\"")+'"';
    }
}
