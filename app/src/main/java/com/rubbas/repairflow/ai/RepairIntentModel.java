package com.rubbas.repairflow.ai;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.tensorflow.lite.Interpreter;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/** Runs a locally trained TFLite classifier. No API or keyword override. */
public final class RepairIntentModel implements AutoCloseable {
    private static final String ROOT = "repairflow_ai/";
    private final JSONObject vocab;
    private final JSONArray labels;
    private final ByteBuffer model;
    private final Interpreter interpreter;
    private final int length;
    private final double threshold,margin;
    public static final class Prediction {
        public final String intent; public final float confidence; public final boolean accepted;
        Prediction(String i,float c,boolean a){intent=i;confidence=c;accepted=a;}
    }
    private static byte[] read(Context c,String name) throws Exception {
        try(InputStream in=c.getAssets().open(ROOT+name); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[8192]; int n; while((n=in.read(b))!=-1)out.write(b,0,n); return out.toByteArray();
        }
    }
    private static String text(Context c,String n) throws Exception {return new String(read(c,n),StandardCharsets.UTF_8);}
    public RepairIntentModel(Context c) throws Exception {
        vocab=new JSONObject(text(c,"vocabulary.json")); labels=new JSONArray(text(c,"intent_labels.json"));
        JSONObject config=new JSONObject(text(c,"preprocessing_config.json"));
        length=config.getInt("width");
        threshold=config.getDouble("confidence_threshold");
        margin=config.getDouble("margin");
        if(!"rf_binary_v2".equals(config.getString("format")) || length!=vocab.length() || labels.length()!=20)
            throw new IllegalArgumentException("Install matching V2 files");
        byte[] bytes=read(c,"repairflow_model.tflite");model=ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());model.put(bytes).rewind();
        interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2));
        try {
            interpreter.resizeInput(0,new int[]{1,length});interpreter.allocateTensors();
            if(!Arrays.equals(interpreter.getInputTensor(0).shape(),new int[]{1,length}) || !Arrays.equals(interpreter.getOutputTensor(0).shape(),new int[]{1,labels.length()}))throw new IllegalArgumentException("Model tensor shape mismatch");
        } catch(RuntimeException ex){interpreter.close();throw ex;}
    }
    private void mark(float[] x,String key){
        int i=vocab.optInt(key,-1);
        if(i>=0&&i<x.length)x[i]=1f;
    }
    public Prediction predict(String input) throws Exception {
        String norm=input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();
        if(norm.isEmpty())return new Prediction("out_of_scope",0,false);
        String[] tokens=norm.split(" ");
        float[][] x=new float[1][length];
        for(int i=0;i<Math.min(24,tokens.length);i++){
            String word=tokens[i], padded="^"+word+"$";
            mark(x[0],"w:"+word);
            if(i>0)mark(x[0],"b:"+tokens[i-1]+" "+word);
            for(int n=3;n<=5;n++)for(int k=0;k+n<=padded.length();k++)
                mark(x[0],"c:"+padded.substring(k,k+n));
        }
        boolean any=false;
        for(float f:x[0])if(f>0){any=true;break;}
        if(!any)return new Prediction("out_of_scope",0,false);
        float[][] output=new float[1][labels.length()];
        interpreter.run(x,output);
        int best=0;
        for(int i=1;i<output[0].length;i++)if(output[0][i]>output[0][best])best=i;
        float second=0;
        for(int i=0;i<output[0].length;i++)if(i!=best)second=Math.max(second,output[0][i]);
        float score=output[0][best];
        String label=labels.getString(best);
        boolean ok=Float.isFinite(score)&&score>=threshold&&score-second>=margin&&!label.equals("out_of_scope");
        return new Prediction(label,score,ok);
    }
    @Override public void close(){interpreter.close();}
}
