// rcon.js <port> <password>: sends the lines from stdin, "wait N" pauses, retries until the server answers
const net=require('net'),[,,port,pw]=process.argv,lines=require('fs').readFileSync(0,'utf8').split('\n').filter(Boolean);
const pack=(id,t,b)=>{const n=Buffer.byteLength(b),o=Buffer.alloc(14+n);o.writeInt32LE(10+n,0);o.writeInt32LE(id,4);o.writeInt32LE(t,8);o.write(b,12);return o;};
const nap=ms=>new Promise(r=>setTimeout(r,ms));
const until=Date.now()+90000;
(async()=>{let s;for(;;){try{s=await new Promise((ok,no)=>{const c=net.connect(+port,'127.0.0.1',()=>ok(c));c.on('error',no);});break;}catch(e){if(Date.now()>until){console.log('no server');process.exit(1);}await nap(1000);}}
s.on('data',d=>{let i=0;while(i+12<=d.length){const n=d.readInt32LE(i);const t=d.toString('utf8',i+12,i+2+n).replace(/\0/g,'');if(t)console.log(t);i+=4+n;}});s.on('error',()=>{});
s.write(pack(1,3,pw));await nap(300);
for(const l of lines){if(l.startsWith('wait '))await nap(l.slice(5)*1000);else{console.log('> '+l);s.write(pack(2,2,l));await nap(250);}}
await nap(500);s.end();})();
