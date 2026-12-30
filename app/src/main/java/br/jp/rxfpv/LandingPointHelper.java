package br.jp.rxfpv;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Local operator landing reference. GPS of phone only; has no connection to the aircraft. */
final class LandingPointHelper {
    static final int PERMISSION_REQUEST=42;
    final MainActivity a;final LocationManager lm;final SharedPreferences prefs;
    LocationListener listener;Runnable timeout;AlertDialog waiting;
    Location best;
    boolean requestPending;
    LandingPointHelper(MainActivity a){
        this.a=a;lm=(LocationManager)a.getSystemService(Context.LOCATION_SERVICE);
        prefs=a.getSharedPreferences("landing_reference",Context.MODE_PRIVATE);
    }
    String description(){
        if(!prefs.contains("time"))return "Nenhum ponto salvo.";
        try{
            double lat=Double.longBitsToDouble(prefs.getLong("lat",0)),lon=Double.longBitsToDouble(prefs.getLong("lon",0));
            return String.format(Locale.forLanguageTag("pt-BR"),"Latitude: %.6f\nLongitude: %.6f\nPrecisão estimada: ±%.1f m\nDefinido em: %s",lat,lon,prefs.getFloat("accuracy",0),DateFormat.getDateTimeInstance().format(new Date(prefs.getLong("time",0))));
        }catch(ClassCastException ex){return "Ponto não disponível";}
    }
    void show(){
        if(a.destroyed)return;
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("Referência de pouso")
            .setMessage(description()+"\n\nMarque a posição do CELULAR estando no local desejado. Este ponto fica salvo somente no aplicativo. Não altera o ponto de retorno do drone, não guia a aeronave e não inicia pouso.")
            .setPositiveButton("Definir aqui (GPS)",(d,w)->request())
            .setNegativeButton("Fechar",null);
        if(prefs.contains("time"))b.setNeutralButton("Apagar ponto",(d,w)->{
            prefs.edit().clear().apply();Toast.makeText(a,"Ponto local apagado",Toast.LENGTH_SHORT).show();
        });
        b.show();
    }
    void request(){
        if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPending=true;a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},PERMISSION_REQUEST);return;
        }
        startFix();
    }
    void permissionResult(int[] results){
        boolean pending=requestPending;requestPending=false;
        if(!pending||a.destroyed)return;
        if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED){
            a.ui.post(()->{if(!a.destroyed)startFix();});
        }else Toast.makeText(a,"Ative a localização precisa para definir um ponto.",Toast.LENGTH_LONG).show();
    }
    void startFix(){
        cancelFix();
        try{
            if(lm==null||!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                new AlertDialog.Builder(a).setTitle("GPS indisponível").setMessage("Ative a localização do celular e tente novamente. Não será usado um ponto estimado pela rede.")
                    .setPositiveButton("OK",null).show();return;
            }
            best=null;
            waiting=new AlertDialog.Builder(a).setTitle("Buscando GPS do celular")
                .setMessage("Aguarde uma posição recente. Em áreas cobertas o GPS pode demorar.").setNegativeButton("Cancelar",(d,w)->cancelFix()).create();
            waiting.setOnCancelListener(d->cancelFix());waiting.show();
            listener=new LocationListener(){
                @Override public void onLocationChanged(Location fix){
                    if(!valid(fix))return;
                    if(best==null||fix.getAccuracy()<best.getAccuracy())best=new Location(fix);
                    if(fix.getAccuracy()<=20f)finishFix();
                }
                @Override public void onProviderDisabled(String provider){finishFix();}
                @Override public void onProviderEnabled(String provider){}
                @Override public void onStatusChanged(String provider,int status,Bundle extras){}
            };
            if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
                cancelFix();Toast.makeText(a,"Localização precisa indisponível",Toast.LENGTH_SHORT).show();return;
            }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,listener,Looper.getMainLooper());
            timeout=this::finishFix;a.ui.postDelayed(timeout,25000);
        }catch(RuntimeException ex){cancelFix();Toast.makeText(a,"Não foi possível acessar o GPS",Toast.LENGTH_LONG).show();}
    }
    static boolean valid(Location l){
        if(l==null||!l.hasAccuracy()||!Float.isFinite(l.getAccuracy())||l.getAccuracy()<=0||!Double.isFinite(l.getLatitude())||!Double.isFinite(l.getLongitude()))return false;
        long elapsed=SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos();
        return elapsed>=0&&elapsed<30_000_000_000L&&Math.abs(l.getLatitude())<=90&&Math.abs(l.getLongitude())<=180;
    }
    void finishFix(){
        Location fix=best;cancelFix();
        if(a.destroyed)return;
        if(!valid(fix)){Toast.makeText(a,"Sem posição GPS recente. Tente em local aberto.",Toast.LENGTH_LONG).show();return;}
        String coords=String.format(Locale.forLanguageTag("pt-BR"),"Latitude %.6f\nLongitude %.6f\nPrecisão estimada ±%.1f m",fix.getLatitude(),fix.getLongitude(),fix.getAccuracy());
        new AlertDialog.Builder(a).setTitle("Salvar referência local?")
            .setMessage(coords+(fix.getAccuracy()>20?"\nA precisão está baixa; prefira obter um ponto melhor.":"")+"\nConfirme que o celular está no local de pouso desejado. Nenhuma coordenada será enviada ao drone.")
            .setPositiveButton("Salvar ponto",(d,w)->{
                prefs.edit().putLong("lat",Double.doubleToLongBits(fix.getLatitude())).putLong("lon",Double.doubleToLongBits(fix.getLongitude()))
                    .putFloat("accuracy",fix.getAccuracy()).putLong("time",fix.getTime()>0?fix.getTime():System.currentTimeMillis()).apply();
                Toast.makeText(a,"Referência de pouso salva no celular",Toast.LENGTH_LONG).show();
            }).setNegativeButton("Cancelar",null).show();
    }
    void cancelFix(){
        if(timeout!=null){a.ui.removeCallbacks(timeout);timeout=null;}
        if(listener!=null){try{lm.removeUpdates(listener);}catch(RuntimeException ignored){}listener=null;}
        if(waiting!=null){waiting.dismiss();waiting=null;}
        best=null;
    }
}
