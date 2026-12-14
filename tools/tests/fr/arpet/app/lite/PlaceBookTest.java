package fr.arpet.app.lite;

import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import fr.arpet.core.Vec2;

public final class PlaceBookTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static final long MS=1_000_000L;
    static GroundFlow.Frame frame(int seed,int dx,int dy,int covered,double brightness){
        var rng=new Random(seed);
        byte[] source=new byte[128*192];
        rng.nextBytes(source);
        byte[] grey=new byte[128*192];
        for(int j=0;j<192;j++)for(int i=0;i<128;i++){
            int y=j+dy,x=i+dx,l=j*128+i;
            if(x<0||x>=128||y<0||y>=192||i<covered){grey[l]=(byte)123;continue;}
            int v=source[y*128+x]&255;
            grey[l]=(byte)Math.min(255,Math.round(v*brightness+13));
        }
        return new GroundFlow.Frame(128,192,grey,MotionFixture.orientation(0,.62,0),
            MotionFixture.CROP,1.3,1,new Vec2(0,0));
    }
    public static void main(String[] args) throws IOException {
        var a=PlacePrint.extract(frame(511,0,0,0,.8),null);
        var b=PlacePrint.extract(frame(511,-7,4,36,.57),null);
        var other=PlacePrint.extract(frame(411,0,0,0,.8),null);
        int score=PlacePrint.consensus(a,b);
        check(score>=10,"partial with light and translation "+score);
        for(int i=0;i<128;i++)check(PlacePrint.consensus(a,PlacePrint.extract(frame(752+i,1,1,0,.72),null))<7,"false return");
        var flat=frame(99,0,0,128,1);
        check(!PlacePrint.extract(flat,null).usable(),"flat");
        check(!PlacePrint.extract(DepthSweepTest.view(0,3).image(),null).usable(),"blur");
        byte[] labels=new byte[128*192],confidences=new byte[128*192];
        Arrays.fill(labels,(byte)SceneObjects.PERSON);Arrays.fill(confidences,(byte)242);
        check(!PlacePrint.extract(frame(511,0,0,0,.8),SceneObjects.components(128,192,labels,confidences)).usable(),"person");
        var book=new PlaceBook();
        book.observe(a,1000*MS);book.observe(a,1500*MS);
        check(book.size()==0&&book.captured()==1,"only volatile until selection");
        check(book.remember("Bibliothèque",1800*MS),"explicit");
        check(book.views()==1,"include views from before selection");
        book.discontinuity();
        check(book.learning()&&!book.observe(a,22000*MS).changed(),"selection survives pauses and duplicates");
        var empty=new PlaceBook();
        empty.remember("Escalier",100*MS);empty.discontinuity();
        for(int i=1;i<=29;i++){
            var view=PlacePrint.extract(frame(700+i,0,0,0,.8),null);
            check(empty.observe(view,i*15000*MS).changed(),"no duration or view quota");
        }
        check(empty.views()==29&&empty.learning(),"entire scene");
        var more=PlaceBook.decode(empty.encode());
        more.remember("  escalier   ",600000*MS);
        more.observe(a,630000*MS);
        check(more.size()==1&&more.views()==30&&more.summary()[0].visits()==2,"same room across launches");
        check(!more.observe(a,630400*MS).known(),"no self confirmation after manual selection");
        var selected=PlaceBook.decode(more.encode());selected.remember("Escalier",630500*MS);
        check(!selected.observe(a,631000*MS).known()&&selected.observe(a,631400*MS).known(),
            "old views still queried after selection");
        more.interrupt();more.observe(other,660000*MS);more.interrupt();
        check(more.captured()==0&&more.views()==30,"decline clears only the draft");
        check(book.size()==1&&book.views()==1,"unique view");
        var sparse=new PlacePrint.Signature(Arrays.copyOf(a.points(),14));
        var staticRoom=new PlaceBook();
        staticRoom.remember("Bibliothèque",1_000*MS);
        for(int i=1;i<=8;i++)staticRoom.observe(sparse,(1_000+400*i)*MS);
        check(staticRoom.views()==1,"sparse static view must leave room for other angles");
        var replay=PlaceBook.decode(staticRoom.encode());
        replay.remember("Bibliothèque",5_000*MS);
        replay.observe(sparse,5_300*MS);replay.observe(sparse,5_600*MS);
        check(replay.views()==1,"reopening with same sparse view does not fill the book");
        var raw=book.encode();
        check(raw.length<1850,"one print stays below 1.85 kB");
        var restored=PlaceBook.decode(raw);
        check(!restored.observe(b,2700*MS).known(),"no instant match");
        var ok=restored.observe(b,3100*MS);
        check(ok.known()&&ok.visits()==2&&ok.name().equals("Bibliothèque"),"revisit");
        check(restored.observe(b,3800*MS).visits()==2,"one visit");
        check(restored.summary()[0].equals(new PlaceBook.Info("Bibliothèque",1,2)),"local summary");
        check(!restored.observe(other,7900*MS).known(),"expired match");
        check(restored.suggested().equals("Bibliothèque"),"confirmed suggestion persists");
        restored.interrupt();
        check(restored.remember("Salle",8100*MS),"second room");
        restored.observe(a,8450*MS);
        check(restored.observe(other,8900*MS).changed(),"second room views");
        check(restored.size()==2,"room count");
        restored.forget("Salle");
        check(restored.size()==1,"forget one");
        restored.clear();
        check(PlaceBook.decode(restored.encode()).size()==0,"erase");
        raw[144]^=1;
        try{PlaceBook.decode(raw);throw new AssertionError("corruption");}catch(IOException expected){}
        System.out.println("Lieux · "+score+" correspondances en vue partielle, 128 contre-exemples, relecture, refus et oubli");
    }
}
