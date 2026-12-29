package k88;

import java.io.*;
import java.lang.reflect.*;

/** Which of the framework members in a list (smali's "Lclass;->name(args)ret" or "Lclass;->name:type", a line each) this Android does not have. */
public final class Refs {
    private static int at;
    static Class<?> type(String s)throws ClassNotFoundException{
        char c=s.charAt(at++);if(c=='L'){int e=s.indexOf(';',at);String n=s.substring(at,e).replace('/','.');at=e+1;return Class.forName(n,false,Refs.class.getClassLoader());}
        if(c=='[')return Array.newInstance(type(s),0).getClass();
        return c=='I'?int.class:c=='Z'?boolean.class:c=='J'?long.class:c=='B'?byte.class:c=='F'?float.class:c=='D'?double.class:c=='C'?char.class:c=='S'?short.class:void.class;
    }
    static boolean has(Class<?> c,String name,Class<?>[] args,boolean field){
        for(Class<?> k=c;k!=null;k=k.getSuperclass()){
            try{if(field)k.getDeclaredField(name);else if(name.equals("<init>")){k.getDeclaredConstructor(args);}else k.getDeclaredMethod(name,args);return true;}catch(NoSuchFieldException e){}catch(NoSuchMethodException e){}
            for(Class<?> i:k.getInterfaces())if(has(i,name,args,field))return true;
            if(name.equals("<init>"))return false;}
        return c.isInterface()&&has(Object.class,name,args,field);
    }
    public static void main(String[] a)throws Exception{
        BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(a[0]),"UTF-8"));String l;
        while((l=r.readLine())!=null){int k=l.indexOf("->");String m=l.substring(k+2);int p=m.indexOf('(');
            Class<?> c;try{at=0;c=type(l);}catch(Throwable e){System.out.println("class "+l.substring(0,k));continue;}
            try{Class<?>[] args=null;if(p>=0){java.util.ArrayList<Class<?>> t=new java.util.ArrayList<Class<?>>();at=p+1;while(m.charAt(at)!=')')t.add(type(m));args=t.toArray(new Class<?>[0]);}
                if(!c.isArray()&&!has(c,p>=0?m.substring(0,p):m.substring(0,m.indexOf(':')),args,p<0))System.out.println(l);
            }catch(Throwable e){System.out.println(l);}}
    }
}
