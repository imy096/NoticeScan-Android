package com.noticescan.mobile;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class LocalStore {
    static final class Page {
        String id=UUID.randomUUID().toString(), title="",source="",french="",lang="auto",image="",warning="";
        boolean selected=true,verified=false;
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("title",title).put("source",source).put("french",french).put("lang",lang).put("image",image).put("warning",warning).put("selected",selected).put("verified",verified);}
        static Page read(JSONObject o){Page p=new Page();p.id=o.optString("id",p.id);p.title=o.optString("title");p.source=o.optString("source");p.french=o.optString("french");p.lang=o.optString("lang","auto");p.image=o.optString("image");p.warning=o.optString("warning");p.selected=o.optBoolean("selected",true);p.verified=o.optBoolean("verified");return p;}
    }
    static final class Manual {
        String title="",id=UUID.randomUUID().toString();ArrayList<Page> pages=new ArrayList<>();
        JSONObject json()throws JSONException{JSONArray a=new JSONArray();for(Page p:pages)a.put(p.json());return new JSONObject().put("id",id).put("title",title).put("pages",a);}
        static Manual read(JSONObject o)throws JSONException{Manual m=new Manual();m.id=o.optString("id",m.id);m.title=o.optString("title");JSONArray a=o.getJSONArray("pages");for(int i=0;i<a.length();i++)m.pages.add(Page.read(a.getJSONObject(i)));return m;}
    }
    final File assets, home;private final android.util.AtomicFile file;
    ArrayList<Manual> manuals=new ArrayList<>();
    LocalStore(Context c) throws Exception {
        home=c.getFilesDir();assets=new File(home,"pages");assets.mkdirs();file=new android.util.AtomicFile(new File(home,"manuals.json"));
        if(file.getBaseFile().exists()||new File(file.getBaseFile()+".bak").exists()){
            JSONArray a=new JSONArray(new String(file.readFully(),StandardCharsets.UTF_8));for(int i=0;i<a.length();i++)manuals.add(Manual.read(a.getJSONObject(i)));
        }
    }
    synchronized void save()throws Exception{
        JSONArray a=new JSONArray();for(Manual m:manuals)a.put(m.json());FileOutputStream out=file.startWrite();try{out.write(a.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}
    }
    File image(Page p){return new File(assets,p.id+".jpg");}
    void remove(Page p){if(!p.image.isEmpty())image(p).delete();}
}
