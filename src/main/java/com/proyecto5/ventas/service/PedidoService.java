package com.proyecto5.ventas.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestión de pedidos nuevos con protección de los registros históricos. */
@Service
public class PedidoService {
    private final JdbcTemplate jdbc;
    private static final String MARCA = "P5_DEMO";

    public PedidoService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String,Object>> clientes() {
        return jdbc.queryForList("""
            SELECT TOP(80) c.CustomerID AS id,
                   COALESCE(p.FirstName + ' ' + p.LastName, s.Name,
                     CONCAT('Cliente ', c.CustomerID)) AS nombre
            FROM Sales.Customer c
            LEFT JOIN Person.Person p ON p.BusinessEntityID=c.PersonID
            LEFT JOIN Sales.Store s ON s.BusinessEntityID=c.StoreID
            WHERE EXISTS (SELECT 1 FROM Sales.SalesOrderHeader h WHERE h.CustomerID=c.CustomerID)
            ORDER BY c.CustomerID DESC
            """);
    }

    public List<Map<String,Object>> transportes() {
        return jdbc.queryForList("""
            SELECT ShipMethodID AS id, Name AS nombre
            FROM Purchasing.ShipMethod ORDER BY Name
            """);
    }

    public List<Map<String,Object>> productosVendibles() {
        return jdbc.queryForList("""
            SELECT p.ProductID AS id, p.ProductNumber AS codigo, p.Name AS nombre,
                   p.ListPrice AS precio
            FROM Production.Product p
            WHERE p.ListPrice > 0 AND EXISTS (
                SELECT 1 FROM Sales.SpecialOfferProduct sp
                WHERE sp.ProductID=p.ProductID AND sp.SpecialOfferID=1)
            ORDER BY p.Name, p.ProductID
            """);
    }

    public Map<String,Object> obtenerPedido(int id) {
        List<Map<String,Object>> result = jdbc.queryForList("""
            SELECT SalesOrderID AS id, SalesOrderNumber AS numero,
                   CustomerID AS clienteId, ShipMethodID AS envioId,
                   Comment AS comentario, Status AS estado,
                   CAST(SubTotal AS DECIMAL(19,4)) AS subtotal,
                   CAST(TaxAmt AS DECIMAL(19,4)) AS impuestos,
                   CAST(Freight AS DECIMAL(19,4)) AS flete,
                   CAST(TotalDue AS DECIMAL(19,4)) AS total
            FROM Sales.SalesOrderHeader WHERE SalesOrderID=?
            """, id);
        if (result.isEmpty()) throw new IllegalArgumentException("El pedido no existe");
        return result.get(0);
    }

    public List<Map<String,Object>> detalles(int id) {
        return jdbc.queryForList("""
            SELECT d.SalesOrderDetailID AS id, d.ProductID AS productoId,
                   p.Name AS nombre, d.OrderQty AS cantidad,
                   CAST(d.UnitPrice AS DECIMAL(19,4)) AS precio,
                   CAST(d.LineTotal AS DECIMAL(19,4)) AS importe
            FROM Sales.SalesOrderDetail d
            JOIN Production.Product p ON p.ProductID=d.ProductID
            WHERE d.SalesOrderID=? ORDER BY d.SalesOrderDetailID
            """, id);
    }

    private record Linea(int producto, int cantidad, BigDecimal precio) {}

    private List<Linea> validarLineas(List<Integer> ids, List<Integer> cantidades) {
        if (ids == null || cantidades == null || ids.isEmpty()
                || ids.size() != cantidades.size() || ids.size() > 15) {
            throw new IllegalArgumentException("Introduce entre 1 y 15 líneas de productos");
        }
        List<Linea> lista = new ArrayList<>();
        for (int i=0; i<ids.size(); i++) {
            Integer productId = ids.get(i);
            Integer cantidad = cantidades.get(i);
            if (productId == null || productId < 1 || cantidad == null || cantidad < 1 || cantidad > 1000)
                throw new IllegalArgumentException("Producto o cantidad incorrectos");
            List<BigDecimal> precios = jdbc.query("""
                SELECT p.ListPrice FROM Production.Product p
                WHERE p.ProductID=? AND p.ListPrice>0 AND EXISTS (
                    SELECT 1 FROM Sales.SpecialOfferProduct sp
                    WHERE sp.ProductID=p.ProductID AND sp.SpecialOfferID=1)
                """, (rs, rowNum) -> rs.getBigDecimal(1), productId);
            if (precios.isEmpty())
                throw new IllegalArgumentException("El producto " + productId + " no tiene precio/oferta válida");
            lista.add(new Linea(productId, cantidad, precios.get(0)));
        }
        return lista;
    }

