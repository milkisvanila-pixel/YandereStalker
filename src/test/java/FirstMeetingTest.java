import com.yanderestalker.ai.Watch;
import com.yanderestalker.chat.Keywords;
import com.yanderestalker.selection.Selection;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class FirstMeetingTest {
    @Test void approach() {
        assertFalse(Watch.shouldFlee(2.5, 0.6,true,false));
        assertTrue(Watch.shouldFlee(4.5, 0.6,false,false));
        assertTrue(Watch.shouldFlee(10, 0.1,false,true));
        assertFalse(Watch.shouldFlee(9, -1,false,false));
    }
    @Test void intentionalChoice() {
        var selection=new Selection();
        var a=UUID.randomUUID();
        for(int i=1;i<=200;i++) selection.accept(a,"time",400L*i,400,1);
        assertFalse(selection.decide());
        for(int i=1;i<=2;i++) {
            selection.accept(a,"gift",1200L*i,1200,5);
            selection.accept(a,"chat",1200L*i,800,4);
        }
        assertTrue(selection.decide());
        assertEquals(a,selection.favorite());
    }
    @Test void tiedPlayersCanStillEarnAttention() {
        var selection=new Selection();
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        selection.accept(a,"gift",0,1200,100);
        selection.accept(b,"gift",0,1200,100);
        assertFalse(selection.decide());
        selection.accept(b,"chat",100,800,4);
        assertTrue(selection.decide());
        assertEquals(b,selection.favorite());
    }
    @Test void russianPhrases() {
        assertFalse(Keywords.rejects("У меня пропал интернет"));
        assertTrue(Keywords.rejects("Нет, оставь меня"));
        assertTrue(Keywords.rejects("Я тебя не  люблю!"));
        assertFalse(Keywords.kind("Сталкер, ты не красивый",false));
        assertTrue(Keywords.kind("Сталкер! Где ты?",false));
        assertFalse(Keywords.kind("Где ты?",false));
    }
}
