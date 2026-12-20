package com.noticescan.mobile;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int GREEN=0xff17685f,DARK=0xff153b3a,INK=0xff153532,PALE=0xffe4f1eb,BG=0xfff3f7f5,WHITE=0xffffffff,MUTED=0xff5c726d;
    private static final int CAMERA=1,IMPORT=2,AUDIO=3,EXPORT=4,MIC=5;
    private LocalStore store;private Engines engines;private LocalStore.Manual manual;private LocalStore.Page editing;
    private LinearLayout body;private TextView header;private EditText orig,french,pageTitle;private Spinner source;
    private CheckBox verified;private boolean busy=false;private ProgressDialog progress;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private File cameraFile;private String pendingLang="auto";private ArrayList<LocalStore.Page> exportPages;private boolean exportOriginals;
    private android.speech.tts.TextToSpeech tts;private boolean ttsReady=false;private AudioInput.Recording recording;private String manualId="";
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        try{store=new LocalStore(this);engines=new Engines(this);}catch(Exception e){new AlertDialog.Builder(this).setTitle("Bibliothèque inaccessible").setMessage(e.toString()).setPositiveButton("Fermer",(d,w)->finish()).show();return;}
        if(state!=null){manualId=state.getString("manual","");pendingLang=state.getString("lang","auto");String cam=state.getString("camera","");if(!cam.isEmpty())cameraFile=new File(cam);}
        for(LocalStore.Manual m:store.manuals)if(m.id.equals(manualId))manual=m;
        if(manual==null)library();else showManual();
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("manual",manual==null?"":manual.id);b.putString("lang",pendingLang);b.putString("camera",cameraFile==null?"":cameraFile.getPath());}
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView label(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    void base(String heading,String subtitle){
        editing=null;orig=null;french=null;pageTitle=null;verified=null;source=null;
        LinearLayout screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(BG);
        LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.VERTICAL);top.setPadding(dp(20),dp(16),dp(20),dp(16));top.setBackgroundColor(DARK);
        top.addView(label("NoticeScan",23,WHITE,true));if(!subtitle.isEmpty())top.addView(label(subtitle,12,0xffb9d9cd,false));
        header=label(heading,23,INK,true);header.setPadding(0,0,0,dp(8));
        screen.addView(top);ScrollView sc=new ScrollView(this);sc.setFillViewport(true);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(16),dp(16),dp(24));body.addView(header);sc.addView(body);screen.addView(sc,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
    }
    void space(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    LinearLayout card(LinearLayout parent){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(13),dp(12),dp(13),dp(12));c.setBackground(bg(WHITE,13));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(10));parent.addView(c,lp);return c;}
    Button button(LinearLayout parent,String title,boolean primary,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setTextColor(primary?WHITE:GREEN);b.setBackground(bg(primary?GREEN:PALE,9));b.setPadding(dp(10),dp(10),dp(10),dp(10));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(parent.getOrientation()==LinearLayout.HORIZONTAL?0:-1,-2,parent.getOrientation()==LinearLayout.HORIZONTAL?1:0);p.setMargins(0,dp(4),parent.getOrientation()==LinearLayout.HORIZONTAL?dp(4):0,dp(4));parent.addView(b,p);b.setOnClickListener(v->action.run());return b;
    }
    LinearLayout row(LinearLayout parent){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    EditText edit(String str,int lines){EditText e=new EditText(this);e.setText(str);e.setTextColor(INK);e.setTextSize(15);e.setMinLines(lines);e.setGravity(Gravity.TOP|Gravity.START);e.setBackground(bg(0xfff5f8f6,8));e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);return e;}
    Spinner languages(String code){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,Engines.NAMES);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);int index=Arrays.asList(Engines.CODES).indexOf(code);s.setSelection(Math.max(0,index));return s;}
    interface Job{void run()throws Exception;}
    void runJob(String msg,Job job,Runnable done){
        if(busy||isFinishing())return;busy=true;progress=new ProgressDialog(this);progress.setMessage(msg);progress.setCancelable(false);progress.show();
        executor.execute(()->{Throwable error=null;try{job.run();}catch(Throwable e){error=e;}Throwable failure=error;
            runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;if(progress!=null){progress.dismiss();progress=null;}if(failure!=null){alert("Une opération a échoué",friendly(failure));}if(done!=null)done.run();});});
    }
    static String friendly(Throwable e){String s=e.getMessage();if(s==null||s.trim().isEmpty())s=e.getClass().getSimpleName();return s;}
    void status(String s){runOnUiThread(()->{if(progress!=null&&progress.isShowing())progress.setMessage(s);});}
    void alert(String title,String message){if(!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    boolean save(){try{store.save();return true;}catch(Exception e){alert("Enregistrement impossible",friendly(e));return false;}}
    void library(){
        manual=null;base("Mes notices","Traduction sur cet appareil");
        button(body,"+ Nouveau manuel",true,()->nameDialog(null));
        button(body,"Modèles hors ligne",false,this::models);
        if(store.manuals.isEmpty()){LinearLayout c=card(body);c.addView(label("Créez un manuel pour ajouter vos photos, PDF ou textes.",15,MUTED,false));}
        for(LocalStore.Manual m:store.manuals){LinearLayout c=card(body);c.addView(label(m.title,18,INK,true));c.addView(label(m.pages.size()+" page(s)",13,MUTED,false));button(c,"Ouvrir",false,()->{manual=m;showManual();});}
    }
    void nameDialog(LocalStore.Manual target){
        EditText name=edit(target==null?"":target.title,1);name.setSingleLine(true);name.setHint("Nom du manuel");
        new AlertDialog.Builder(this).setTitle(target==null?"Nouveau manuel":"Renommer").setView(name).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",(d,w)->{
            String n=name.getText().toString().trim();if(n.isEmpty()){toast("Saisissez un nom.");return;}
            if(target==null){LocalStore.Manual m=new LocalStore.Manual();m.title=n;store.manuals.add(m);manual=m;}else target.title=n;
            save();showManual();}).show();
    }
    void models(){
        base("Modèles hors ligne","Internet nécessaire uniquement pour les téléchargements");
        button(body,"‹ Retour",false,()->{if(manual==null)library();else showManual();});
        LinearLayout a=card(body);a.addView(label("OCR multilingue",18,INK,true));a.addView(label(engines.hasOcr()?"Installé":"À installer : anglais, allemand, arabe, chinois simplifié et traditionnel, français",14,MUTED,false));button(a,"Installer OCR",true,()->runJob("Téléchargement OCR",()->engines.installOcr(this::status),this::models));
        LinearLayout b=card(body);b.addView(label("Traduction vers le français",18,INK,true));b.addView(label(engines.translationSetupDone()?"Préparation effectuée":"Télécharge les modèles de traduction",14,MUTED,false));button(b,"Installer traduction",true,()->runJob("Téléchargement traduction",()->engines.installTranslation(this::status),this::models));
        LinearLayout c=card(body);c.addView(label("Voix multilingue",18,INK,true));c.addView(label(engines.hasVoice()?"Installé":"Facultatif • environ 75 Mo",14,MUTED,false));button(c,"Installer voix",true,()->runJob("Téléchargement voix",()->engines.installVoice(this::status),this::models));
        button(body,"Installer OCR + traduction",false,()->runJob("Préparation hors ligne",()->{engines.installOcr(this::status);engines.installTranslation(this::status);},this::models));
    }
    void showManual(){
        if(manual==null){library();return;}base(manual.title,"Vos notices en français");
        LinearLayout nav=row(body);button(nav,"‹ Manuels",false,this::library);button(nav,"Modèles hors ligne",false,this::models);
        LinearLayout actions=card(body);
        button(actions,"Prendre une photo",true,()->chooseLang(this::camera));
        button(actions,"Importer images ou PDF",false,()->chooseLang(this::pickDocs));
        button(actions,"Saisir du texte",false,()->chooseLang(this::newText));
        button(actions,"Traduction vocale",false,this::voiceDialog);
        LinearLayout ctl=row(body);button(ctl,"Renommer",false,()->nameDialog(manual));button(ctl,"Supprimer manuel",false,()->new AlertDialog.Builder(this).setTitle("Supprimer ce manuel ?").setMessage("Ses pages seront supprimées.").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{for(LocalStore.Page p:manual.pages)store.remove(p);store.manuals.remove(manual);save();library();}).show());
        body.addView(label("Pages du manuel  •  "+manual.pages.size(),20,INK,true));space(body,6);
        CheckBox all=new CheckBox(this);all.setText("Tout sélectionner");boolean everything=!manual.pages.isEmpty();for(LocalStore.Page p:manual.pages)everything&=p.selected;all.setChecked(everything);body.addView(all);
        all.setOnCheckedChangeListener((v,on)->{for(LocalStore.Page p:manual.pages)p.selected=on;save();showManual();});
        button(body,"Exporter les pages sélectionnées en PDF",true,this::startExport);
        EditText search=edit("",1);search.setSingleLine(true);search.setHint("Rechercher dans le manuel");body.addView(search);
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);body.addView(list);renderPages(list,"");
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){} public void onTextChanged(CharSequence s,int st,int before,int count){renderPages(list,s.toString());}public void afterTextChanged(android.text.Editable e){}});
    }
    void renderPages(LinearLayout parent,String filter){
        parent.removeAllViews();String needle=filter.toLowerCase(Locale.ROOT);int idx=0;
        for(LocalStore.Page p:manual.pages){int i=idx++;if(!(p.title+" "+p.source+" "+p.french).toLowerCase(Locale.ROOT).contains(needle))continue;
            LinearLayout c=card(parent);LinearLayout r=row(c);CheckBox box=new CheckBox(this);box.setChecked(p.selected);r.addView(box);box.setOnCheckedChangeListener((v,on)->{p.selected=on;save();});LinearLayout detail=new LinearLayout(this);detail.setOrientation(LinearLayout.VERTICAL);r.addView(detail,new LinearLayout.LayoutParams(0,-2,1));detail.addView(label((i+1)+". "+p.title,17,INK,true));detail.addView(label(Engines.name(p.lang)+" → Français  •  "+(p.french.isEmpty()?"À traduire":p.verified?"Vérifié":"À vérifier"),12,MUTED,false));
            if(!p.image.isEmpty()&&store.image(p).exists()){ImageView thumb=new ImageView(this);BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=8;thumb.setImageBitmap(BitmapFactory.decodeFile(store.image(p).getPath(),opt));thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);r.addView(thumb,new LinearLayout.LayoutParams(dp(48),dp(58)));}
            LinearLayout controls=row(c);button(controls,"Ouvrir",true,()->page(p));if(i>0)button(controls,"↑",false,()->{Collections.swap(manual.pages,i,i-1);save();showManual();});if(i<manual.pages.size()-1)button(controls,"↓",false,()->{Collections.swap(manual.pages,i,i+1);save();showManual();});
        }
        if(parent.getChildCount()==0)parent.addView(label("Aucune page.",14,MUTED,false));
    }
    interface LanguageAction{void apply(String lang);}
    void chooseLang(LanguageAction action){
        Spinner s=languages("auto");LinearLayout c=new LinearLayout(this);c.setPadding(dp(18),dp(12),dp(18),dp(12));c.addView(s,new LinearLayout.LayoutParams(-1,-2));
        new AlertDialog.Builder(this).setTitle("Langue du document").setView(c).setNegativeButton("Annuler",null).setPositiveButton("Continuer",(d,w)->action.apply(Engines.CODES[s.getSelectedItemPosition()])).show();
    }
    void camera(String lang){
        pendingLang=lang;try{File dir=new File(getCacheDir(),"camera");dir.mkdirs();cameraFile=File.createTempFile("photo-",".jpg",dir);Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",cameraFile);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,uri);i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("photo",uri));startActivityForResult(i,CAMERA);
        }catch(Exception e){alert("Appareil photo",friendly(e));}}
    void pickDocs(String lang){pendingLang=lang;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*"});i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);}
    void newText(String lang){LocalStore.Page p=new LocalStore.Page();p.title="Texte";p.lang=lang;manual.pages.add(p);save();page(p);}
    void page(LocalStore.Page p){
        base(p.title,"Texte original et traduction française");editing=p;
        button(body,"‹ Retour au manuel",false,()->{if(commit())showManual();});
        LinearLayout c=card(body);c.addView(label("Titre",13,MUTED,true));pageTitle=edit(p.title,1);pageTitle.setSingleLine(true);c.addView(pageTitle);
        if(!p.warning.isEmpty()){TextView warning=label(p.warning,14,0xff8a581d,false);warning.setPadding(dp(8),dp(8),dp(8),dp(8));warning.setBackground(bg(0xfffff0d9,9));c.addView(warning);}
        if(!p.image.isEmpty()&&store.image(p).exists()){ImageView preview=new ImageView(this);BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=3;preview.setImageBitmap(BitmapFactory.decodeFile(store.image(p).getPath(),opt));preview.setAdjustViewBounds(true);preview.setMaxHeight(dp(300));c.addView(preview,new LinearLayout.LayoutParams(-1,-2));button(c,"Afficher l’original",false,()->{try{ImageView img=new ImageView(this);img.setImageBitmap(Documents.image(store.image(p),2300));img.setAdjustViewBounds(true);ScrollView sc=new ScrollView(this);sc.addView(img);new AlertDialog.Builder(this).setTitle("Original").setView(sc).setPositiveButton("Fermer",null).show();}catch(Exception e){alert("Image",friendly(e));}});}
        c.addView(label("Langue du document",14,INK,true));source=languages(p.lang);c.addView(source);
        c.addView(label("Texte original",14,INK,true));orig=edit(p.source,5);c.addView(orig,new LinearLayout.LayoutParams(-1,-2));
        c.addView(label("Traduction française",14,INK,true));french=edit(p.french,5);c.addView(french,new LinearLayout.LayoutParams(-1,-2));
        verified=new CheckBox(this);verified.setText("J’ai comparé la traduction à l’original.");verified.setChecked(p.verified);c.addView(verified);
        button(c,"Traduire / Retraduire",true,()->{if(!commit())return;if(p.source.trim().isEmpty()){toast("Saisissez ou extrayez le texte original.");return;}runJob("Traduction",()->{translatePage(p);store.save();},()->page(p));});
        if(!p.image.isEmpty())button(c,"Relancer OCR",false,()->{if(!commit())return;runJob("Reconnaissance du texte",()->{Bitmap b=Documents.image(store.image(p),2500);try{ocr(p,b);}finally{b.recycle();}p.french="";translatePage(p);store.save();},()->page(p));});
        LinearLayout r=row(c);button(r,"Enregistrer",false,()->{if(commit())toast("Page enregistrée");});button(r,"Copier le français",false,()->{if(commit()){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Traduction",p.french));toast("Texte copié");}});
        button(c,"Écouter le français",false,()->{if(commit())speak(p.french);});
        button(c,"Supprimer la page",false,()->new AlertDialog.Builder(this).setTitle("Supprimer cette page ?").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{manual.pages.remove(p);store.remove(p);save();showManual();}).show());
    }
    boolean commit(){
        if(editing==null||orig==null)return true;LocalStore.Page p=editing;
        String a=orig.getText().toString(),b=french.getText().toString(),lang=Engines.CODES[source.getSelectedItemPosition()];boolean changed=!a.equals(p.source)||!b.equals(p.french)||!lang.equals(p.lang);p.source=a;p.french=b;p.lang=lang;p.title=pageTitle.getText().toString().trim();if(p.title.isEmpty())p.title="Page";p.verified=verified.isChecked()&&!changed;return save();
    }
    void ocr(LocalStore.Page p,Bitmap b){try{p.source=engines.readOcr(b,p.lang);p.warning=p.source.trim().isEmpty()?"Aucun texte reconnu. Reprenez la photo ou choisissez la langue.":"Vérifiez le texte extrait, les nombres et les consignes.";}catch(Exception e){p.warning="OCR : "+friendly(e);}}
    void translatePage(LocalStore.Page p){
        p.verified=false;if(p.source.trim().isEmpty())return;
        try{if(p.lang.equals("auto"))p.lang=engines.detect(p.source);p.french=engines.translate(p.source,p.lang,this::status);p.warning=p.warning.replaceAll("\\n?Traduction : .*","");}
        catch(Exception e){p.french="";p.warning+=(p.warning.isEmpty()?"":"\n")+"Traduction : "+friendly(e);}
    }
    void addImage(File f,String title,String lang)throws Exception{
        LocalStore.Page p=new LocalStore.Page();p.title=title;p.lang=lang;Bitmap b=Documents.image(f,2500);
        try{Documents.saveImage(b,store.image(p));p.image=p.id+".jpg";ocr(p,b);}finally{b.recycle();}
        translatePage(p);manual.pages.add(p);store.save();
    }
    void addPdf(File f,String title,String lang)throws Exception{
        PDDocument textDoc=null;try{try{textDoc=PDDocument.load(f);}catch(Exception ignored){}
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer=new PdfRenderer(fd)){
                if(renderer.getPageCount()>100)throw new IOException("PDF de plus de 100 pages : divisez le document.");
                for(int i=0;i<renderer.getPageCount();i++){
                    status("PDF "+(i+1)+" / "+renderer.getPageCount());LocalStore.Page p=new LocalStore.Page();p.title=title+" — "+(i+1);p.lang=lang;Bitmap b=Documents.render(renderer,i);
                    try{Documents.saveImage(b,store.image(p));p.image=p.id+".jpg";if(textDoc!=null)try{p.source=Documents.extract(textDoc,i);}catch(Exception ignored){}if(p.source.replaceAll("\\s","").length()<20)ocr(p,b);}finally{b.recycle();}
                    translatePage(p);manual.pages.add(p);store.save();
                }
            }
        }finally{if(textDoc!=null)textDoc.close();}
    }
    String fileName(Uri uri){try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return c.getString(0);}catch(Exception ignored){}return "Document";}
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);if(result!=RESULT_OK||manual==null){if(req==CAMERA&&cameraFile!=null)cameraFile.delete();return;}
        if(req==CAMERA){File f=cameraFile;runJob("Analyse photo",()->{try{if(f==null||f.length()==0)throw new IOException("Photo non enregistrée.");addImage(f,"Photo "+(manual.pages.size()+1),pendingLang);}finally{if(f!=null)f.delete();}},this::showManual);}
        else if(req==IMPORT&&data!=null){ArrayList<Uri> files=new ArrayList<>();if(data.getClipData()!=null){for(int n=0;n<data.getClipData().getItemCount();n++)files.add(data.getClipData().getItemAt(n).getUri());}else if(data.getData()!=null)files.add(data.getData());runJob("Importation",()->{for(Uri uri:files){String name=fileName(uri);String mime=getContentResolver().getType(uri);boolean pdf="application/pdf".equals(mime)||name.toLowerCase(Locale.ROOT).endsWith(".pdf");File f=Documents.copy(this,uri,pdf?".pdf":".img");try{if(pdf)addPdf(f,name,pendingLang);else addImage(f,name,pendingLang);}finally{f.delete();}}},this::showManual);}
        else if(req==AUDIO&&data!=null&&data.getData()!=null){Uri uri=data.getData();runJob("Décodage audio",()->addSpeech(AudioInput.decode(this,uri)),this::showManual);}
        else if(req==EXPORT&&data!=null&&data.getData()!=null&&exportPages!=null){Uri uri=data.getData();ArrayList<LocalStore.Page> list=exportPages;boolean images=exportOriginals;runJob("Création du PDF",()->{Documents.export(this,uri,manual.title,list,store,images);runOnUiThread(()->toast("PDF enregistré."));},null);}
    }
    void startExport(){
        ArrayList<LocalStore.Page> list=new ArrayList<>();for(LocalStore.Page p:manual.pages)if(p.selected)list.add(p);
        if(list.isEmpty()){toast("Sélectionnez au moins une page.");return;}
        for(LocalStore.Page p:list)if(p.french.trim().isEmpty()){alert("Page sans traduction","Traduisez ou désélectionnez : "+p.title);return;}
        CheckBox original=new CheckBox(this);original.setText("Ajouter aussi les images originales");original.setPadding(dp(16),dp(12),dp(16),dp(12));
        new AlertDialog.Builder(this).setTitle("Exporter "+list.size()+" page(s)").setView(original).setNegativeButton("Annuler",null).setPositiveButton("Créer le PDF",(d,w)->{exportPages=list;exportOriginals=original.isChecked();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/pdf");i.putExtra(Intent.EXTRA_TITLE,manual.title+".pdf");startActivityForResult(i,EXPORT);}).show();
    }
    void voiceDialog(){
        if(!engines.hasVoice()){alert("Module vocal","Installez le modèle vocal dans « Modèles hors ligne ».");return;}
        chooseLang(lang->{pendingLang=lang;new AlertDialog.Builder(this).setTitle("Traduction vocale").setItems(new String[]{"Enregistrer au microphone","Importer un fichier audio"},(d,w)->{if(w==0){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);else record();}else{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,AUDIO);}}).show();});
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] results){super.onRequestPermissionsResult(r,p,results);if(r==MIC&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)record();else if(r==MIC)toast("Autorisation microphone refusée.");}
    void record(){
        try{recording=new AudioInput.Recording();recording.start();AudioInput.Recording rec=recording;AlertDialog box=new AlertDialog.Builder(this).setTitle("Enregistrement en cours").setMessage("Parlez, puis arrêtez. Durée maximale : 3 minutes.").setCancelable(false).setNegativeButton("Annuler",(d,w)->{rec.cancel();recording=null;}).setPositiveButton("Arrêter et traduire",(d,w)->{recording=null;runJob("Transcription locale",()->addSpeech(rec.stop()),this::showManual);}).create();box.show();}catch(Exception e){recording=null;alert("Microphone",friendly(e));}
    }
    void speak(String text){
        if(text.trim().isEmpty()){toast("Aucune traduction à lire.");return;}
        if(tts==null){
            tts=new android.speech.tts.TextToSpeech(this,result->{ttsReady=result==android.speech.tts.TextToSpeech.SUCCESS;if(ttsReady)speak(text);else alert("Lecture vocale","Installez une voix française hors ligne dans les paramètres Android.");});
            return;
        }
        if(!ttsReady){toast("Initialisation de la voix…");return;}
        android.speech.tts.Voice voice=null;Set<android.speech.tts.Voice> voices=tts.getVoices();
        if(voices!=null)for(android.speech.tts.Voice v:voices)if(v.getLocale().getLanguage().equals("fr")&&!v.isNetworkConnectionRequired()&&!v.getFeatures().contains(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)){voice=v;break;}
        if(voice==null){alert("Lecture vocale","Téléchargez une voix française hors ligne dans les paramètres Android.");return;}
        tts.setVoice(voice);tts.stop();int i=0;for(String part:TextTools.chunks(text,2000))tts.speak(part,i++==0?android.speech.tts.TextToSpeech.QUEUE_FLUSH:android.speech.tts.TextToSpeech.QUEUE_ADD,null,"fr-"+i);
    }
    void addSpeech(float[] pcm)throws Exception{
        if(pcm.length<4000)throw new IOException("Enregistrement trop court.");
        status("Transcription vocale hors ligne");String[] text=engines.transcribe(pcm,pendingLang);LocalStore.Page p=new LocalStore.Page();p.title="Enregistrement vocal";p.lang=pendingLang.equals("auto")?text[1]:pendingLang;p.source=text[0];p.warning="Vérifiez la transcription et les nombres.";translatePage(p);manual.pages.add(p);store.save();
    }
    @Override public void onBackPressed(){if(busy)return;if(editing!=null){if(commit())showManual();}else if(manual!=null)library();else super.onBackPressed();}
    @Override protected void onDestroy(){if(recording!=null)recording.cancel();if(tts!=null){tts.stop();tts.shutdown();}executor.shutdown();super.onDestroy();}
}
