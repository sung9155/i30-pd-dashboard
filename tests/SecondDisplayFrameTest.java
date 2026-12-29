import com.i30pd.seconddisplay.Frame;

/** apps/seconddisplay: the outlet's lines (a recording's "<ms> " prefix too) become values by label; protocol 2's hello,
 *  heartbeat and pong are told apart; unknown lines are skipped. */
public final class SecondDisplayFrameTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        Frame f=new Frame();
        check(!f.feed("{\"seq\":1,\"v\":[1.0]}")&&f.values==null,"state before labels is ignored");
        check(!f.feed("{\"hello\":2,\"hz\":10,\"torque\":1,\"keys\":4}")&&f.kind==Frame.HELLO&&f.proto==2&&f.torque==1,"hello");
        check(!f.feed("1796636697380 {\"labels\":[\"엔진 회전수\",\"유온\",\"차량 속도\",\"a \\\"q\\\"\"]}")&&f.kind==Frame.LABELS&&f.labels().length==4,"labels");
        check(f.feed("{\"seq\":8883,\"at\":3777759,\"fuel\":\"PETROL\",\"trans\":\"DCT\",\"shift\":true,\"leds\":3,\"downs\":0,\"v\":[705.0,null,-1.5E-4,2]}")&&f.kind==Frame.STATE,"state");
        check(f.values.get("엔진 회전수")==705.0&&!f.values.containsKey("유온")&&f.values.get("차량 속도")==-1.5E-4&&f.values.get("a \"q\"")==2.0,"values: "+f.values);
        check("true".equals(f.fields.get("shift"))&&"3".equals(f.fields.get("leds"))&&"DCT".equals(f.fields.get("trans"))&&"8883".equals(f.fields.get("seq")),"fields: "+f.fields);
        check(!f.feed("{\"lane\":5}")&&f.kind==Frame.LANE&&f.lane==5&&Frame.liveOnly(Frame.LANE)&&!f.feed("{\"lane\":0}")&&f.lane==0&&!f.feed("{\"lane\":x}")&&f.lane==0,"크루즈 · 차로");
        check(!f.feed("{\"hb\":3777760}")&&f.kind==Frame.HEARTBEAT,"heartbeat");
        check(!f.feed("{\"pong\":1234}")&&f.kind==Frame.PONG&&f.pong==1234,"pong");
        check(!f.feed("{\"ack\":\"rec\",\"on\":true}")&&f.kind==Frame.ACK,"ack");
        check(!f.feed("{\"later\":1}")&&f.kind==Frame.NONE&&!f.feed("garbage")&&!f.feed(null)&&f.values.get("엔진 회전수")==705.0,"unknown lines keep the last values");
        check(Frame.ping(5).equals("{\"cmd\":\"ping\",\"t\":5}")&&Frame.rec(false).equals("{\"cmd\":\"rec\",\"on\":false}"),"commands");
        check(f.feed("{\"seq\":8884,\"v\":[1e309,NaN,-1e309,3]}")&&!f.values.containsKey("엔진 회전수")&&!f.values.containsKey("유온")&&!f.values.containsKey("차량 속도")&&f.values.get("a \"q\"")==3.0,"non-finite values dropped: "+f.values);
        {java.io.BufferedReader r=new java.io.BufferedReader(new java.io.StringReader("a\r\n"+new String(new char[40]).replace('\0','x')+"\nb\nlast"));StringBuilder lb=new StringBuilder();
            check("a".equals(Frame.readLine(r,lb,32))&&"".equals(Frame.readLine(r,lb,32))&&"b".equals(Frame.readLine(r,lb,32))&&"last".equals(Frame.readLine(r,lb,32))&&Frame.readLine(r,lb,32)==null,"bounded lines: long one skipped, the rest kept");}
        System.out.println("PASS: SecondDisplayFrameTest");
    }
}
