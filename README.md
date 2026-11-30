# Sistema de Ventas — AdventureWorks

Aplicación web de gestión de productos y pedidos, consulta de reportes comerciales y recomendaciones basadas en información transaccional de **AdventureWorks2025**. Incluye un cliente Android de solo lectura para consultar reportes y recomendaciones mediante una API REST.

## Componentes

- **Spring Boot y Thymeleaf:** catálogo de productos, pedidos, reportes y recomendaciones.
- **SQL Server 2025:** base de datos `AdventureWorks2025` con consultas y transacciones JDBC.
- **Ollama (opcional):** recomendaciones generadas con el modelo local `llama3.2:1b`. Si no se activa, se utilizan reglas comerciales explícitas.
- **Android:** consulta remota de reportes y recomendaciones desde una red de confianza.

## Requisitos

- Windows y Java 21 para el servidor web.
- SQL Server con la base de datos `AdventureWorks2025` restaurada y acceso TCP habilitado en el puerto 1433.
- Un usuario SQL con permisos `db_datareader` y `db_datawriter` sobre esa base de datos. La configuración utiliza el usuario `ventas_app`; si se utiliza otro, actualiza el archivo de propiedades localmente.
- Android Studio, JDK 21 para Gradle y Android SDK 35 para compilar la aplicación móvil.
- Conexión a Internet durante la descarga inicial de las dependencias Maven y Gradle.

La contraseña de la base de datos se obtiene de la variable de entorno `VENTAS_DB_PASSWORD`; no se guarda en el repositorio.

## Ejecución del servidor

Abre PowerShell en la carpeta que contiene `pom.xml` y ejecuta:

```powershell
powershell -ExecutionPolicy Bypass -File .\iniciar.ps1
```

El script solicita la contraseña de SQL Server, utiliza Java 21 si encuentra la ruta configurada y habilita Ollama. Asegúrate de que SQL Server y, si corresponde, Ollama estén ejecutándose.

Dirección web local: `http://127.0.0.1:8080`.

### Rutas principales

| Ruta | Función |
| --- | --- |
| `/productos` | Consulta, registro y edición de productos; eliminación restringida. |
| `/pedidos` | Consulta y registro de pedidos, con detalle por pedido. |
| `/reportes` | Reportes con filtros combinables por fechas, producto, cliente, vendedor y envío. |
| `/reportes/exportar.csv` | Exportación de hasta 100 registros del reporte. |
| `/recomendaciones` | Análisis comercial por reglas o mediante un modelo local de IA. |
| `/api/mobile/resumen` | Resumen de ventas para la aplicación Android. |
| `/api/mobile/recomendaciones` | Recomendaciones para la aplicación Android. |

## Recomendaciones con Ollama

El script `iniciar.ps1` configura `VENTAS_IA_PROVIDER=ollama` y `VENTAS_IA_MODEL=llama3.2:1b`. Para utilizar el modelo, instala Ollama y descarga previamente:

```powershell
ollama pull llama3.2:1b
```

Si Ollama no está disponible, el backend puede mostrar recomendaciones construidas mediante reglas. Las respuestas del modelo se guardan temporalmente para reducir solicitudes repetidas.

## Aplicación Android

Abre `android-app/` en Android Studio y sincroniza Gradle. El archivo `android-app/local.properties` lo genera la instalación local de Android Studio y no debe publicarse.

El cliente solicita la URL del servidor y el token de acceso. La API utiliza la cabecera `X-API-Key`. Antes de iniciar el servidor, configura un token propio en PowerShell:

```powershell
$env:VENTAS_MOBILE_TOKEN = 'COLOCA_AQUI_UN_TOKEN_PRIVADO'
```

- **Emulador de Android Studio:** usa `http://10.0.2.2:8080` para acceder al servidor de la misma computadora.
- **Teléfono físico:** identifica la IP privada de la PC con `ipconfig` y configura `$env:VENTAS_BIND_ADDRESS='0.0.0.0'` antes de iniciar el servidor. Restringe el puerto 8080 a tu red privada.
- Si Android Studio requiere generar los ejecutables del Gradle Wrapper, ejecuta `android-app/preparar-gradle.ps1` desde esa carpeta.

El acceso móvil por HTTP está previsto únicamente para una red local de confianza; no publiques el servidor directamente en Internet.

## Reglas y consideraciones

- Los pedidos históricos de AdventureWorks son de consulta. Las operaciones de edición y eliminación están restringidas internamente a pedidos creados desde la aplicación y que cumplen los requisitos de estado.
- La eliminación de productos está restringida a códigos que comienzan por `TEST-WEB-`. Este prefijo forma parte de las validaciones del sistema y no debe cambiarse sin revisar dichas reglas.
- El cálculo del pedido utiliza una tasa estimada de impuestos del **8%** y un flete del **2.5%** del subtotal. No corresponde a un cálculo fiscal real.
- Los reportes de ingresos suman `SalesOrderDetail.LineTotal`, sin impuestos ni flete.
- El proyecto utiliza configuración local de SQL Server, incluido `trustServerCertificate=true`. No implementa autenticación de usuarios para los formularios administrativos ni protección CSRF completa. No expongas esa interfaz a Internet.
- Para cualquier modificación de pedidos, trabaja con respaldos de la base de datos: las tablas originales de AdventureWorks contienen restricciones y desencadenadores.

## Organización

```text
android-app/              Aplicación móvil Android
src/main/java/            Controladores, servicios y configuración del servidor
src/main/resources/       Configuración, plantillas y estilos
src/test/                 Pruebas del servidor
sql/comprobaciones.sql    Consultas SQL de comprobación
iniciar.ps1               Inicio local del servidor
```

El archivo `.env.example` documenta las variables de entorno necesarias. No añadas archivos `.env`, credenciales, bases de datos locales, carpetas de compilación ni configuraciones personales al repositorio público.
