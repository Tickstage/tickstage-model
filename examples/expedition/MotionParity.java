package dev.tickstage.model;
import java.nio.file.*;
import java.util.*;
import dev.tickstage.link.skeleton.*;
import static dev.tickstage.link.skeleton.ModelData.*;
import org.joml.Matrix4f;
public class MotionParity {
    static float[] xyz(Vec v){return new float[]{v.x(),v.y(),v.z()};}
    static float[] values(Track t){
        var a=new float[t.samples().size()*3];
        for(int i=0;i<t.samples().size();i++)System.arraycopy(xyz(t.samples().get(i)),0,a,3*i,3);
        return a;
    }
    public static void main(String[] args)throws Exception {
        for (var file:args) {
            var data = BbmodelImporter.compile("rig",Files.readAllBytes(Path.of(file))).model();
            var bones=data.bones().stream().map(b->new Catalog.Bone(b.name(),b.parent(),xyz(b.offset()),xyz(b.rotation()))).toArray(Catalog.Bone[]::new);
            var sockets=new HashMap<String,Catalog.Socket>();
            for(int i=0;i<bones.length;i++) sockets.put("#"+i,new Catalog.Socket(i,new Matrix4f().get(new float[16])));
            float rad=(float)(Math.PI/180);
            data.locators().forEach((name,l)->{
                var o=l.offset();var r=l.rotation();
                sockets.put(name,new Catalog.Socket(l.bone(),new Matrix4f().translate(o.x(),o.y(),o.z()).rotateZYX(r.z()*rad,r.y()*rad,r.x()*rad).get(new float[16])));
            });
            var clips=new TreeMap<String,Catalog.Clip>();
            data.clips().forEach((name,c)->{
                var w=new float[c.weights().size()];
                for(int i=0;i<w.length;i++)w[i]=c.weights().get(i);
                var t=c.tracks().stream().filter(k->k.channel().ordinal()<3).map(k->new Catalog.Track(k.bone(),k.channel().ordinal(),values(k))).toArray(Catalog.Track[]::new);
                clips.put(name,new Catalog.Clip(c.ticks(),c.period(),w,c.delay(),c.replace(),t,null));
            });
            var mixes=new TreeMap<String,Motion.Mix>();
            var fallback=new TreeMap<String,MotionMix.Settings>();
            int j=0;
            for (var name:clips.keySet()) {
                float weight=++j%2==0?.65f:.45f;
                mixes.put(name,new Motion.Mix(weight,j%3==0));
                fallback.put(name,new MotionMix.Settings(weight,j%3==0));
            }
            new MotionMix(fallback).apply(clips);
            var motion=new Motion(null,null,null,null,mixes,null,null,null);
            var extended=new ModelData(data.bones(),data.textures(),data.faces(),data.locators(),data.clips(),motion);
            var ref=new Pose(new Catalog.Rig(bones,new Catalog.Part[0],sockets,clips));
            var test=new SkeletonPose(TmdlCodec.decode(TmdlCodec.encode(extended)));
            test.scale(1.75f); ref.scale(1.75f);
            var rng=new Random(365);
            var names=new ArrayList<>(clips.keySet());
            int checked=0;
            for(int t=0;t<500;t++){
                int layer=rng.nextInt(8),fade=rng.nextInt(15);
                String mask=rng.nextBoolean()?null:bones[rng.nextInt(bones.length)].name();
                if(t%9==0){ref.stop(layer,t,fade);test.stop(layer,t,fade);}
                else if(t%2==0){
                    String clip=names.get(rng.nextInt(names.size())); var mode=SkeletonPose.Mode.values()[rng.nextInt(3)];
                    boolean a=ref.play(layer,clip,ModelApi.Mode.valueOf(mode.name()),t,fade,mask);
                    boolean b=test.play(layer,clip,mode,t,fade,mask);
                    if(a!=b)throw new AssertionError("play");
                }
                if(t%23==0){ref.trackHead(mask,55,40);test.trackHead(mask,55,40);}
                float yaw=rng.nextFloat()*800-400,pitch=rng.nextFloat()*180-90;
                ref.sample(t,yaw,pitch); test.sample(t,0,yaw,pitch);
                for(var id:sockets.keySet()){
                    var want=ref.locator(id);
                    var actual=id.startsWith("#")? test.matrix(Integer.parseInt(id.substring(1))):test.locator(id,new Matrix4f());
                    if(!want.equals(actual,0.00001f)) throw new AssertionError("tick="+t+" "+id+" "+want+" "+actual);
                    checked++;
                }
            }
            System.out.println(file+" ticks=500 bone+locator matrices="+checked+" mismatches=0");
        }
    }
}
