// node tools/lab-check.js FOLDER [scene] [rows] : reads the .tsv files of "tools/lab.sh track" and lists sliding feet, feet under the ground and pops, for each person.
const fs=require('fs'),dir=process.argv[2],only=process.argv[3];
const A={};for(const f of fs.readdirSync(dir).filter(f=>f.endsWith('.tsv')))for(const l of fs.readFileSync(dir+'/'+f,'utf8').split('\n')){const c=l.split('\t');if(c.length<33)continue;if(only&&c[1]!==only)continue;(A[c[1]+' '+c[2]]??=[]).push(c.map((v,i)=>i==1||i==2?v:+v));}
const rows=[];let pops=[];
for(const k in A){const r=A[k].sort((a,b)=>a[0]-b[0]);const sec={};
 for(let i=1;i<r.length;i++){const a=r[i-1],b=r[i],dt=b[0]-a[0];if(dt<=0||dt>0.1)continue;const air=r.some((q,j)=>Math.abs(j-i)<14&&Math.abs(q[0]-b[0])<0.55&&q[4]<b[4]-0.04&&Math.hypot(q[3]-b[3],q[5]-b[5])<1.2);if(air)continue;const move=Math.hypot(b[3]-a[3],b[5]-a[5]);if(move>2||Math.abs(b[4]-a[4])>1.5)continue;
  const s=sec[Math.floor(b[0])]??={n:0,down:0,slide:0,way:0,under:0,max:0};s.n++;s.way+=move;
  const feet=[7,19].map(o=>{let best=9,low=9,lowb=9;for(let c=0;c<4;c++){const p=o+c*3;best=Math.min(best,Math.hypot(b[p]-a[p],b[p+2]-a[p+2]));low=Math.min(low,a[p+1]-a[4]);lowb=Math.min(lowb,b[p+1]-b[4]);}return{best,low,lowb};});
  const down=feet.filter(f=>Math.abs(f.low)<0.07&&Math.abs(f.lowb)<0.07);
  if(down.length){s.down++;const v=Math.min(...down.map(f=>f.best));s.slide+=v;s.max=Math.max(s.max,v/dt);}
  s.under=Math.min(s.under,...feet.map(f=>f.lowb));
  let pop=0;for(let o=7;o<31;o+=3)pop=Math.max(pop,Math.hypot(b[o]-a[o]-(b[3]-a[3]),b[o+1]-a[o+1]-(b[4]-a[4]),b[o+2]-a[o+2]-(b[5]-a[5])));
  if(pop>0.45+1.1*move)pops.push([b[0].toFixed(2),k,pop.toFixed(2)]);
 }
 for(const t in sec){const s=sec[t];rows.push({t:+t,k,slide:s.slide/(s.n/24),way:s.way/(s.n/24),under:s.under,down:s.down/s.n});}}
const bad=rows.filter(r=>r.slide>0.25).sort((a,b)=>b.slide-a.slide);
const by={};for(const r of rows){const s=by[r.k]??={k:r.k,from:r.t,to:r.t,slide:0,worst:0,under:0,n:0,way:0};s.from=Math.min(s.from,r.t);s.to=Math.max(s.to,r.t);s.slide+=r.slide;s.worst=Math.max(s.worst,r.slide);s.under=Math.min(s.under,r.under);s.n++;s.way+=r.way;}
console.log('actor | secs | mean slide b/s | worst second | mean speed | deepest under own ground');
for(const s of Object.values(by).filter(s=>s.worst>0.2||s.under<-0.12).sort((a,b)=>b.worst-a.worst).slice(0,+process.argv[4]||60))console.log(s.k.padEnd(28),(s.from+'-'+s.to).padEnd(9),(s.slide/s.n).toFixed(2),s.worst.toFixed(2),(s.way/s.n).toFixed(2),s.under.toFixed(2));
console.log('actor-seconds',rows.length,'with slide>0.25:',bad.length,'pops',pops.length);console.log(pops.slice(0,25).map(p=>p.join(' ')).join('\n'));
