package com.noticescan.mobile;

import android.content.*;
import android.graphics.*;
import android.graphics.pdf.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.*;
import android.text.Layout;
import androidx.exifinterface.media.ExifInterface;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.util.*;

final class Documents {
    static File copy(Context c,Uri uri,String extension)throws IOException{
        File tmp=File.createTempFile("import-",extension,c.getCacheDir());
        try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
            if(in==null)throw new IOException("Fichier illisible.");
            byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>150_000_000)throw new IOException("Fichier trop volumineux (150 Mo maximum).");out.write(b,0,n);}
            return tmp;
        }catch(IOException e){tmp.delete();throw e;}
    }
    static Bitmap image(File f,int max)throws IOException{
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),opt);
        if(opt.outWidth<=0||opt.outHeight<=0)throw new IOException("Image non prise en charge.");
        int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>max*1.5)sample*=2;
        opt.inJustDecodeBounds=false;opt.inSampleSize=sample;opt.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),opt);if(b==null)throw new IOException("Image illisible.");
        try{
            ExifInterface ex=new ExifInterface(f.getPath());int orientation=ex.getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
            Matrix m=new Matrix();
            switch(orientation){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;}
            if(!m.isIdentity()){Bitmap turned=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(turned!=b)b.recycle();b=turned;}
        }catch(IOException ignored){}
        int largest=Math.max(b.getWidth(),b.getHeight());if(largest>max){Bitmap scaled=Bitmap.createScaledBitmap(b,Math.max(1,b.getWidth()*max/largest),Math.max(1,b.getHeight()*max/largest),true);if(scaled!=b)b.recycle();b=scaled;}
        return b;
    }
    static Bitmap render(PdfRenderer pdf,int index)throws IOException{
        try(PdfRenderer.Page p=pdf.openPage(index)){
            float factor=Math.min(3.5f,2500f/Math.max(p.getWidth(),p.getHeight()));Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*factor)),Math.max(1,Math.round(p.getHeight()*factor)),Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;
        }
    }
    static String extract(PDDocument doc,int page)throws IOException{PDFTextStripper s=new PDFTextStripper();s.setSortByPosition(true);s.setStartPage(page+1);s.setEndPage(page+1);return s.getText(doc).trim();}
    static void saveImage(Bitmap b,File file)throws IOException{try(OutputStream out=new FileOutputStream(file)){if(!b.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("Impossible d’enregistrer l’image.");}}
    static void export(Context c,Uri target,String title,List<LocalStore.Page> pages,LocalStore store,boolean originals)throws Exception {
        PdfDocument doc=new PdfDocument();
        TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);text.setColor(Color.BLACK);text.setTextSize(13);
        Paint heading=new Paint(Paint.ANTI_ALIAS_FLAG);heading.setColor(Color.rgb(21,65,61));heading.setTextSize(17);heading.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        Paint small=new Paint(Paint.ANTI_ALIAS_FLAG);small.setColor(Color.DKGRAY);small.setTextSize(10);
        int no=0;
        try{
            for(LocalStore.Page p:pages){
                String s=p.french;
                if(s.trim().isEmpty())throw new IOException("Une page sélectionnée n'est pas traduite : "+p.title);
                // StaticLayout supports accented text and paragraph shaping.
                StaticLayout layout=StaticLayout.Builder.obtain(s,0,s.length(),text,515).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setLineSpacing(4,1).build();
                int line=0;
                while(line<layout.getLineCount()){
                    int end=line+1;int startY=layout.getLineTop(line);while(end<layout.getLineCount()&&layout.getLineBottom(end)-startY<=676)end++;
                    PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,++no).create());
                    Canvas cv=page.getCanvas();cv.drawText(ellipsize(title+" — "+p.title,heading,515),40,45,heading);
                    cv.drawText(p.verified?"Traduction relue":"Traduction automatique — à vérifier",40,65,small);
                    cv.save();cv.clipRect(40,80,555,80+layout.getLineBottom(end-1)-startY);cv.translate(40,80-startY);layout.draw(cv);cv.restore();
                    cv.drawText("NoticeScan • "+no,40,813,small);doc.finishPage(page);line=end;
                }
                if(originals&&!p.image.isEmpty()&&store.image(p).exists()){
                    Bitmap b=image(store.image(p),2200);
                    try{PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,++no).create());Canvas cv=page.getCanvas();cv.drawText("Original — "+ellipsize(p.title,heading,470),40,45,heading);float scale=Math.min(515f/b.getWidth(),718f/b.getHeight());float w=b.getWidth()*scale,h=b.getHeight()*scale;cv.drawBitmap(b,null,new RectF((595-w)/2,65,(595+w)/2,65+h),new Paint(Paint.FILTER_BITMAP_FLAG));cv.drawText("NoticeScan • "+no,40,813,small);doc.finishPage(page);}finally{b.recycle();}
                }
            }
            try(OutputStream out=c.getContentResolver().openOutputStream(target,"wt")){if(out==null)throw new IOException("Impossible d’ouvrir le PDF.");doc.writeTo(out);}
        }finally{doc.close();}
    }
    static String ellipsize(String text,Paint p,float width){if(p.measureText(text)<=width)return text;int n=p.breakText(text,true,width-p.measureText("…"),null);return text.substring(0,Math.max(0,n))+"…";}
}
