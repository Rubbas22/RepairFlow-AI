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

/** Runs the student's locally trained TFLite artifact. No API or keyword override. */
public final class RepairIntentModel implements AutoCloseable {
    private static final String ROOT = "repairflow_ai/";
    private final JSONObject vocab;
    private final JSONArray labels;
    private final ByteBuffer model;
    private final Interpreter interpreter;
    private final int length;
    private final double threshold;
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
        length=config.getInt("max_length");threshold=config.getDouble("confidence_threshold");
        if(length!=24 || labels.length()!=20 || config.getInt("pad_id")!=0 || config.getInt("unk_id")!=1)throw new IllegalArgumentException("Unexpected model configuration");
        byte[] bytes=read(c,"repairflow_model.tflite");model=ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());model.put(bytes).rewind();
        interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2));
        try {
            interpreter.resizeInput(0,new int[]{1,length});interpreter.allocateTensors();
            if(!Arrays.equals(interpreter.getInputTensor(0).shape(),new int[]{1,length}) || !Arrays.equals(interpreter.getOutputTensor(0).shape(),new int[]{1,labels.length()}))throw new IllegalArgumentException("Model tensor shape mismatch");
        } catch(RuntimeException ex){interpreter.close();throw ex;}
    }
    public Prediction predict(String input) throws Exception {
        String norm=input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();
        if(norm.isEmpty())return new Prediction("out_of_scope",0,false);
        String[] tokens=norm.split("\\s+");int[][] encoded=new int[1][length];int known=0;
        for(int i=0;i<Math.min(tokens.length,length);i++){encoded[0][i]=vocab.optInt(tokens[i],1);if(encoded[0][i]>1)known++;}
        if(known==0)return new Prediction("out_of_scope",0,false);
        float[][] output=new float[1][labels.length()];interpreter.run(encoded,output);
        int best=0;for(int i=1;i<output[0].length;i++)if(output[0][i]>output[0][best])best=i;
        float score=output[0][best];String intent=labels.getString(best);
        return new Prediction(intent,score,Float.isFinite(score)&&score>=threshold&&!intent.equals("out_of_scope"));
    }
    @Override public void close(){interpreter.close();}
}
