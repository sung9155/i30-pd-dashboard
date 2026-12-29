package com.veloster.navipatch;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.MethodReference;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.instruction.*;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/** The navigation patch without factory files: wrappers on stand-in classes, and the V1 signature (NaviPatcher, ApkV1Signer). */
public class NaviPatchTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 /** The cluster entry points: the bridge gets a copy, then the factory method runs (v2 adds the raw ADAS paths). */
 static final Set<String> COPY_FIRST=new java.util.HashSet<String>(Arrays.asList("mainParserToIL","sendClusterData","sendClusterADASParser","sendClusterADASUnited","sendClusterADAS20"));
 static Method stand(String cls,String name,String... params){
  List<ImmutableMethodParameter> ps=new ArrayList<ImmutableMethodParameter>();for(String p:params)ps.add(new ImmutableMethodParameter(p,(Set<org.jf.dexlib2.iface.Annotation>)null,null));
  List<ImmutableInstruction> code=Arrays.<ImmutableInstruction>asList(new ImmutableInstruction11n(Opcode.CONST_4,0,7),new ImmutableInstruction10x(Opcode.RETURN_VOID));
  return new ImmutableMethod(cls,name,ps,"V",0x9,(Set<org.jf.dexlib2.iface.Annotation>)null,(Set<org.jf.dexlib2.HiddenApiRestriction>)null,new ImmutableMethodImplementation(params.length+1,code,null,null));
 }
 static byte[] dex(List<ClassDef> classes)throws IOException{DexPool pool=new DexPool(Opcodes.forApi(17));for(ClassDef c:classes)pool.internClass(c);MemoryDataStore m=new MemoryDataStore();pool.writeTo(m);return Arrays.copyOf(m.getData(),m.getSize());}
 /** A binary manifest: an empty string pool, a resource map naming string 0 android:versionCode, then the start
  *  tag with an unmapped attribute and android:versionCode = code. */
 static byte[] axml(int code){
  java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(8+28+12+76).order(java.nio.ByteOrder.LITTLE_ENDIAN);
  b.putShort((short)3).putShort((short)8).putInt(124);
  b.putShort((short)1).putShort((short)28).putInt(28).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0);
  b.putShort((short)0x180).putShort((short)8).putInt(12).putInt(0x0101021b);
  b.putShort((short)0x102).putShort((short)16).putInt(76).putInt(1).putInt(-1);
  b.putInt(-1).putInt(9).putShort((short)20).putShort((short)20).putShort((short)2).putShort((short)0).putShort((short)0).putShort((short)0);
  b.putInt(-1).putInt(5).putInt(-1).putShort((short)8).put((byte)0).put((byte)0x10).putInt(77);
  b.putInt(-1).putInt(0).putInt(-1).putShort((short)8).put((byte)0).put((byte)0x10).putInt(code);
  return b.array();
 }
 public static void main(String[] a)throws Exception{
  // stand-ins for the four factory classes, each method body "const/4 v0, 7; return-void"
  Map<String,List<Method>> byClass=new LinkedHashMap<String,List<Method>>();
  for(NaviPatcher.Wrap w:NaviPatcher.WRAPS){if(!byClass.containsKey(w.cls))byClass.put(w.cls,new ArrayList<Method>());byClass.get(w.cls).add(stand(w.cls,w.name,w.params));}
  byClass.get(NaviPatcher.POPUP).add(stand(NaviPatcher.POPUP,"requestScreenCapture"));
  List<ClassDef> classes=new ArrayList<ClassDef>();
  // 0x30001: public plus dexopt's pre-verified / optimised marks, as an odex carries them
  for(Map.Entry<String,List<Method>> e:byClass.entrySet())classes.add(new ImmutableClassDef(e.getKey(),0x30001,"Ljava/lang/Object;",null,null,null,null,null,e.getValue(),null));
  byte[] bridge=dex(Collections.<ClassDef>singletonList(new ImmutableClassDef(NaviPatcher.BRIDGE,0x11,"Ljava/lang/Object;",null,null,null,null,null,
    Collections.singletonList(stand(NaviPatcher.BRIDGE,"hide")),null)));
  final List<String> log=new ArrayList<String>();final List<Integer> pct=new ArrayList<Integer>();
  NaviPatcher.Result r=NaviPatcher.rewrite(classes,null,null,bridge,new NaviPatcher.Log(){public void line(String s){log.add(s);}public void progress(int p){pct.add(p);}});
  check(!pct.isEmpty()&&pct.get(pct.size()-1)==100,"progress ends at 100: "+pct);
  for(int i=1;i<pct.size();i++)check(pct.get(i)>=pct.get(i-1),"progress never goes back: "+pct);
  check(r.wrapped.size()==NaviPatcher.WRAPS.size()&&r.deodexedMethods==0,"all entry points wrapped, nothing to deodex: "+r.wrapped);
  DexBackedDexFile out=new DexBackedDexFile(Opcodes.forApi(17),r.dex);
  Map<String,Method> ms=new HashMap<String,Method>();boolean bridgeIn=false;
  for(ClassDef c:out.getClasses()){if(c.getType().equals(NaviPatcher.BRIDGE))bridgeIn=true;for(Method m:c.getMethods())ms.put(c.getType()+"->"+m.getName(),m);}
  check(bridgeIn,"bridge classes merged");
  for(ClassDef c:out.getClasses())check((c.getAccessFlags()&~0xffff)==0,"no dexopt marks left in class flags: "+c.getType()+" "+Integer.toHexString(c.getAccessFlags()));
  for(NaviPatcher.Wrap w:NaviPatcher.WRAPS){
   Method orig=ms.get(w.cls+"->"+w.orig()),wrap=ms.get(w.cls+"->"+w.name);
   check(orig!=null&&wrap!=null,"renamed original and wrapper: "+w.name);
   List<Instruction> o=new ArrayList<Instruction>();for(Instruction i:orig.getImplementation().getInstructions())o.add(i);
   check(o.size()==2&&o.get(0).getOpcode()==Opcode.CONST_4,"the factory body is unchanged under its new name: "+w.name);
   List<String> calls=new ArrayList<String>();
   for(Instruction i:wrap.getImplementation().getInstructions())if(i.getOpcode()==Opcode.INVOKE_STATIC){MethodReference m=(MethodReference)((ReferenceInstruction)i).getReference();calls.add(m.getDefiningClass()+"->"+m.getName());}
   List<String> want=w.bridge==null?Arrays.asList(NaviPatcher.BRIDGE+"->hide",w.cls+"->"+w.orig())
     :COPY_FIRST.contains(w.name)?Arrays.asList(NaviPatcher.BRIDGE+"->"+w.bridge,w.cls+"->"+w.orig())
     :Collections.singletonList(NaviPatcher.BRIDGE+"->"+w.bridge);
   check(calls.equals(want),"wrapper calls of "+w.name+": "+calls);
   check(wrap.getImplementation().getRegisterCount()==w.params.length&&(wrap.getAccessFlags()&0x9)==0x9,"wrapper is public static with its parameters only: "+w.name);
  }
  check(ms.containsKey(NaviPatcher.POPUP+"->requestScreenCapture")&&!ms.containsKey(NaviPatcher.POPUP+"->vnOrigRequestScreenCapture"),"other methods untouched");
  {   // asked for on a navigation without the map loop: the same dex as without it, guidance kept
   final List<String> said=new ArrayList<String>();byte[] pace=dex(Collections.<ClassDef>singletonList(new ImmutableClassDef(NaviMapPatch.PACE,0x11,"Ljava/lang/Object;",null,null,null,null,null,Collections.<Method>emptyList(),null)));
   NaviPatcher.Result u=NaviPatcher.rewrite(classes,null,null,bridge,pace,new NaviPatcher.Log(){public void line(String s){said.add(s);}public void progress(int p){}});
   check(Arrays.equals(u.dex,r.dex)&&!NaviPatcher.hasMapPace(u.dex)&&said.toString().contains("factory timing kept"),"map pacing that does not fit: the plain patch, byte for byte");}
  try{NaviPatcher.rewrite(classes.subList(1,classes.size()),null,null,bridge,new NaviPatcher.Log(){public void line(String s){}public void progress(int p){}});check(false,"a missing class must be refused");}
  catch(NaviPatcher.Refused expected){}
  try{List<ClassDef> twice=new ArrayList<ClassDef>(classes);twice.add(new DexBackedDexFile(Opcodes.forApi(17),bridge).getClasses().iterator().next());
   NaviPatcher.rewrite(twice,null,null,bridge,new NaviPatcher.Log(){public void line(String s){}public void progress(int p){}});check(false,"an already patched navigation must be refused");}
  catch(NaviPatcher.Refused expected){}

  // V1 signature: MANIFEST / SF digests and the PKCS#7 signature, with a throwaway key
  Path tmp=Files.createTempDirectory("vn-sign");
  try{
   Process kt=new ProcessBuilder(Paths.get(System.getProperty("java.home"),"bin","keytool").toString(),"-genkeypair","-keyalg","RSA","-keysize","2048","-alias","k",
     "-dname","CN=test","-validity","2","-storetype","PKCS12","-keystore",tmp.resolve("k.p12").toString(),"-storepass","password","-keypass","password").redirectErrorStream(true).start();
   check(kt.waitFor()==0,"keytool");
   KeyStore ks=KeyStore.getInstance("PKCS12");try(InputStream in=Files.newInputStream(tmp.resolve("k.p12"))){ks.load(in,"password".toCharArray());}
   PrivateKey key=(PrivateKey)ks.getKey("k","password".toCharArray());X509Certificate cert=(X509Certificate)ks.getCertificate("k");
   LinkedHashMap<String,ApkV1Signer.Entry> e=new LinkedHashMap<String,ApkV1Signer.Entry>();
   e.put("AndroidManifest.xml",new ApkV1Signer.Entry(new byte[]{1,2,3},ZipEntry.DEFLATED));
   e.put("resources.arsc",new ApkV1Signer.Entry(new byte[500],ZipEntry.STORED));
   e.put("classes.dex",new ApkV1Signer.Entry(r.dex,ZipEntry.DEFLATED));
   e.put("META-INF/OLD.SF",new ApkV1Signer.Entry(new byte[]{9},ZipEntry.DEFLATED));
   ByteArrayOutputStream apk=new ByteArrayOutputStream();ApkV1Signer.sign(e,key,cert,apk);
   Map<String,byte[]> z=new LinkedHashMap<String,byte[]>();
   try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(apk.toByteArray()))){for(ZipEntry x;(x=in.getNextEntry())!=null;){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);z.put(x.getName(),b.toByteArray());}}
   check(new ArrayList<String>(z.keySet()).equals(Arrays.asList("META-INF/MANIFEST.MF","META-INF/CERT.SF","META-INF/CERT.RSA","AndroidManifest.xml","resources.arsc","classes.dex")),"entries and order, old signature dropped: "+z.keySet());
   String mf=new String(z.get("META-INF/MANIFEST.MF"),"UTF-8"),sf=new String(z.get("META-INF/CERT.SF"),"UTF-8");
   check(mf.contains("Name: classes.dex\r\nSHA1-Digest: "+ApkV1Signer.b64sha1(r.dex)+"\r\n"),"manifest digest of an entry");
   check(sf.contains("SHA1-Digest-Manifest: "+ApkV1Signer.b64sha1(z.get("META-INF/MANIFEST.MF"))),"signature file digest of the manifest");
   Signature s=Signature.getInstance("SHA1withRSA");s.initSign(key);s.update(z.get("META-INF/CERT.SF"));byte[] sig=s.sign();
   byte[] rsa=z.get("META-INF/CERT.RSA");check(Arrays.equals(Arrays.copyOfRange(rsa,rsa.length-sig.length,rsa.length),sig),"PKCS#7 ends with the RSA signature of CERT.SF");
   Signature v=Signature.getInstance("SHA1withRSA");v.initVerify(cert.getPublicKey());v.update(z.get("META-INF/CERT.SF"));check(v.verify(sig),"signature verifies with the certificate");
   check(new String(ApkV1Signer.wrap("Name: "+new String(new char[100]).replace('\0','a')),"UTF-8").contains("\r\n "),"long manifest lines wrap at 72 bytes");
  }finally{try(java.util.stream.Stream<Path> w=Files.walk(tmp)){w.sorted(Comparator.reverseOrder()).forEach(p->p.toFile().delete());}}
  // i30 PD: the patch one versionCode above the factory copy (the boot scan keeps it), same length, the source untouched
  byte[] m=axml(1),m2=NaviPatcher.withVersionCode(m,2);
  check(NaviPatcher.versionCode(m)==1&&NaviPatcher.versionCode(m2)==2&&m2.length==m.length&&NaviPatcher.versionCode(m)==1,"versionCode 1 -> 2 in place");
  try{NaviPatcher.versionCode(new byte[]{3,0,8,0,8,0,0,0});check(false,"no manifest tag: refused");}catch(IllegalArgumentException expected){}
  // 원래대로 keeps the data: back up, then uninstall (a downgrade wipes the data), then put back and own; no backup = no uninstall
  String sc=NaviPatcher.removeScript("com.mnsoft.navi","/mnt/sdcard/vndashboard/x.tgz");
  int bk=sc.indexOf("tar -czf"),stop=sc.indexOf("VN_NOBACKUP; exit 1"),un=sc.indexOf("pm uninstall"),ex=sc.indexOf("tar -xzf"),own=sc.indexOf("chown -R"),ok=sc.indexOf("VN_RESTORED");
  check(bk>=0&&bk<stop&&stop<un&&un<ex&&ex<own&&own<ok,"remove script order: "+sc);
  check(sc.contains("readlink /data/data/com.mnsoft.navi/lib")&&sc.indexOf("readlink")<ex,"the lib link Android made is kept over the archive's");
  // backups leave out what the navigation makes again; the engine (BIN) moves aside around the uninstall instead
  String ex1=NaviPatcher.excludes("com.mnsoft.navi");
  for(String x:new String[]{"BIN","cache","HippoLog","UserData/faultLog","UserData/KOR/TPEG"})check(ex1.contains(" --exclude=com.mnsoft.navi/"+x),"left out: "+x);
  for(String x:new String[]{"databases","shared_prefs","UserData"})check(!ex1.contains("com.mnsoft.navi/"+x+" ")&&!ex1.endsWith("com.mnsoft.navi/"+x),"kept: "+x);
  check(sc.indexOf("--exclude=com.mnsoft.navi/BIN")<stop,"the remove backup leaves BIN out too");
  int aside=sc.indexOf("mv /data/data/com.mnsoft.navi/BIN /data/local/tmp/vn-navi-BIN"),back=sc.lastIndexOf("mv /data/local/tmp/vn-navi-BIN /data/data/com.mnsoft.navi/BIN");
  check(stop<aside&&aside<un&&ex<back&&back<own,"BIN aside after the backup, before the uninstall; back after the extract, before chown: "+sc);
  check(sc.indexOf("mv /data/local/tmp/vn-navi-BIN")>un&&sc.indexOf("mv /data/local/tmp/vn-navi-BIN")<ex,"BIN back as soon as the data dir exists again (and once more after the extract)");
  check(NaviPatcher.backupCommand("p","/a.tgz").contains("rm -f /a.tgz"),"a failed archive is deleted");
  // the archive waits on shared storage while the uninstall runs: its SHA-256 right after writing, the same right before root extracts it
  String sumOf="$(busybox sha256sum /mnt/sdcard/vndashboard/x.tgz | busybox cut -d' ' -f1)";
  int sum=sc.indexOf("S="+sumOf+";"),again=sc.indexOf("[ \""+sumOf+"\" = \"$S\" ]"),changed=sc.indexOf("VN_CHANGED");
  check(sum>stop&&sum<aside&&again>un&&again<changed&&changed<ex,"archive hash taken after the backup (before anything is removed), compared before the extract: "+sc);
  // keep the two newest of ours (install and 원래대로 together), by the time in the name; other files never listed
  List<String> old=NaviPatcher.oldBackups(new String[]{"navi-data-20261130-183304.tgz","navi-data-before-remove-20261201-090000.tgz","navi-data-before-restore.tgz",
    "navi-data-20261202-100000.tgz","settings.txt","navi-data-20261129-000000.tgz.part","navi-data-20261203-080000.tgz"},2,"navi-data-20261203-080000.tgz");
  check(old.equals(Arrays.asList("navi-data-before-remove-20261201-090000.tgz","navi-data-20261130-183304.tgz")),"all but the newest other and the one just written: "+old);
  check(NaviPatcher.oldBackups(new String[]{"navi-data-20261130-183304.tgz","navi-data-20261202-100000.tgz"},2,"navi-data-20261202-100000.tgz").isEmpty()&&NaviPatcher.oldBackups(null,2,"x").isEmpty(),"nothing to delete under the limit");
  // NaviPatchService.KEEP_BACKUPS = 1 (upstream 2904562): only the one just written stays
  check(NaviPatcher.oldBackups(new String[]{"navi-data-20261130-183304.tgz","navi-data-before-remove-20261201-090000.tgz","settings.txt","navi-data-20261203-080000.tgz"},1,"navi-data-20261203-080000.tgz")
    .equals(Arrays.asList("navi-data-before-remove-20261201-090000.tgz","navi-data-20261130-183304.tgz")),"keep 1: every other backup of ours goes");
  List<String> clock=NaviPatcher.oldBackups(new String[]{"navi-data-20261130-183304.tgz","navi-data-before-remove-20261129-120000.tgz","navi-data-20261122-155050.tgz"},2,"navi-data-20261122-155050.tgz");
  check(clock.equals(Collections.singletonList("navi-data-before-remove-20261129-120000.tgz")),"a clock behind the old names never deletes the new backup (emulator 2026-11-30): "+clock);
  // 패치 설치 again: the kept patch only when every hash matches
  Properties mk=new Properties();mk.setProperty("version",String.valueOf(NaviPatcher.VERSION));mk.setProperty("source_apk_sha256","a");mk.setProperty("source_odex_sha256","o");mk.setProperty("bridge_sha256","b");
  check(NaviPatcher.canReuse(mk,"a","o","b"),"same files: reuse");
  check(!NaviPatcher.canReuse(mk,"a","o2","b")&&!NaviPatcher.canReuse(mk,"a2","o","b")&&!NaviPatcher.canReuse(mk,"a","o","b2")&&!NaviPatcher.canReuse(mk,"","o","b"),"another odex, apk or bridge: patch again");
  Properties older=(Properties)mk.clone();older.remove("bridge_sha256");check(!NaviPatcher.canReuse(older,"a","o","b"),"a patch from before bridge_sha256: patch again");
  older=(Properties)mk.clone();older.setProperty("version",String.valueOf(NaviPatcher.VERSION-1));check(!NaviPatcher.canReuse(older,"a","o","b"),"an older patch version: patch again");
  // 지도 자주 그리기: off leaves the marker, the reuse and the state as they were; on asks for a new install once
  check(NaviPatcher.VERSION==2&&NaviPatcher.mapPaceLines(null,false).isEmpty()&&NaviPatcher.mapPace(mk)==NaviPatcher.MAP_NONE&&!NaviPatcher.mapPaceStale(false,NaviPatcher.MAP_NONE)&&NaviPatcher.canReuse(mk,"a","o","b",null),"map pacing off: no new marker line, no reinstall asked, the kept patch reused");
  check(NaviPatcher.mapPaceStale(true,NaviPatcher.MAP_NONE)&&!NaviPatcher.canReuse(mk,"a","o","b","p"),"switched on: 다시 설치, not the kept patch");
  Properties on=(Properties)mk.clone();on.load(new java.io.StringReader(NaviPatcher.mapPaceLines("p",true)));
  check(NaviPatcher.mapPace(on)==NaviPatcher.MAP_ON&&!NaviPatcher.mapPaceStale(true,NaviPatcher.MAP_ON)&&NaviPatcher.canReuse(on,"a","o","b","p")&&!NaviPatcher.canReuse(on,"a","o","b","p2"),"in: nothing to do; another pace.dex: patch again");
  check(NaviPatcher.mapPaceStale(false,NaviPatcher.MAP_ON)&&!NaviPatcher.canReuse(on,"a","o","b",null),"switched off again: 다시 설치 without it");
  Properties unfit=(Properties)mk.clone();unfit.load(new java.io.StringReader(NaviPatcher.mapPaceLines("p",false)));
  check(NaviPatcher.mapPace(unfit)==NaviPatcher.MAP_UNFIT&&!NaviPatcher.mapPaceStale(true,NaviPatcher.MAP_UNFIT)&&!NaviPatcher.mapPaceStale(false,NaviPatcher.MAP_UNFIT)&&NaviPatcher.canReuse(unfit,"a","o","b","p")&&NaviPatcher.canReuse(unfit,"a","o","b",null),"does not fit this navigation: the plain patch, never asked again");
  System.out.println("PASS: navigation patch wrappers on stand-in classes ("+NaviPatcher.WRAPS.size()+"), refusals, V1 signature");
 }
}
