package app.ray.player.bridge;
public final class CallSessionTest {
    public static void main(String[] args) {
        CallSession c = new CallSession();
        c.identity(1,null,"123",10);
        assert c.state()==0 && c.label().isEmpty();
        c.begin(1,20);
        c.begin(1,30);
        assert c.label().equals("123");
        assert c.allowCommand(true,50);
        c.online(100);
        c.identity(1,"Иван",null,120);
        c.begin(1,130);
        assert c.state()==2 && c.label().equals("Иван • 123");
        assert !c.allowCommand(false,150);
        assert !c.allowCommand(true,1000);
        assert c.allowCommand(false,1100);
        c.end();
        c.identity(1,"late",null,1200);
        assert c.state()==0 && !c.allowCommand(false,1400);
        c.begin(3,1500);
        assert c.label().isEmpty() && c.state()==3;
        c.online(1600);
        c.identity(3,null,"456",1700);
        assert c.state()==2 && c.label().equals("456");
        c.end();
        c.identity(1,"old",null,1800);
        c.begin(1,5000);
        assert c.label().isEmpty();
        c.end();
        c.online(6000);
        assert c.state()==2;
        System.out.println("Call session checks passed");
    }
}
