// fullpack.js <gamedir> <heap> [extra jvm args...]: starts the real game the way Prism does, offline, without touching an instance
const fs=require('fs'),path=require('path'),cp=require('child_process');
const P=process.env.APPDATA+'/PrismLauncher',[,,dir,heap,...extra]=process.argv;
const metas=['net.neoforged/21.1.268','net.minecraft/1.21.1','org.lwjgl3/3.3.3'].map(m=>JSON.parse(fs.readFileSync(P+'/meta/'+m+'.json')));
const ok=l=>!l.rules||l.rules.reduce((a,r)=>(!r.os||r.os.name==='windows')?r.action==='allow':a,false);
const file=n=>{let [c,e]=n.split('@');const[g,a,v,k]=c.split(':');return `${P}/libraries/${g.replace(/\./g,'/')}/${a}/${v}/${a}-${v}${k?'-'+k:''}.${e||'jar'}`;};
const seen=new Set(),cpath=[];
for(const m of metas)for(const l of m.libraries||[]){if(!ok(l))continue;const key=l.name.split(':').filter((_,i)=>i!==2).join(':');if(seen.has(key))continue;seen.add(key);const f=file(l.name);if(!fs.existsSync(f)){console.log('missing '+l.name);continue;}cpath.push(f);}
const mc=P+'/libraries/com/mojang/minecraft/1.21.1/minecraft-1.21.1-client.jar';cpath.push(mc);
const nf=metas[0],inst=(nf.mavenFiles||[]).find(l=>l.name.includes('installer'));
const args=['-Xms2g','-Xmx'+heap,...(nf['+jvmArgs']||[]),'-Dforgewrapper.librariesDir='+P+'/libraries','-Dforgewrapper.installer='+file(inst.name),'-Dforgewrapper.minecraft='+mc,...extra,'-cp',cpath.join(';'),nf.mainClass];
const game=(nf.minecraftArguments||metas[1].minecraftArguments);
const v={auth_player_name:'Probe',version_name:'1.21.1',game_directory:path.resolve(dir),assets_root:P+'/assets',assets_index_name:metas[1].assetIndex.id,auth_uuid:'00000000000000000000000000000001',auth_access_token:'0',user_type:'legacy',version_type:'release'};
args.push(...game.split(' ').map(a=>a.replace(/\$\{(\w+)\}/g,(_,k)=>v[k]??'')),'--width','1280','--height','720');
const java=P+'/java/java-runtime-delta/bin/java.exe';
const c=cp.spawn(java,args,{cwd:path.resolve(dir),stdio:['ignore','inherit','inherit']});console.log('PID '+c.pid);c.on('exit',x=>{console.log('EXIT '+x);process.exit(x??1);});
