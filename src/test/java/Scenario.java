import com.google.gson.Gson;
import com.yanderestalker.selection.Selection;
import com.yanderestalker.chat.Keywords;
import java.util.UUID;

public class Scenario {
    @org.junit.jupiter.api.Test void choiceSurvivesReload() {
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        Selection s = new Selection();
        assert !s.decide();
        for (int i=0;i<100;i++) s.accept(a,"gift",i,1200,5);
        assert s.score(a)==5;
        assert !Keywords.kind("Привет, Борис",false);
        assert Keywords.kind("Сталкер, ты где?",false);
        assert Keywords.kind("Привет!",true);
        assert !Keywords.kind("Сталкер, не люблю",true);
        s.accept(a,"time",2000,400,25);
        s.accept(b,"chat",2000,800,30);
        assert !s.decide();
        s.accept(b,"gift",3000,1200,5);
        assert s.decide() && b.equals(s.favorite());
        var gson = new Gson();
        s = gson.fromJson(gson.toJson(s),Selection.class);
        assert !s.accept(a,"gift",4000,1200,99);
        assert !s.accept(b,"gift",3100,1200,5);
        s.accept(b,"attack",5000,40,-50);
        assert !s.decide() && b.equals(s.favorite());
    }
    @org.junit.jupiter.api.Test void hugsNeedTrustAndCalm() {
        var b = new com.yanderestalker.relationship.Bond();
        assert !b.canHug();
        for (int i=0;i<5;i++) b.reassure(4);
        assert b.canHug();
        b.adjust(0,0,50,0);
        assert !b.canHug();
        b.adjust(0,0,-100,80);
        assert !b.canHug();
        b.adjust(100,-100,0,-100);
        assert !b.canHug();
        assert b.attachment==100 && b.trust==0;
    }
}
