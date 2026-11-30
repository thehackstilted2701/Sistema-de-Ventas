USE AdventureWorks2025;
GO
-- Solo lectura: verificar el proyecto y sus relaciones.
SELECT COUNT(*) AS Productos FROM Production.Product;
SELECT COUNT(*) AS Pedidos FROM Sales.SalesOrderHeader;
SELECT COUNT(*) AS Detalles FROM Sales.SalesOrderDetail;
SELECT COUNT(*) AS PedidosDeLaApp FROM Sales.SalesOrderHeader WHERE Comment = 'P5_DEMO';
SELECT TOP(10) SalesOrderID,SalesOrderNumber,CustomerID,OrderDate,Status,Comment,SubTotal,TaxAmt,Freight,TotalDue
FROM Sales.SalesOrderHeader ORDER BY SalesOrderID DESC;
SELECT TOP(20) d.SalesOrderID, d.SalesOrderDetailID, d.ProductID, p.Name,
 d.OrderQty, d.UnitPrice,d.UnitPriceDiscount,d.LineTotal
FROM Sales.SalesOrderDetail d
JOIN Production.Product p ON p.ProductID=d.ProductID
ORDER BY d.SalesOrderID DESC,d.SalesOrderDetailID DESC;
GO
