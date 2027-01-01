// Confere os idiomas do jogo: todo texto com TX(...) precisa estar em idioma_en.js e idioma_es.js, e texto em português com acento não pode ficar sem TX.
// Também atualiza o ?v= dos arquivos de idioma no index.html. Uso: node .github/idioma.js (precisa do pacote acorn; ACORN=caminho)
const fs=require('fs'),path=require('path'),crypto=require('crypto'),ac=require(process.env.ACORN||'/opt/npm-tools/node_modules/acorn');
const R=path.join(__dirname,'..')+'/';let html=fs.readFileSync(R+'index.html','utf8'),h0=html;const C={};
for(const l of ['en','es']){const t=fs.readFileSync(R+'idioma_'+l+'.js','utf8');C[l]=new Function(t+';return CCD')();const v=crypto.createHash('sha1').update(t).digest('hex').slice(0,8);html=html.replace(new RegExp("(\\b"+l+":')[0-9a-f]{8}(')"),(_,a,b)=>a+v+b)}
if(html!==h0){fs.writeFileSync(R+'index.html',html);console.log('v= atualizado')}
const segs=t=>{const r=[];let l=0,m;const re=/<[^>]*>|"[^"<>]*>/g,p=x=>{x=x.replace(/\s+/g,' ').trim();if(x)r.push(x)};while(m=re.exec(t)){p(t.slice(l,m.index));l=m.index+m[0].length;for(const a of m[0].matchAll(/(?:title|placeholder|aria-label|data-tip|alt)="([^"]+)"/g))p(a[1])}p(t.slice(l));return r};
const nome=/^(\W|\d|FORJA|PORTO|MINA|ESTAÇÃO|CRATERA|VILA|PÂNTANO|MOINHOS|NOVA AURORA|CIDADE|FAZENDA|TORRE|BAIRRO|DISTRITO|USINA|FERRO-VELHO|CÚPULAS|BASE|FRONTEIRA)/,falta=new Set(),solto=new Set(),re=/<script(\s[^>]*)?>([\s\S]*?)<\/script>/g;let m;
const ve=(t,ln)=>{for(const s of segs(t))for(const l in C)if(C[l][s]===undefined&&/[A-Za-zÀ-ÿ]{2}/.test(s.replace(/\{\d+\}/g,'')))falta.add(l+' '+ln+': '+s)};
while(m=re.exec(html)){if(/src=/.test(m[1]||''))continue;const base=html.slice(0,m.index).split('\n').length,src=m[2];
  (function w(n,dentro){if(!n||typeof n.type!=='string')return;const ln=()=>base+src.slice(0,n.start).split('\n').length-1;
    if(n.type==='CallExpression'&&n.callee.name==='TX'){if(n.arguments[0].type==='Literal')ve(n.arguments[0].value,ln());n.arguments.forEach(a=>w(a,true));return}
    if(n.type==='TaggedTemplateExpression'&&n.tag.name==='TX'){ve(n.quasi.quasis.map((q,i)=>(i?'{'+(i-1)+'}':'')+q.value.cooked).join(''),ln());n.quasi.expressions.forEach(a=>w(a,false));return}
    if(!dentro&&n.type==='Literal'&&typeof n.value==='string'&&/[ãõçáéíóúâêô]/i.test(n.value)&&!nome.test(n.value))solto.add(ln()+': '+n.value.slice(0,70));
    for(const k in n){if(k==='type'||k==='start'||k==='end')continue;const v=n[k];if(Array.isArray(v))v.forEach(x=>x&&x.type&&w(x,dentro&&0));else if(v&&v.type)w(v,false)}})(ac.parse(src,{ecmaVersion:2022}),false)}
console.log('sem tradução:',falta.size);for(const f of falta)console.log('  ',f);console.log('com acento e sem TX:',solto.size);if(process.argv[2])for(const f of solto)console.log('  ',f);
