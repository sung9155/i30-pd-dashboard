import com.veloster.vehicle.TestFiles;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** 시험 기록 지우기: only the test leftovers by name; settings.txt and other files stay; traces are kept to the newest two. */
public final class TestFilesTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    static File put(File dir,String name,int bytes,long age)throws Exception{File f=new File(dir,name);Files.write(f.toPath(),new byte[bytes]);f.setLastModified(System.currentTimeMillis()-age);return f;}
    public static void main(String[] a)throws Exception{
        File sd=Files.createTempDirectory("i30dashboard").toFile(),diag=Files.createTempDirectory("diagnostics").toFile();
        File settings=put(sd,"settings.txt",100,0),tmp=put(sd,"settings.txt.tmp",5,0),other=put(sd,"maint.csv",7,0);
        put(sd,"dash-p3-12345.trace",3000,0);put(sd,"trace.go",0,0);put(sd,"ecu_temp.csv",400,0);put(sd,"rear_view.log",20,0);put(sd,"rear_view.1.log",30,0);put(sd,"scc_lane.log",40,0);put(sd,"scc_lane.1.log",70,0);put(sd,"media_pos.log",80,0);put(sd,"media_pos.1.log",90,0);
        put(diag,"errors.log",50,0);put(diag,"errors.previous.log",60,0);File keepDiag=put(diag,"other.txt",9,0);
        new File(sd,"dash-dir.trace").mkdir();   // a folder by that name is not a file to delete
        List<File> l=TestFiles.list(sd,diag);
        check(l.size()==11,"eleven test files: "+l);
        check(TestFiles.size(l)==3000+400+50+60+50+110+170,"their size: "+TestFiles.size(l));
        check(!l.contains(settings)&&!l.contains(tmp)&&!l.contains(other)&&!l.contains(keepDiag),"the backup and other files are not listed");
        check(TestFiles.delete(l)==3840&&TestFiles.list(sd,diag).isEmpty(),"deleted");
        check(settings.isFile()&&tmp.isFile()&&other.isFile()&&keepDiag.isFile(),"the rest is still there");
        check(TestFiles.list(null,new File(sd,"none")).isEmpty(),"missing folders: nothing");
        // traces before a new one: the newest keep-1 stay
        File t1=put(sd,"dash-p1-1.trace",1,30000),t2=put(sd,"dash-p1-2.trace",1,20000),t3=put(sd,"dash-p1-3.trace",1,10000);
        TestFiles.pruneTraces(sd,TestFiles.KEEP_TRACES);
        check(t3.isFile()&&!t2.isFile()&&!t1.isFile()&&settings.isFile(),"only the newest trace stays (the new one makes two)");
        check(TestFiles.mb(3*1048576+104858).equals("3.1 MB")&&TestFiles.mb(1500).equals("2 KB")&&TestFiles.mb(0).equals("0 KB"),"sizes");
        System.out.println("PASS "+checks+" test-file checks");
    }
}
