package com.noticescan.mobile;
import android.media.*;
import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.util.*;

final class AudioInput {
    static final int RATE=16000,MAX_SAMPLES=RATE*180;
    static final class Recording {
        private AudioRecord recorder;
        private volatile boolean running;
        private Thread thread;
        private final ByteArrayOutputStream pcm=new ByteArrayOutputStream();
        private volatile IOException failure;
        void start()throws IOException{
            int size=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(size<=0)throw new IOException("Microphone indisponible.");
            recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(size,8192));
            if(recorder.getState()!=AudioRecord.STATE_INITIALIZED){recorder.release();throw new IOException("Microphone indisponible.");}
            try{recorder.startRecording();}catch(RuntimeException e){recorder.release();throw e;}
            running=true;
            thread=new Thread(()->{byte[] b=new byte[8192];try{while(running&&pcm.size()<MAX_SAMPLES*2){int n=recorder.read(b,0,Math.min(b.length,MAX_SAMPLES*2-pcm.size()));if(n>0)pcm.write(b,0,n);else if(n<0&&running){failure=new IOException("Erreur de microphone : "+n);break;}}}finally{running=false;try{recorder.stop();}catch(Exception ignored){}recorder.release();}},"microphone");thread.start();
        }
        float[] stop()throws Exception{running=false;if(thread!=null)thread.join(3000);if(thread!=null&&thread.isAlive())throw new IOException("Arrêt du microphone impossible.");if(failure!=null)throw failure;byte[] b=pcm.toByteArray();float[] result=new float[b.length/2];ByteBuffer bb=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<result.length;i++)result[i]=bb.getShort()/32768f;return result;}
        void cancel(){running=false;}
    }
    static float[] decode(Context c,Uri uri)throws Exception{
        MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;
        try{
            ex.setDataSource(c,uri,null);
            MediaFormat format=null;String mime=null;
            for(int i=0;i<ex.getTrackCount();i++){MediaFormat f=ex.getTrackFormat(i);String m=f.getString(MediaFormat.KEY_MIME);if(m!=null&&m.startsWith("audio/")){format=f;mime=m;ex.selectTrack(i);break;}}
            if(format==null)throw new IOException("Aucune piste audio.");
            if(format.containsKey(MediaFormat.KEY_DURATION)&&format.getLong(MediaFormat.KEY_DURATION)>180_000_000L)throw new IOException("Audio de plus de 3 minutes. Découpez-le.");
            int rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding=AudioFormat.ENCODING_PCM_16BIT;
            FloatBufferLite samples=new FloatBufferLite();double next=0;long frame=0;boolean inputDone=false,outputDone=false;
            codec=MediaCodec.createDecoderByType(mime);codec.configure(format,null,null,0);codec.start();MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();long last=System.currentTimeMillis();
            while(!outputDone){
                if(System.currentTimeMillis()-last>30_000)throw new IOException("Décodage audio bloqué.");
                if(!inputDone){int i=codec.dequeueInputBuffer(10000);if(i>=0){ByteBuffer b=codec.getInputBuffer(i);b.clear();int n=ex.readSampleData(b,0);if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}else{codec.queueInputBuffer(i,0,n,ex.getSampleTime(),0);ex.advance();}}}
                int o=codec.dequeueOutputBuffer(info,10000);
                if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat f=codec.getOutputFormat();rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;}
                else if(o>=0){last=System.currentTimeMillis();ByteBuffer b=codec.getOutputBuffer(o);if(b!=null&&info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                    b.position(info.offset);b.limit(info.offset+info.size);b.order(ByteOrder.LITTLE_ENDIAN);
                    int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;
                    if(encoding!=AudioFormat.ENCODING_PCM_FLOAT&&encoding!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException("Format PCM non pris en charge.");
                    while(b.remaining()>=bytes*channels){float v=0;for(int k=0;k<channels;k++)v+=bytes==4?b.getFloat():b.getShort()/32768f;v/=channels;
                        while(next<=frame){samples.add(v);if(samples.size>MAX_SAMPLES)throw new IOException("Audio de plus de 3 minutes.");next+=(double)rate/RATE;}frame++;}
                }outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(o,false);}
            }
            return samples.result();
        }finally{if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}ex.release();}
    }
    static final class FloatBufferLite {float[] a=new float[16000];int size=0;void add(float x){if(size==a.length)a=Arrays.copyOf(a,a.length*2);a[size++]=x;}float[] result(){return Arrays.copyOf(a,size);}}
}