    private int[] direccionDeCliente(int clienteId) {
        List<Map<String,Object>> historial = jdbc.queryForList("""
            SELECT TOP(1) h.BillToAddressID AS factura, h.ShipToAddressID AS envio
            FROM Sales.SalesOrderHeader h WHERE h.CustomerID=?
            ORDER BY h.SalesOrderID DESC
            """, clienteId);
        if (historial.isEmpty()) {
            throw new IllegalArgumentException("El cliente debe tener un pedido previo con direcciones válidas");
        }
        return new int[]{((Number)historial.get(0).get("factura")).intValue(),
                         ((Number)historial.get(0).get("envio")).intValue()};
    }

    private void validarEnvio(int envioId) {
        Integer total = jdbc.queryForObject(
            "SELECT COUNT(*) FROM Purchasing.ShipMethod WHERE ShipMethodID=?", Integer.class, envioId);
        if (total == null || total == 0) throw new IllegalArgumentException("Método de envío no válido");
    }

    private void reemplazarDetalles(int pedidoId, List<Linea> lineas) {
        // El trigger de AdventureWorks recalcula SubTotal al INSERT de cada detalle.
        for (Linea l : lineas) {
            jdbc.update("""
                INSERT INTO Sales.SalesOrderDetail
                    (SalesOrderID, OrderQty, ProductID, SpecialOfferID, UnitPrice, UnitPriceDiscount)
                VALUES (?, ?, ?, 1, ?, 0)
                """, pedidoId, l.cantidad(), l.producto(), l.precio());
        }
        Integer total = jdbc.queryForObject(
            "SELECT COUNT(*) FROM Sales.SalesOrderDetail WHERE SalesOrderID=?", Integer.class, pedidoId);
        if (total == null || total != lineas.size())
            throw new IllegalStateException("No se guardaron todos los detalles");
        // Tasas pedagógicas: 8% impuesto y 2.5% transporte; NO equivalen a una tarifa fiscal oficial.
        jdbc.update("""
            UPDATE Sales.SalesOrderHeader
            SET TaxAmt=ROUND(SubTotal*0.08,4), Freight=ROUND(SubTotal*0.025,4)
            WHERE SalesOrderID=?
            """, pedidoId);
    }

    @Transactional(rollbackFor=Exception.class)
    public int crear(int clienteId, int envioId, List<Integer> productoIds, List<Integer> cantidades) {
        validarEnvio(envioId);
        int[] direcciones = direccionDeCliente(clienteId);
        List<Linea> lineas = validarLineas(productoIds, cantidades);
        Integer id = jdbc.queryForObject("""
            INSERT INTO Sales.SalesOrderHeader
                (CustomerID, BillToAddressID, ShipToAddressID, ShipMethodID,
                 DueDate, OnlineOrderFlag, Comment)
            OUTPUT INSERTED.SalesOrderID
            VALUES (?, ?, ?, ?, DATEADD(DAY, 12, GETDATE()), 1, ?)
            """, Integer.class, clienteId, direcciones[0], direcciones[1], envioId, MARCA);
        if (id == null) throw new IllegalStateException("SQL Server no devolvió el identificador del pedido");
        reemplazarDetalles(id, lineas);
        return id;
    }

    private void exigirDemo(int pedidoId) {
        List<String> marcas = jdbc.query("""
            SELECT Comment FROM Sales.SalesOrderHeader
            WHERE SalesOrderID=? AND Status=1
            """, (rs,i) -> rs.getString(1), pedidoId);
        if (marcas.isEmpty() || !MARCA.equals(marcas.get(0)))
            throw new IllegalArgumentException("Solo se pueden modificar pedidos creados desde esta aplicación");
    }

    @Transactional(rollbackFor=Exception.class)
    public void actualizar(int pedidoId, int envioId, List<Integer> productoIds, List<Integer> cantidades) {
        exigirDemo(pedidoId);
        validarEnvio(envioId);
        List<Linea> lineas = validarLineas(productoIds, cantidades);
        jdbc.update("UPDATE Sales.SalesOrderHeader SET ShipMethodID=? WHERE SalesOrderID=?", envioId, pedidoId);
        jdbc.update("DELETE FROM Sales.SalesOrderDetail WHERE SalesOrderID=?", pedidoId);
        reemplazarDetalles(pedidoId, lineas);
    }

    @Transactional(rollbackFor=Exception.class)
    public void eliminar(int pedidoId) {
        exigirDemo(pedidoId);
        // La FK de SalesOrderDetail permite CASCADE; seguimos usando transacción.
        int affected = jdbc.update("DELETE FROM Sales.SalesOrderHeader WHERE SalesOrderID=? AND Comment=? AND Status=1",
                                  pedidoId, MARCA);
        if (affected != 1) throw new IllegalStateException("No se pudo eliminar el pedido");
    }
}
