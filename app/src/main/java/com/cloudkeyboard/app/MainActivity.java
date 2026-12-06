package com.cloudkeyboard.app;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.*;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
 private WebView web;
 private EditText url;
 private String sender, loadedHost;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private Button button(String label,Runnable click){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->click.run());return b;}
 private void msg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 private boolean secure(Uri u){return u!=null&&"https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  try(InputStream in=getAssets().open("send.js")){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);sender=out.toString("UTF-8").trim();}catch(Exception ex){msg("Script clavier indisponible.");finish();return;}
  getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(19,27,42));
  LinearLayout nav=new LinearLayout(this);nav.setPadding(dp(5),dp(4),dp(5),0);
  url=new EditText(this);url.setSingleLine(true);url.setSaveEnabled(false);url.setTextColor(Color.WHITE);url.setHintTextColor(0xffbcc8db);url.setHint("Lien HTTPS de la console");url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
  nav.addView(url,new LinearLayout.LayoutParams(0,dp(48),1));nav.addView(button("Ouvrir",this::open));root.addView(nav);
  LinearLayout tools=new LinearLayout(this);tools.addView(button("Clavier",this::keyboard),new LinearLayout.LayoutParams(0,dp(48),2));tools.addView(button("Tab",()->send("","Tab")),new LinearLayout.LayoutParams(0,dp(48),1));tools.addView(button("⌫",()->send("","Backspace")),new LinearLayout.LayoutParams(0,dp(48),1));tools.addView(button("Entrée",()->send("","Enter")),new LinearLayout.LayoutParams(0,dp(48),1));root.addView(tools);
  web=new WebView(this);web.setBackgroundColor(Color.rgb(34,34,34));web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setSaveFormData(false);web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);web.getSettings().setSupportZoom(true);web.getSettings().setBuiltInZoomControls(true);web.getSettings().setDisplayZoomControls(false);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return !secure(request.getUrl());}
   @Override public void onPageStarted(WebView view,String address,android.graphics.Bitmap icon){if(!secure(Uri.parse(address)))view.stopLoading();}
  });
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);url.setOnEditorActionListener((v,id,event)->{open();return true;});
 }
 private void open(){String link=url.getText().toString().trim();if(!link.contains("://"))link="https://"+link;Uri u=Uri.parse(link);if(!secure(u)){msg("Utilise un lien HTTPS valide.");return;}loadedHost=u.getHost();url.setText("");web.loadUrl(link);web.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(url.getWindowToken(),0);}
 private boolean ready(){Uri current=Uri.parse(web.getUrl()==null?"":web.getUrl());if(!secure(current)||loadedHost==null||!loadedHost.equalsIgnoreCase(current.getHost())){msg("Ouvre d’abord le lien HTTPS direct de la console.");return false;}return true;}
 private void keyboard(){
  if(!ready())return;
  EditText field=new EditText(this);field.setSingleLine(true);field.setSaveEnabled(false);field.setHint("Texte à transmettre");field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  LinearLayout panel=new LinearLayout(this);panel.setPadding(dp(20),dp(8),dp(20),dp(8));panel.addView(field,new LinearLayout.LayoutParams(-1,-2));
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Clavier du serveur").setMessage("Sélectionne d’abord le champ sur Windows. Le texte sera transmis au serveur sélectionné.").setView(panel).setNegativeButton("Annuler",(a,b)->field.setText("")).setPositiveButton("Envoyer",(a,b)->{String s=field.getText().toString();field.setText("");if(!s.isEmpty())send(s,"");}).create();
  d.setOnDismissListener(x->field.setText(""));d.show();field.requestFocus();if(d.getWindow()!=null)d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  field.postDelayed(()->{if(d.isShowing())((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);},150);
 }
 private void send(String text,String special){if(!ready())return;web.evaluateJavascript(sender+"("+JSONObject.quote(text)+","+JSONObject.quote(special)+")",result->{if(!"true".equals(result))msg("Console noVNC non détectée. Vérifie que Windows est connecté.");});}
 @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
 @Override protected void onDestroy(){if(web!=null)web.destroy();super.onDestroy();}
}
