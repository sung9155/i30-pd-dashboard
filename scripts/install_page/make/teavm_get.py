# Maven 없이 TeaVM CLI와 딸린 jar를 Maven Central에서 받는다(sha1 확인)
import urllib.request,xml.etree.ElementTree as E,re,os,hashlib,concurrent.futures as F
B='https://repo1.maven.org/maven2/';N={'m':'http://maven.apache.org/POM/4.0.0'}
def get(u): return urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'curl/8'}),timeout=30).read()
cache={}
def pom(g,a,v):
    k=(g,a,v)
    if k in cache: return cache[k]
    r=E.fromstring(get(f"{B}{g.replace('.','/')}/{a}/{v}/{a}-{v}.pom")); p={};dm={}
    pa=r.find('m:parent',N)
    if pa is not None:
        q=pom(pa.findtext('m:groupId',None,N),pa.findtext('m:artifactId',None,N),pa.findtext('m:version',None,N)); p.update(q[1]);dm.update(q[2])
    for e in r.findall('m:properties/*',N): p[e.tag.split('}')[1]]=(e.text or '').strip()
    p['project.version']=v;p['project.groupId']=g
    f=lambda s: re.sub(r'\$\{([^}]+)\}',lambda m:p.get(m[1],m[0]),s) if s else s
    for d in r.findall('m:dependencyManagement/m:dependencies/m:dependency',N): dm[(f(d.findtext('m:groupId',None,N)),d.findtext('m:artifactId',None,N))]=f(d.findtext('m:version',None,N))
    deps=[]
    for d in r.findall('m:dependencies/m:dependency',N):
        if d.findtext('m:scope','compile',N) in('test','provided','system') or d.findtext('m:optional','false',N)=='true': continue
        G,A=f(d.findtext('m:groupId',None,N)),f(d.findtext('m:artifactId',None,N)); V=f(d.findtext('m:version',None,N)) or dm.get((G,A)); deps.append((G,A,V))
    cache[k]=(deps,p,dm); return cache[k]
seen={};todo=[('org.teavm','teavm-cli','0.14.1'),('org.teavm','teavm-classlib','0.14.1'),('org.teavm','teavm-jso-apis','0.14.1')]
while todo:
    g,a,v=todo.pop(0)
    if (g,a) in seen: continue
    try: d=pom(g,a,v)[0]
    except Exception as e: print("skip",g,a,v,e); continue
    seen[(g,a)]=v; todo+=d
def dl(x):
    (g,a),v=x;u=f"{B}{g.replace('.','/')}/{a}/{v}/{a}-{v}.jar";d=get(u);s=get(u+'.sha1').decode().split()[0]
    assert hashlib.sha1(d).hexdigest()==s,a; open(f'lib/{a}-{v}.jar','wb').write(d); return f'{a}-{v} {len(d)//1024}K'
with F.ThreadPoolExecutor(8) as ex: print('\n'.join(ex.map(dl,seen.items())))
