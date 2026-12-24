package org.teavm.classlib.java.util;

import java.io.IOException;
import java.io.InputStream;

/** java.util.Scanner for TeaVM, as far as the dashboard reads: whole numbers from the drag tree's one text file. */
public class TScanner {
    private final InputStream in;
    public TScanner(InputStream in){this.in=in;}
    public int nextInt(){try{int c;do c=in.read();while(c==' '||c=='\n'||c=='\r'||c=='\t');boolean n=c=='-';if(n)c=in.read();int v=0;for(;c>='0'&&c<='9';c=in.read())v=v*10+c-'0';return n?-v:v;}catch(IOException e){return 0;}}
    public void close(){}
}
