import java.io.*;
import java.util.*;
import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*;

/** android.jar with every body answering 0 / null instead of "Stub!": AndroidZero in.jar out.jar [getWidth=800 createBitmap=new ...] (an int
 *  method's own answer, or a new object of the class it returns). */
public final class AndroidZero {
    static final Map<String,String> OWN=new HashMap<String,String>();
    public static void main(String[] a)throws Exception{
        for(int i=2;i<a.length;i++){String[] k=a[i].split("=");OWN.put(k[0],k[1]);}
        try(ZipFile in=new ZipFile(a[0]);ZipOutputStream out=new ZipOutputStream(new FileOutputStream(a[1]))){
            for(Enumeration<? extends ZipEntry> e=in.entries();e.hasMoreElements();){ZipEntry z=e.nextElement();
                if(!z.getName().endsWith(".class")||z.getName().startsWith("java/")||z.getName().startsWith("javax/"))continue;
                out.putNextEntry(new ZipEntry(z.getName()));out.write(zero(in.getInputStream(z).readAllBytes()));out.closeEntry();}}
    }
    static byte[] zero(byte[] b){
        ClassWriter w=new ClassWriter(0);
        new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM8,w){
            @Override public MethodVisitor visitMethod(int f,final String n,final String d,String s,String[] x){
                MethodVisitor to=super.visitMethod(f&~Opcodes.ACC_NATIVE,n,d,s,x);
                if((f&Opcodes.ACC_NATIVE)!=0){to.visitCode();back(to,d);to.visitMaxs(2,(Type.getArgumentsAndReturnSizes(d)>>2));to.visitEnd();return null;}
                return new MethodVisitor(Opcodes.ASM8,to){   // the stub's "throw new RuntimeException("Stub!")" out, a return in
                    boolean cut;
                    @Override public void visitTypeInsn(int o,String t){if(o==Opcodes.NEW&&t.equals("java/lang/RuntimeException"))cut=true;else super.visitTypeInsn(o,t);}
                    @Override public void visitLdcInsn(Object v){if(!cut)super.visitLdcInsn(v);}
                    @Override public void visitMethodInsn(int o,String c,String m,String t,boolean i){if(!cut)super.visitMethodInsn(o,c,m,t,i);}
                    @Override public void visitInsn(int o){
                        if(!cut){super.visitInsn(o);return;}if(o!=Opcodes.ATHROW)return;cut=false;
                        String own=OWN.get(n);
                        if(own!=null&&d.equals("()I")){super.visitIntInsn(Opcodes.SIPUSH,Integer.parseInt(own));super.visitInsn(Opcodes.IRETURN);}
                        else if("new".equals(own)){String t=Type.getReturnType(d).getInternalName();super.visitTypeInsn(Opcodes.NEW,t);super.visitInsn(Opcodes.DUP);super.visitMethodInsn(Opcodes.INVOKESPECIAL,t,"<init>","()V",false);super.visitInsn(Opcodes.ARETURN);}
                        else back(mv,d);}};}},0);
        return w.toByteArray();
    }
    static void back(MethodVisitor m,String d){
        switch(Type.getReturnType(d).getSort()){
            case Type.VOID:m.visitInsn(Opcodes.RETURN);break;
            case Type.LONG:m.visitInsn(Opcodes.LCONST_0);m.visitInsn(Opcodes.LRETURN);break;
            case Type.FLOAT:m.visitInsn(Opcodes.FCONST_0);m.visitInsn(Opcodes.FRETURN);break;
            case Type.DOUBLE:m.visitInsn(Opcodes.DCONST_0);m.visitInsn(Opcodes.DRETURN);break;
            case Type.ARRAY:case Type.OBJECT:m.visitInsn(Opcodes.ACONST_NULL);m.visitInsn(Opcodes.ARETURN);break;
            default:m.visitInsn(Opcodes.ICONST_0);m.visitInsn(Opcodes.IRETURN);}
    }
}
