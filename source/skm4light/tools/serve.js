// serve.js <pack folder> <port>: a packwiz pack on http://localhost:<port>/pack.toml
const http=require('http'),fs=require('fs'),path=require('path'),root=path.resolve(process.argv[2]);
http.createServer((q,r)=>{const p=path.join(root,decodeURIComponent(q.url.split('?')[0]));if(!p.startsWith(root)||!fs.existsSync(p)||fs.statSync(p).isDirectory()){r.writeHead(404);return r.end();}r.writeHead(200);fs.createReadStream(p).pipe(r);}).listen(+process.argv[3],'127.0.0.1',()=>console.log('serving',root));
