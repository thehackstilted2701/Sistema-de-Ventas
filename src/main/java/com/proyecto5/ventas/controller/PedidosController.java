package com.proyecto5.ventas.controller;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.proyecto5.ventas.service.PedidoService;

@Controller
public class PedidosController {
    private final JdbcTemplate jdbc;
    private final PedidoService service;

    public PedidosController(JdbcTemplate jdbc, PedidoService service) {
        this.jdbc = jdbc;
        this.service = service;
    }

    @GetMapping("/pedidos")
    public String listarPedidos(@RequestParam(defaultValue="") String buscar, Model model) {
        buscar = buscar.trim();
        String sql = """
            SELECT TOP(30) SalesOrderID AS id, SalesOrderNumber AS numero,
                CONVERT(VARCHAR(10), OrderDate, 23) AS fecha,
                CustomerID AS cliente, ShipMethodID AS metodoEnvio, TotalDue AS total,
                CASE WHEN Comment='P5_DEMO' THEN 1 ELSE 0 END AS esDemo
            FROM Sales.SalesOrderHeader
            WHERE (?='' OR SalesOrderNumber LIKE ? OR SalesOrderID=TRY_CONVERT(INT,?))
            ORDER BY SalesOrderID DESC
            """;
        model.addAttribute("pedidos", jdbc.queryForList(sql, buscar, "%"+buscar+"%", buscar));
        model.addAttribute("buscar", buscar);
        return "pedidos";
    }

    @GetMapping("/pedidos/{id}")
    public String verDetallePedido(@PathVariable int id, Model model) {
        String sqlPedido = """
            SELECT SalesOrderID AS id, SalesOrderNumber AS numero,
                CONVERT(VARCHAR(10),OrderDate,23) AS fecha, CustomerID AS cliente,
                ShipMethodID AS metodoEnvio,
                CAST(SubTotal AS DECIMAL(18,2)) AS subtotal,
                CAST(TaxAmt AS DECIMAL(18,2)) AS impuestos,
                CAST(Freight AS DECIMAL(18,2)) AS envio,
                CAST(TotalDue AS DECIMAL(18,2)) AS total,
                CASE WHEN Comment='P5_DEMO' THEN 1 ELSE 0 END AS esDemo
            FROM Sales.SalesOrderHeader WHERE SalesOrderID=?
            """;
        List<Map<String,Object>> pedidos = jdbc.queryForList(sqlPedido,id);
        if (pedidos.isEmpty()) return "redirect:/pedidos";
        model.addAttribute("pedido", pedidos.get(0));
        model.addAttribute("detalles", jdbc.queryForList("""
            SELECT d.SalesOrderDetailID AS id, d.ProductID AS productoId,
                p.Name AS producto, p.ProductNumber AS codigo,
                d.OrderQty AS cantidad,
                CAST(d.UnitPrice AS DECIMAL(18,2)) AS precioUnitario,
                CAST(d.LineTotal AS DECIMAL(18,2)) AS importe
            FROM Sales.SalesOrderDetail d JOIN Production.Product p ON p.ProductID=d.ProductID
            WHERE d.SalesOrderID=? ORDER BY d.SalesOrderDetailID
            """, id));
        return "pedido-detalle";
    }

    private void opciones(Model model) {
        model.addAttribute("clientes", service.clientes());
        model.addAttribute("transportes", service.transportes());
        model.addAttribute("productos", service.productosVendibles());
    }

    @GetMapping("/pedidos/nuevo")
    public String nuevo(Model model) {
        opciones(model);
        model.addAttribute("modoEditar", false);
        return "pedido-form";
    }

    @PostMapping("/pedidos/guardar")
    public String guardar(@RequestParam int clienteId, @RequestParam int envioId,
            @RequestParam(name="productoId") List<Integer> productoIds,
            @RequestParam(name="cantidad") List<Integer> cantidades,
            RedirectAttributes flash) {
        try {
            int id = service.crear(clienteId, envioId, productoIds, cantidades);
            flash.addFlashAttribute("mensaje", "Pedido registrado correctamente");
            return "redirect:/pedidos/"+id;
        } catch (IllegalArgumentException | DataAccessException | IllegalStateException e) {
            flash.addFlashAttribute("error", "No se pudo guardar: " + mensajeSeguro(e));
            return "redirect:/pedidos/nuevo";
        }
    }

    @GetMapping("/pedidos/{id}/editar")
    public String editar(@PathVariable int id, Model model, RedirectAttributes flash) {
        try {
            Map<String,Object> pedido = service.obtenerPedido(id);
            if (!"P5_DEMO".equals(pedido.get("comentario")) || ((Number)pedido.get("estado")).intValue()!=1) {
                flash.addFlashAttribute("error", "Solo se editan pedidos creados desde esta aplicación y en proceso");
                return "redirect:/pedidos/"+id;
            }
            opciones(model);
            model.addAttribute("pedido",pedido);
            model.addAttribute("lineas",service.detalles(id));
            model.addAttribute("modoEditar",true);
            return "pedido-form";
        } catch (IllegalArgumentException e) {
            return "redirect:/pedidos";
        }
    }

    @PostMapping("/pedidos/{id}/actualizar")
    public String actualizar(@PathVariable int id, @RequestParam int envioId,
            @RequestParam(name="productoId") List<Integer> productoIds,
            @RequestParam(name="cantidad") List<Integer> cantidades, RedirectAttributes flash) {
        try {
            service.actualizar(id, envioId, productoIds, cantidades);
            flash.addFlashAttribute("mensaje", "Pedido actualizado correctamente");
        } catch (IllegalArgumentException | DataAccessException | IllegalStateException e) {
            flash.addFlashAttribute("error", "No se pudo actualizar: " + mensajeSeguro(e));
        }
        return "redirect:/pedidos/"+id;
    }

    @PostMapping("/pedidos/{id}/eliminar")
    public String eliminar(@PathVariable int id, RedirectAttributes flash) {
        try {
            service.eliminar(id);
            flash.addFlashAttribute("mensaje", "Pedido eliminado correctamente");
        } catch (IllegalArgumentException | DataAccessException | IllegalStateException e) {
            flash.addFlashAttribute("error", "No se pudo eliminar: " + mensajeSeguro(e));
        }
        return "redirect:/pedidos";
    }

    private String mensajeSeguro(Exception e) {
        return e instanceof IllegalArgumentException ? e.getMessage()
                : "se detectó una restricción o un error de base de datos; revisa la consola";
    }
}
