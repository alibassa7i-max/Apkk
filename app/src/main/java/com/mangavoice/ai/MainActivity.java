package com.mangavoice.ai;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.graphics.Color;
import android.widget.*;
import android.view.View;

public class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences p = getSharedPreferences("reader", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(1);
        int pad=(int)(22*getResources().getDisplayMetrics().density); layout.setPadding(pad,pad,pad,pad);
        layout.setBackgroundColor(Color.rgb(19,23,35)); scroll.addView(layout); setContentView(scroll);
        addText(layout,"MangaVoice AI",30); addText(layout,"Prototype • Lecture de mangas à voix haute",16);
        addText(layout,"1. Autorise le service d’accessibilité uniquement si tu souhaites utiliser la lecture automatique. Il peut capturer l’écran et effectuer des gestes ; le code limite ces opérations au lecteur Mihon et ne stocke aucune capture.\n\n2. Ouvre une page entière dans Mihon, masque ses menus et appuie sur Lire.\n\n3. Appuie sur Stop ou quitte le lecteur pour arrêter.",16);
        Button access=new Button(this); access.setText("Paramètres d’accessibilité"); layout.addView(access); access.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addText(layout,"Sens des pages",18);
        Spinner direction=new Spinner(this); direction.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Manga : droite vers gauche","Gauche vers droite","Vertical : page entière"})); direction.setSelection(p.getInt("direction",0)); layout.addView(direction); direction.setOnItemSelectedListener(listener(i->p.edit().putInt("direction",i).apply()));
        addText(layout,"Langue du texte (pas de traduction)",18);
        Spinner language=new Spinner(this); language.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Français","Anglais"})); language.setSelection(p.getInt("language",0)); layout.addView(language); language.setOnItemSelectedListener(listener(i->p.edit().putInt("language",i).apply()));
        addText(layout,"Vitesse de la voix",18);
        SeekBar speed=new SeekBar(this); speed.setMax(8); speed.setProgress(p.getInt("speed",3)); layout.addView(speed); TextView rate=addText(layout,String.format(java.util.Locale.FRANCE,"%.1f ×",0.7+speed.getProgress()*0.1),15);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){p.edit().putInt("speed",n).apply();rate.setText(String.format(java.util.Locale.FRANCE,"%.1f ×",0.7+n*0.1));} public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}});
        Button open=new Button(this);open.setText("Ouvrir Mihon");layout.addView(open);open.setOnClickListener(v->{Intent i=getPackageManager().getLaunchIntentForPackage("app.mihon");if(i==null)i=getPackageManager().getLaunchIntentForPackage("app.mihon.foss");if(i!=null)startActivity(i);else Toast.makeText(this,"Mihon introuvable",Toast.LENGTH_LONG).show();});
        addText(layout,"Une voix hors ligne doit être installée dans les paramètres de synthèse vocale Android. Utilise une page entière, pas un défilement webtoon continu. L’ordre des bulles est approximatif.",14);
    }
    private TextView addText(LinearLayout l,String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextColor(Color.WHITE);v.setTextSize(size);v.setPadding(0,12,0,12);l.addView(v);return v;}
    interface Selection {void choose(int i);}
    private AdapterView.OnItemSelectedListener listener(Selection s){return new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int pos,long id){s.choose(pos);}public void onNothingSelected(AdapterView<?> a){}};}
}
