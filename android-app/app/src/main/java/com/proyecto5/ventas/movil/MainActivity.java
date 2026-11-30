package com.proyecto5.ventas.movil;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Cliente nativo Android solo lectura de la API de Spring Boot. */
public class MainActivity extends Activity {
    private EditText servidor,token;
    private TextView salida;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        LinearLayout layout=new LinearLayout(this);
        layout.setPadding(24,32,24,24);
        layout.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(layout);
        TextView titulo=new TextView(this);
        titulo.setText("AdventureWorks · Reportes de ventas");
        titulo.setTextSize(23);
        titulo.setTextColor(0xff183153);
        layout.addView(titulo);
        servidor=new EditText(this);
        servidor.setSingleLine(true);
        servidor.setHint("http://192.168.1.20:8080");
        servidor.setText(getPreferences(MODE_PRIVATE).getString("servidor",""));
        layout.addView(servidor);
        token=new EditText(this);
        token.setSingleLine(true);
        token.setHint("Token VENTAS_MOBILE_TOKEN");
        token.setInputType(129); // contraseña
        layout.addView(token);
        Button resumen=new Button(this);
        resumen.setText("Ver reportes");layout.addView(resumen);
        Button recomendaciones=new Button(this);
        recomendaciones.setText("Ver recomendaciones");layout.addView(recomendaciones);
        salida=new TextView(this);
        salida.setTextSize(16);
        salida.setPadding(0,22,0,32);
        salida.setText("Introduce la IP local de la computadora y el token.\nSolo funciona en una red Wi-Fi de confianza.");
        layout.addView(salida);
        resumen.setOnClickListener(v->consultar("/api/mobile/resumen"));
        recomendaciones.setOnClickListener(v->consultar("/api/mobile/recomendaciones"));
        setContentView(scroll);
    }

    private void consultar(String ruta) {
        String base=servidor.getText().toString().trim().replaceAll("/+$","");
        String clave=token.getText().toString();
        if(!base.startsWith("http://") && !base.startsWith("https://")) {
            salida.setText("Escribe una URL que empiece con http:// o https://");return;
        }
        getPreferences(MODE_PRIVATE).edit().putString("servidor",base).apply();
        salida.setText("Consultando servidor...");
        executor.execute(()->{
            HttpURLConnection con=null;
            try {
                con=(HttpURLConnection)new URL(base+ruta).openConnection();
                con.setConnectTimeout(5000);
                // Ollama puede tardar hasta 40 segundos: margen para la consulta SQL.
                con.setReadTimeout(65000);
                con.setRequestProperty("X-API-Key",clave);
                int codigo=con.getResponseCode();
                if(codigo!=200) throw new Exception("Respuesta HTTP "+codigo+
                        ". Comprueba IP, token y que el servidor está encendido.");
                StringBuilder sb=new StringBuilder();
                try(BufferedReader in=new BufferedReader(new InputStreamReader(con.getInputStream()))) {
                    String linea;while((linea=in.readLine())!=null)sb.append(linea);
                }
                JSONObject json=new JSONObject(sb.toString());
                String texto=ruta.endsWith("/resumen")?formatearResumen(json):formatearRecomendaciones(json);
                runOnUiThread(()->salida.setText(texto));
            } catch(Exception ex) {
                String error=ex.getMessage();
                runOnUiThread(()->salida.setText("Error de conexión: "+error));
            } finally {if(con!=null)con.disconnect();}
        });
    }

    private String formatearResumen(JSONObject j) {
        JSONObject k=j.optJSONObject("indicadores");
        if(k==null)return "No se encontraron indicadores";
        StringBuilder s=new StringBuilder("INDICADORES DE VENTAS\n\n");
        s.append("Ingresos de líneas: ").append(k.optString("ventas")).append("\n")
         .append("Pedidos: ").append(k.optString("pedidos")).append("\n")
         .append("Clientes: ").append(k.optString("clientes")).append("\n")
         .append("Unidades: ").append(k.optString("unidades")).append("\n\n");
        JSONArray productos=j.optJSONArray("topProductos");
        s.append("PRODUCTOS DESTACADOS\n");
        if(productos!=null) for(int i=0;i<Math.min(productos.length(),5);i++) {
            JSONObject p=productos.optJSONObject(i);
            if(p!=null)s.append(i+1).append(". ").append(p.optString("nombre"))
                       .append(": ").append(p.optString("ventas")).append("\n");
        }
        JSONArray meses=j.optJSONArray("ventasMensuales");
        s.append("\nÚLTIMOS MESES\n");
        if(meses!=null)for(int i=Math.max(0,meses.length()-6);i<meses.length();i++) {
            JSONObject m=meses.optJSONObject(i);
            if(m!=null)s.append(m.optString("nombre")).append(": ").append(m.optString("ventas")).append("\n");
        }
        return s.toString();
    }

    private String formatearRecomendaciones(JSONObject j) {
        return "ORIGEN: "+j.optString("origen")+"\nMODELO: "+j.optString("modelo")
            +"\n\n"+j.optString("texto");
    }

    @Override protected void onDestroy() {executor.shutdownNow();super.onDestroy();}
}
