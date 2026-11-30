package com.proyecto5.ventas.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ReportesService {
    private final NamedParameterJdbcTemplate named;
    private final JdbcTemplate jdbc;

    public ReportesService(NamedParameterJdbcTemplate named, JdbcTemplate jdbc) {
        this.named=named; this.jdbc=jdbc;
    }

    public record Filtros(LocalDate desde, LocalDate hasta, Integer producto,
                          Integer cliente, Integer empleado, Integer envio) {
        public Filtros {
            if (desde != null && hasta != null && desde.isAfter(hasta))
                throw new IllegalArgumentException("La fecha inicial debe ser anterior o igual a la final");
        }
    }

    private record Consulta(String fromWhere, MapSqlParameterSource params) {}

    private Consulta base(Filtros f) {
        StringBuilder sql = new StringBuilder("""
            FROM Sales.SalesOrderDetail d
            JOIN Sales.SalesOrderHeader h ON h.SalesOrderID=d.SalesOrderID
            JOIN Production.Product p ON p.ProductID=d.ProductID
            JOIN Purchasing.ShipMethod m ON m.ShipMethodID=h.ShipMethodID
            LEFT JOIN Sales.Customer c ON c.CustomerID=h.CustomerID
            LEFT JOIN Person.Person pr ON pr.BusinessEntityID=c.PersonID
            LEFT JOIN Sales.Store st ON st.BusinessEntityID=c.StoreID
            WHERE 1=1
            """);
        MapSqlParameterSource parametros = new MapSqlParameterSource();
        if (f.desde()!=null) {sql.append(" AND h.OrderDate >= :desde");parametros.addValue("desde",java.sql.Date.valueOf(f.desde()));}
        if (f.hasta()!=null) {sql.append(" AND h.OrderDate < DATEADD(day,1,:hasta)");parametros.addValue("hasta",java.sql.Date.valueOf(f.hasta()));}
        if (f.producto()!=null) {sql.append(" AND p.ProductID=:producto");parametros.addValue("producto",f.producto());}
        if (f.cliente()!=null) {sql.append(" AND h.CustomerID=:cliente");parametros.addValue("cliente",f.cliente());}
        if (f.empleado()!=null) {sql.append(" AND h.SalesPersonID=:empleado");parametros.addValue("empleado",f.empleado());}
        if (f.envio()!=null) {sql.append(" AND h.ShipMethodID=:envio");parametros.addValue("envio",f.envio());}
        // Separar los filtros dinamicos del GROUP BY / ORDER BY siguiente.
        // Sin este salto de linea, :envio y GROUP BY se unen en :envioGROUP.
        sql.append('\n');
        return new Consulta(sql.toString(), parametros);
    }

    public Map<String,Object> indicadores(Filtros f) {
        Consulta q=base(f);
        return named.queryForMap("""
            SELECT COUNT(DISTINCT h.SalesOrderID) AS pedidos,
                   COUNT(DISTINCT h.CustomerID) AS clientes,
                   COALESCE(SUM(d.OrderQty),0) AS unidades,
                   CAST(COALESCE(SUM(d.LineTotal),0) AS DECIMAL(19,2)) AS ventas
            """+q.fromWhere(),q.params());
    }

    public List<Map<String,Object>> productosTop(Filtros f) {
        Consulta q=base(f);
        return named.queryForList("""
            SELECT TOP(10) p.ProductID AS id, p.Name AS nombre,
                   SUM(d.OrderQty) AS unidades,
                   CAST(SUM(d.LineTotal) AS DECIMAL(19,2)) AS ventas
            """+q.fromWhere()+"""
            GROUP BY p.ProductID,p.Name ORDER BY SUM(d.LineTotal) DESC
            """,q.params());
    }

    public List<Map<String,Object>> meses(Filtros f) {
        Consulta q=base(f);
        return named.queryForList("""
            SELECT CONVERT(varchar(7), h.OrderDate,120) AS nombre,
                   CAST(SUM(d.LineTotal) AS DECIMAL(19,2)) AS ventas
            """+q.fromWhere()+"""
            GROUP BY CONVERT(varchar(7), h.OrderDate,120) ORDER BY nombre
            """,q.params());
    }

    public List<Map<String,Object>> envios(Filtros f) {
        Consulta q=base(f);
        return named.queryForList("""
            SELECT m.Name AS nombre, CAST(SUM(d.LineTotal) AS DECIMAL(19,2)) AS ventas
            """+q.fromWhere()+"""
            GROUP BY m.ShipMethodID,m.Name ORDER BY ventas DESC
            """,q.params());
    }

    public List<Map<String,Object>> clientesTop(Filtros f) {
        Consulta q=base(f);
        return named.queryForList("""
            SELECT TOP(10) h.CustomerID AS id,
                   COALESCE(pr.FirstName+' '+pr.LastName, st.Name,
                            CONCAT('Cliente ',h.CustomerID)) AS nombre,
                   CAST(SUM(d.LineTotal) AS DECIMAL(19,2)) AS ventas
            """ + q.fromWhere() + """
            GROUP BY h.CustomerID, pr.FirstName,pr.LastName,st.Name
            ORDER BY ventas DESC
            """,q.params());
    }

    public List<Map<String,Object>> filas(Filtros f) {
        Consulta q=base(f);
        return named.queryForList("""
            SELECT TOP(100) h.SalesOrderNumber AS pedido,
                   CONVERT(VARCHAR(10),h.OrderDate,23) AS fecha,
                   h.CustomerID AS cliente, h.SalesPersonID AS empleado,
                   m.Name AS transporte, p.Name AS producto,
                   d.OrderQty AS cantidad,
                   CAST(d.LineTotal AS DECIMAL(19,2)) AS importe
            """+q.fromWhere()+"""
            ORDER BY h.OrderDate DESC,h.SalesOrderID DESC,d.SalesOrderDetailID DESC
            """,q.params());
    }

    public List<Map<String,Object>> listaTransportes() {
        return jdbc.queryForList("SELECT ShipMethodID AS id,Name AS nombre FROM Purchasing.ShipMethod ORDER BY Name");
    }

    public List<Map<String,Object>> listaVendedores() {
        return jdbc.queryForList("""
            SELECT v.BusinessEntityID AS id,
                   COALESCE(p.FirstName+' '+p.LastName, CONCAT('Empleado ',v.BusinessEntityID)) AS nombre
            FROM Sales.SalesPerson v
            LEFT JOIN Person.Person p ON p.BusinessEntityID=v.BusinessEntityID
            ORDER BY nombre
            """);
    }

    public List<Map<String,Object>> listaProductos() {
        return jdbc.queryForList("""
            SELECT ProductID AS id,Name AS nombre FROM Production.Product
            ORDER BY Name
            """);
    }

    public List<Map<String,Object>> barras(List<Map<String,Object>> fuente) {
        BigDecimal max=BigDecimal.ZERO;
        for (Map<String,Object> dato:fuente) {
            Object v=dato.get("ventas");
            if (v instanceof Number num) {
                BigDecimal b=new BigDecimal(num.toString());
                if (b.compareTo(max)>0)max=b;
            }
        }
        List<Map<String,Object>> result=new ArrayList<>();
        for (Map<String,Object> dato:fuente) {
            Map<String,Object> fila=new HashMap<>(dato);
            BigDecimal ventas=new BigDecimal(dato.get("ventas").toString());
            int ancho=max.signum()==0?0:ventas.multiply(BigDecimal.valueOf(100))
                    .divide(max,0,java.math.RoundingMode.HALF_UP).intValue();
            fila.put("ancho",Math.min(100,Math.max(0,ancho)));
            result.add(fila);
        }
        return result;
    }
}
