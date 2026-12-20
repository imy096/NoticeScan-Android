package com.noticescan.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class Engines {
    static final String[] CODES={"auto","en","de","ar","zh","fr"};
    static final String[] NAMES={"Détection automatique","Anglais","Allemand","Arabe","Chinois","Français"};
    static final String[] TESS={"eng","deu","ara","chi_sim","chi_tra","fra"};
    static final long MIN_WHISPER=70_000_000;
    interface Progress {void update(String text);}
    final File root, tessdata, voice;
    Engines(Context ctx){
        root=new File(ctx.getFilesDir(),"models");tessdata=new File(root,"tessdata");tessdata.mkdirs();
        voice=new File(root,"ggml-tiny.bin");
    }
    static String name(String code){ for(int i=0;i<CODES.length;i++)if(CODES[i].equals(code))return NAMES[i];return code;}
    static String normalize(String s){if(s==null)return "auto";s=s.toLowerCase(Locale.ROOT);if(s.startsWith("zh"))return "zh";for(String c:CODES)if(c.equals(s))return c;return "auto";}
    boolean hasOcr(){for(String l:TESS)if(!hasTess(l))return false;return true;}
    boolean hasTess(String l){return new File(tessdata,l+".traineddata").length()>100_000;}
    boolean hasVoice(){return voice.length()>MIN_WHISPER;}
    static void download(String url,File dest,long min,Progress progress) throws Exception {
        if(dest.length()>=min)return;
        dest.getParentFile().mkdirs();
        File tmp=new File(dest.getParentFile(),dest.getName()+".part");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(20000);c.setReadTimeout(30000);c.setInstanceFollowRedirects(true);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Téléchargement HTTP "+c.getResponseCode());
            long total=c.getContentLengthLong(),count=0,last=0;
            if(total>0 && dest.getParentFile().getUsableSpace()<total+10_000_000)throw new IOException("Espace de stockage insuffisant.");
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){out.write(b,0,n);count+=n;if(count-last>1_000_000){last=count;progress.update(dest.getName()+" : "+count/1_000_000+" Mo"+(total>0?" / "+total/1_000_000+" Mo":""));}}
            }
            if(count<min || (total>0 && count!=total))throw new IOException("Téléchargement incomplet.");
            if(!tmp.renameTo(dest))throw new IOException("Impossible d’enregistrer le modèle.");
        }finally{c.disconnect();if(tmp.exists())tmp.delete();}
    }
    void installOcr(Progress p) throws Exception {
        for(String l:TESS){p.update("OCR : "+l);download("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/4.1.0/"+l+".traineddata",new File(tessdata,l+".traineddata"),100_000,p);}
    }
    Translator translator(String src){
        return Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage("fr").build());
    }
    void installTranslation(Progress p) throws Exception {
        for(String l:new String[]{"en","de","ar","zh"}){p.update("Traduction : "+name(l));Translator t=translator(l);try{Tasks.await(t.downloadModelIfNeeded(new DownloadConditions.Builder().build()),15,TimeUnit.MINUTES);}finally{t.close();}}
        new File(root,"translation-installed").createNewFile();
    }
    boolean translationSetupDone(){return new File(root,"translation-installed").exists();}
    void installVoice(Progress p)throws Exception{
        p.update("Modèle vocal multilingue");download("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin",voice,MIN_WHISPER,p);
    }
    String detect(String s)throws Exception{
        LanguageIdentifier id=LanguageIdentification.getClient();try{return normalize(Tasks.await(id.identifyLanguage(s),30,TimeUnit.SECONDS));}finally{id.close();}
    }
    String readOcr(Bitmap image,String lang)throws Exception{
        String l;
        switch(lang){case "en":l="eng";break;case "de":l="deu";break;case "ar":l="ara";break;case "zh":l="chi_sim+chi_tra";break;case "fr":l="fra";break;default:l="eng+deu+fra+ara+chi_sim+chi_tra";}
        for(String part:l.split("\\+"))if(!hasTess(part))throw new IOException("Installez les modèles OCR dans « Modèles hors ligne ».");
        TessBaseAPI tess=new TessBaseAPI();
        try {if(!tess.init(root.getAbsolutePath(),l))throw new IOException("Impossible d’initialiser l’OCR.");
            tess.setImage(image);String result=tess.getUTF8Text();return result==null?"":result.trim();
        }finally{tess.recycle();}
    }
    String translate(String text,String src,Progress p)throws Exception{
        if(text.trim().isEmpty())return "";
        if(src.equals("auto"))src=detect(text);
        if(src.equals("auto"))throw new IOException("Langue incertaine. Choisissez la langue du document.");
        if(src.equals("fr"))return text;
        Translator t=translator(src);
        try {
            // The install action is the only action that requests a model download.
            StringBuilder result=new StringBuilder();
            List<String> chunks=TextTools.chunks(text,1000);
            for(int i=0;i<chunks.size();i++){
                String chunk=chunks.get(i);p.update("Traduction "+(i+1)+" / "+chunks.size());
                if(chunk.trim().isEmpty())result.append(chunk);else result.append(Tasks.await(t.translate(chunk),90,TimeUnit.SECONDS));
                if(i+1<chunks.size()&&!chunk.endsWith("\n"))result.append('\n');
            }
            return result.toString();
        }finally{t.close();}
    }
    static native byte[][] transcribeNative(String model,float[] pcm,String lang)throws IOException;
    String[] transcribe(float[] pcm,String lang)throws Exception{
        if(!hasVoice())throw new IOException("Installez le modèle vocal dans « Modèles hors ligne ».");
        System.loadLibrary("noticescan_voice");
        byte[][] result=transcribeNative(voice.getAbsolutePath(),pcm,lang);
        return new String[]{new String(result[0],StandardCharsets.UTF_8).trim(),normalize(new String(result[1],StandardCharsets.UTF_8))};
    }
}
