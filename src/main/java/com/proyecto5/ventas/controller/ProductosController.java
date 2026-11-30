
package com.proyecto5.ventas.controller;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.sql.Date;

import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.PathVariable;


@Controller
public class ProductosController {

    private final JdbcTemplate jdbcTemplate;

    private static final int POR_PAGINA = 20;

    public ProductosController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/productos")
    public String listarProductos(
            @RequestParam(defaultValue = "") String buscar,
            @RequestParam(defaultValue = "1") int pagina,
            Model model) {

        buscar = buscar.trim();

        String filtro = """
            WHERE Name LIKE ?
               OR ProductNumber LIKE ?
               OR ProductID = TRY_CONVERT(INT, ?)
            """;

        String texto = "%" + buscar + "%";

        // Contar productos que coinciden
        Integer total = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM Production.Product " + filtro,
            Integer.class,
            texto, texto, buscar
        );

        int totalProductos = total != null ? total : 0;

        // Calcular las paginas disponibles
        int totalPaginas = Math.max(
            1,
            (totalProductos + POR_PAGINA - 1) / POR_PAGINA
        );

        pagina = Math.max(1, Math.min(pagina, totalPaginas));

        int desplazamiento = (pagina - 1) * POR_PAGINA;

        // Obtener solamente los productos de esta pagina
        String sql = """
            SELECT
                ProductID AS id,
                Name AS nombre,
                ProductNumber AS codigo,
                ListPrice AS precio
            FROM Production.Product
            """ + filtro + """
            ORDER BY ProductID
            OFFSET ? ROWS
            FETCH NEXT ? ROWS ONLY
            """;

        List<Map<String, Object>> productos =
            jdbcTemplate.queryForList(
                sql,
                texto,
                texto,
                buscar,
                desplazamiento,
                POR_PAGINA
            );

        model.addAttribute("productos", productos);
        model.addAttribute("buscar", buscar);
        model.addAttribute("pagina", pagina);
        model.addAttribute("totalPaginas", totalPaginas);
        model.addAttribute("totalProductos", totalProductos);

        return "productos";
    }

@GetMapping("/productos/nuevo")
public String nuevoProducto() {
    return "producto-form";
}

