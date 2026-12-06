package com.mangavoice.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.speech.tts.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.*;

public class ReaderService extends AccessibilityService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextRecognizer ocr; private TextToSpeech tts; private boolean voiceReady, inReader, running;
    private Button overlay; private WindowManager windows; private SharedPreferences prefs;
    private int token, width, height; private Long lastHash; private int repeats;
    private boolean isMihon(CharSequence name) { return name!=null && (name.toString().equals("app.mihon") || name.toString().equals("app.mihon.foss")); }
    @Override protected void onServiceConnected(){
        prefs=getSharedPreferences("reader",MODE_PRIVATE);windows=(WindowManager)getSystemService(WINDOW_SERVICE);
        ocr=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        tts=new TextToSpeech(this,status->main.post(()->voiceReady=status==TextToSpeech.SUCCESS));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){main.post(()->{if(id.equals("page-"+token)&&safe(token))turn(token);});}
            public void onError(String id){main.post(()->{if(id.equals("page-"+token)||id.startsWith("chunk-"+token+"-"))fail("Erreur de synthèse vocale.");});}
        });
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            CharSequence p=e.getPackageName(), c=e.getClassName();
            if(p!=null&&p.toString().equals(getPackageName()))return;
            if(isMihon(p)&&c!=null&&c.toString().endsWith("ReaderActivity")){inReader=true;show();}
            else if(!isMihon(p)||(c!=null&&c.toString().endsWith("Activity"))){inReader=false;stop();hide();}
        }
        if(inReader&&!foreground()){inReader=false;stop();hide();}
    }
    private boolean foreground(){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return false;
        try{return isMihon(root.getPackageName());}finally{root.recycle();}
    }
    private boolean safe(int id){return running&&id==token&&inReader&&foreground();}
    private void show(){
        if(overlay!=null||windows==null)return;
        overlay=new Button(this);overlay.setText(running?"Stop":"▶ Lire");overlay.setTextSize(13);overlay.setAllCaps(false);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.RIGHT;lp.y=32;lp.x=6;
        overlay.setOnClickListener(v->{if(running)stop();else start();});
        try{windows.addView(overlay,lp);}catch(RuntimeException ex){overlay=null;}
    }
    private void hide(){if(overlay!=null){try{windows.removeView(overlay);}catch(RuntimeException ignored){}overlay=null;}}
    private void start(){
        if(!inReader||!foreground())return;
        if(!voiceReady||tts==null){fail("Voix Android indisponible.");return;}
        Locale lang=prefs.getInt("language",0)==0?Locale.FRANCE:Locale.US;
        Voice best=null; Set<Voice> voices=tts.getVoices();
        if(voices!=null)for(Voice v:voices)if(!v.isNetworkConnectionRequired()&&v.getLocale().getLanguage().equals(lang.getLanguage())&&(best==null||v.getLocale().equals(lang)&&!best.getLocale().equals(lang)))best=v;
        if(best==null||tts.setVoice(best)!=TextToSpeech.SUCCESS){fail("Installe une voix hors ligne dans les paramètres Android.");return;}
        tts.setSpeechRate(0.7f+prefs.getInt("speed",3)*0.1f);
        running=true;lastHash=null;repeats=0;token++;if(overlay!=null)overlay.setText("Stop");capture(token);
    }
    private void stop(){running=false;token++;if(tts!=null)tts.stop();if(overlay!=null){overlay.setVisibility(View.VISIBLE);overlay.setText("▶ Lire");}}
    private void fail(String text){stop();Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private void capture(int id){
        if(!safe(id)){if(id==token)stop();return;}
        if(overlay!=null)overlay.setVisibility(View.INVISIBLE);
        main.postDelayed(()->{
            if(!safe(id)){if(id==token)stop();return;}
            takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
                @Override public void onSuccess(ScreenshotResult result){
                    HardwareBuffer buf=result.getHardwareBuffer();Bitmap hw=null,copy=null;
                    try {if(safe(id)){hw=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());if(hw!=null)copy=hw.copy(Bitmap.Config.ARGB_8888,false);}}finally{if(hw!=null)hw.recycle();buf.close();}
                    if(overlay!=null)overlay.setVisibility(View.VISIBLE);
                    if(!safe(id)){if(copy!=null)copy.recycle();if(id==token)stop();return;}
                    if(copy==null){fail("Capture indisponible.");return;}
                    read(copy,id);
                }
                @Override public void onFailure(int error){if(id==token)fail("Capture refusée ou indisponible ("+error+").");}
            });
        },220);
    }
    private void read(Bitmap screen,int id){
        width=screen.getWidth();height=screen.getHeight();
        int top=(int)(height*0.045),bottom=(int)(height*0.94);
        Bitmap page=Bitmap.createBitmap(screen,0,top,width,bottom-top);if(page!=screen)screen.recycle();
        long hash=1469598103934665603L;
        for(int y=0;y<page.getHeight();y+=Math.max(1,page.getHeight()/32))for(int x=0;x<page.getWidth();x+=Math.max(1,page.getWidth()/24))hash=(hash^(page.getPixel(x,y)&0x00ffffff))*1099511628211L;
        if(lastHash!=null&&lastHash==hash){page.recycle();if(++repeats>2)fail("La page n’a pas changé. Tourne-la manuellement puis relance.");else main.postDelayed(()->capture(id),1100);return;}
        repeats=0;lastHash=hash;
        ocr.process(InputImage.fromBitmap(page,0)).addOnSuccessListener(text->{
            if(!safe(id)){if(id==token)stop();return;}
            ArrayList<Text.TextBlock> blocks=new ArrayList<>(text.getTextBlocks());
            blocks.removeIf(b->b.getBoundingBox()==null||b.getText().trim().isEmpty());
            boolean rtl=prefs.getInt("direction",0)==0;int band=Math.max(1,page.getHeight()/15);
            blocks.sort(Comparator.comparingInt((Text.TextBlock b)->b.getBoundingBox().centerY()/band).thenComparingInt(b->rtl?-b.getBoundingBox().centerX():b.getBoundingBox().centerX()).thenComparingInt(b->b.getBoundingBox().top));
            StringBuilder spoken=new StringBuilder();for(Text.TextBlock b:blocks)spoken.append(b.getText().replace('\n',' ')).append(". ");
            if(spoken.length()==0){fail("Aucun texte reconnu. Tourne la page puis relance.");return;}
            String s=spoken.toString();int max=Math.min(3500,TextToSpeech.getMaxSpeechInputLength()-10);int pos=0;
            while(pos<s.length()){
                int end=Math.min(pos+max,s.length());if(end<s.length()){int cut=s.lastIndexOf(' ',end);if(cut>pos)end=cut+1;}
                String uid=end==s.length()?"page-"+id:"chunk-"+id+"-"+pos;
                if(tts.speak(s.substring(pos,end),pos==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,null,uid)==TextToSpeech.ERROR){fail("Erreur de lecture vocale.");return;}pos=end;
            }
        }).addOnFailureListener(ex->{if(id==token)fail("Reconnaissance du texte impossible.");}).addOnCompleteListener(task->page.recycle());
    }
    private void turn(int id){
        if(!safe(id)){if(id==token)stop();return;}
        Path path=new Path();int direction=prefs.getInt("direction",0);
        if(direction==2){path.moveTo(width*.5f,height*.83f);path.lineTo(width*.5f,height*.16f);}
        else {path.moveTo(width*(direction==0?.23f:.77f),height*.55f);path.lineTo(width*(direction==0?.77f:.23f),height*.55f);}
        GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,300)).build();
        boolean ok=dispatchGesture(gesture,new GestureResultCallback(){@Override public void onCompleted(GestureDescription g){if(safe(id))main.postDelayed(()->capture(id),1200);else if(id==token)stop();}@Override public void onCancelled(GestureDescription g){if(id==token)fail("Geste annulé.");}},main);
        if(!ok&&id==token)fail("Impossible de tourner la page.");
    }
    @Override public void onInterrupt(){stop();}
    @Override public void onDestroy(){stop();hide();main.removeCallbacksAndMessages(null);if(tts!=null)tts.shutdown();if(ocr!=null)ocr.close();super.onDestroy();}
}
