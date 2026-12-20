#include <jni.h>
#include <whisper.h>
#include <string>
#include <vector>
extern "C" JNIEXPORT jobjectArray JNICALL Java_com_noticescan_mobile_Engines_transcribeNative(
        JNIEnv *env, jclass, jstring model, jfloatArray pcm, jstring language) {
    const char *p = env->GetStringUTFChars(model, nullptr);
    auto cp = whisper_context_default_params(); cp.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(p, cp);
    env->ReleaseStringUTFChars(model,p);
    if(!ctx) { env->ThrowNew(env->FindClass("java/io/IOException"), "Modèle vocal illisible."); return nullptr; }
    const char *lang=env->GetStringUTFChars(language,nullptr);
    auto prm=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    prm.language=lang; prm.n_threads=2; prm.translate=false; prm.no_context=true;
    prm.print_progress=false; prm.print_realtime=false; prm.print_timestamps=false;
    jsize n=env->GetArrayLength(pcm);
    std::vector<float> samples(n); env->GetFloatArrayRegion(pcm,0,n,samples.data());
    int rc=whisper_full(ctx,prm,samples.data(),n);
    env->ReleaseStringUTFChars(language,lang);
    std::string out, detected;
    if(rc==0){
        int segments=whisper_full_n_segments(ctx);
        for(int i=0;i<segments;i++) out+=whisper_full_get_segment_text(ctx,i);
        const char *d=whisper_lang_str(whisper_full_lang_id(ctx)); if(d) detected=d;
    }
    whisper_free(ctx);
    if(rc!=0){env->ThrowNew(env->FindClass("java/io/IOException"),"Échec de la transcription.");return nullptr;}
    // UTF-8 via byte arrays, avoiding JNI modified UTF-8 for supplementary characters.
    jclass bytes=env->FindClass("[B");
    jobjectArray res=env->NewObjectArray(2,bytes,nullptr);
    std::string values[]={out,detected};
    for(int i=0;i<2;i++){auto a=env->NewByteArray(values[i].size());env->SetByteArrayRegion(a,0,values[i].size(),reinterpret_cast<const jbyte*>(values[i].data()));env->SetObjectArrayElement(res,i,a);env->DeleteLocalRef(a);}
    return res;
}
