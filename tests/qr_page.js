// docs/install/qr.html's reader, fed with the address the app makes (qr_page_sample.txt, which QrReportTest makes the app match). No form is opened.
const fs=require("fs"),A=require("assert"),[,,page,sample]=process.argv;
const read=new Function(fs.readFileSync(page,"utf8").match(/<script>([^]*?)<\/script>/)[1]+";return read")(),hash=new URL(fs.readFileSync(sample,"utf8").trim()).hash;
const one=(h,en)=>{const r=read(h,en);A(r,h);return{...r,form:new URL(r.url)}};
let r=one(hash,false);const f=r.form.searchParams,E=n=>f.get("entry."+n);
A.equal(r.no,"ABCD-2345");A.equal(r.errs.length,2);A.equal(r.errs[1].name,"앱 멈춤 12초");A.equal(r.rows[1][1],"i30 PD · 가솔린 · DCT");A.equal(r.rows[3][1],"CAN 수신 · OBD 없음 · 폰 연결됨");
A.deepEqual([...f.keys()],["usp","entry.608256431","entry.982317182","entry.1982121629","entry.2115638557"]);
A.equal(E(982317182),"test-1226c-0123abcd");A.equal(E(1982121629),"eng.vmadmin.20260114.084130");
A(E(2115638557).startsWith("신고 번호: ABCD-2345\npd_kr 가솔린 DCT\nCAN 수신 · OBD 없음 · 폰 연결됨\nC "));A.equal(E(2115638557).split("\n").length,5);
A.equal(one(hash.replace(/~/g,"%7E"),false).form.href,r.form.href);
const car=(c,g,en)=>one(`#1~ABCD-2345~v1~b~${c}~${g}~000`,en).rows[1][1];
A.equal(car("lffl_kr","PAT",false),"쏘나타 뉴 라이즈 · 가솔린 · 자동");A.equal(car("ad_kr","DDCT",true),"Avante AD · Diesel · DCT");A.equal(car("pd_kr","PMT",false),"i30 PD · 가솔린 · 수동");A.equal(car("ig_kr","PAT",true),"Grandeur IG · Petrol · Auto");
A.equal(car("constructor","PAT",false),"constructor · 가솔린 · 자동");
for(const b of ["","#","#%","#2~ABCD-2345~a~b~c~PDCT~101","#1~ABCD-2345~<b>~b~c~PDCT~101","#1~ABCD-2345~%3Cb%3E~b~c~PDCT~101","#1~ABCO-2345~a~b~c~PDCT~101","#1~ABCD-2345~a~b~c~PDCT","#1~ABCD-2345~a&entry.1=x~b~c~PDCT~101"])A.equal(read(b,false),null,b);
console.log("PASS qr_page");