@PostMapping("/productos/guardar")
public String guardarProducto(
        @RequestParam String nombre,
        @RequestParam String codigo,
        @RequestParam int stockSeguridad,
        @RequestParam int puntoReorden,
        @RequestParam BigDecimal costo,
        @RequestParam BigDecimal precio,
        @RequestParam int diasFabricacion,
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate fechaVenta,
        Model model,
        RedirectAttributes redirectAttributes) {

    nombre = nombre.trim();
    codigo = codigo.trim();

    // Validaciones antes de guardar
    if (nombre.isBlank() || nombre.length() > 50
            || codigo.isBlank() || codigo.length() > 25
            || stockSeguridad < 1 || stockSeguridad > 32767
            || puntoReorden < 1 || puntoReorden > 32767
            || costo.signum() < 0
            || precio.signum() < 0
            || diasFabricacion < 0
            || fechaVenta.isBefore(LocalDate.of(1753, 1, 1))) {

        model.addAttribute("error",
                "Revisa los datos del producto. "
                + "Todos los campos deben tener valores válidos.");

        return "producto-form";
    }

    String sql = """
        INSERT INTO Production.Product (
            Name,
            ProductNumber,
            SafetyStockLevel,
            ReorderPoint,
            StandardCost,
            ListPrice,
            DaysToManufacture,
            SellStartDate
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;

    try {
        jdbcTemplate.update(
            sql,
            nombre,
            codigo,
            stockSeguridad,
            puntoReorden,
            costo,
            precio,
            diasFabricacion,
            Date.valueOf(fechaVenta)
        );

    } catch (DataAccessException ex) {

        model.addAttribute("error",
                "No se pudo guardar el producto. "
                + "Comprueba que el código no exista "
                + "y que los datos sean válidos.");

        return "producto-form";
    }

    redirectAttributes.addFlashAttribute(
        "mensaje",
        "Producto registrado correctamente."
    );

    return "redirect:/productos";
}

@GetMapping("/productos/editar/{id}")
public String editarProducto(
        @PathVariable int id,
        Model model) {

    String sql = """
        SELECT
            ProductID AS id,
            Name AS nombre,
            ProductNumber AS codigo,
            SafetyStockLevel AS stockSeguridad,
            ReorderPoint AS puntoReorden,
            StandardCost AS costo,
            ListPrice AS precio,
            DaysToManufacture AS diasFabricacion,
            CONVERT(VARCHAR(10), SellStartDate, 23)
                AS fechaVenta
        FROM Production.Product
        WHERE ProductID = ?
        """;

    List<Map<String, Object>> resultados =
            jdbcTemplate.queryForList(sql, id);

    if (resultados.isEmpty()) {
        return "redirect:/productos";
    }

    model.addAttribute("producto", resultados.get(0));

    return "producto-editar";
}

@PostMapping("/productos/actualizar/{id}")
public String actualizarProducto(
        @PathVariable int id,
        @RequestParam String nombre,
        @RequestParam String codigo,
        @RequestParam int stockSeguridad,
        @RequestParam int puntoReorden,
        @RequestParam BigDecimal costo,
        @RequestParam BigDecimal precio,
        @RequestParam int diasFabricacion,
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate fechaVenta,
        RedirectAttributes redirectAttributes) {

    nombre = nombre.trim();
    codigo = codigo.trim();

    // Validar la informacion recibida
    if (nombre.isBlank() || nombre.length() > 50
            || codigo.isBlank() || codigo.length() > 25
            || stockSeguridad < 1 || stockSeguridad > 32767
            || puntoReorden < 1 || puntoReorden > 32767
            || costo.signum() < 0 || precio.signum() < 0
            || costo.scale() > 4 || precio.scale() > 4
            || diasFabricacion < 0
            || fechaVenta.isBefore(LocalDate.of(1753, 1, 1))) {

        redirectAttributes.addFlashAttribute(
                "error", "Los datos del producto no son validos.");

        return "redirect:/productos/editar/" + id;
    }

    String sql = """
        UPDATE Production.Product
        SET
            Name = ?,
            ProductNumber = ?,
            SafetyStockLevel = ?,
            ReorderPoint = ?,
            StandardCost = ?,
            ListPrice = ?,
            DaysToManufacture = ?,
            SellStartDate = ?,
            ModifiedDate = GETDATE()
        WHERE ProductID = ?
        """;

    try {
        int filas = jdbcTemplate.update(
                sql,
                nombre,
                codigo,
                stockSeguridad,
                puntoReorden,
                costo,
                precio,
                diasFabricacion,
                Date.valueOf(fechaVenta),
                id
        );

        if (filas == 0) {
            redirectAttributes.addFlashAttribute(
                    "error", "El producto ya no existe.");

            return "redirect:/productos";
        }

        redirectAttributes.addFlashAttribute(
                "mensaje", "Producto actualizado correctamente.");

        redirectAttributes.addAttribute("buscar", codigo);

        return "redirect:/productos";

    } catch (DataAccessException ex) {

        redirectAttributes.addFlashAttribute(
                "error",
                "No se pudo actualizar. Revisa el codigo "
                + "del producto y los valores introducidos.");

        return "redirect:/productos/editar/" + id;
    }
}

@PostMapping("/productos/eliminar/{id}")
public String eliminarProducto(
        @PathVariable int id,
        RedirectAttributes redirectAttributes) {

    String sql = """
        DELETE FROM Production.Product
        WHERE ProductID = ?
          AND ProductNumber LIKE 'TEST-WEB-%'
        """;

    try {
        int filas = jdbcTemplate.update(sql, id);

        if (filas > 0) {
            redirectAttributes.addFlashAttribute(
                "mensaje",
                "Producto eliminado correctamente."
            );
        } else {
            redirectAttributes.addFlashAttribute(
                "error",
                "No se puede eliminar este producto. "
                + "Este producto no se puede eliminar desde la aplicación."
            );
        }

    } catch (DataAccessException ex) {
        redirectAttributes.addFlashAttribute(
            "error",
            "No se pudo eliminar el producto. "
            + "Es posible que tenga registros relacionados."
        );
    }

    return "redirect:/productos";
}

}
