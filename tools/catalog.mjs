// Regenerate after reviewing an upstream revision. Only metadata is bundled.
import {writeFile} from 'node:fs/promises';
import {gunzipSync, constants} from 'node:zlib';

const revision = '0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239';
const repo = 'TelegramMessenger/TinyASR';
const base = `https://huggingface.co/${repo}/resolve/${revision}/models/`;
const list = await (await fetch(`https://huggingface.co/api/models/${repo}/tree/${revision}/models`)).json();
function languages(b) {
  if (!/^TZF[3-7]$/.test(b.toString('ascii',0,4))) throw Error('Unsupported TZF version');
  let i = 4;
  function count() { i += 4; return b.readUInt32LE(i-4); }
  function string() { const n = b.readUInt16LE(i); i += 2+n; return b.toString('utf8',i-n,i); }
  const ints = {}, values = {};
  for (let n=count(); n; n--) ints[string()] = count();
  for (let n=count(); n; n--) values[string()] = string();
  const codes = Array.from({length:ints.n_langs},(_,j)=>values[`lang.${j}`]);
  if (!codes.length || codes.some(l=>!l || !/^[a-z]{2,3}([-_][\p{L}0-9]+)*$/u.test(l))) throw Error(JSON.stringify(codes));
  return codes;
}
const packs = [];
for (const {path,size,lfs} of list) {
  if (!path.endsWith('.tzf.gz') || path==='models/fa.tzf.gz') continue;
  const file = path.slice(7), id = file.slice(0,-7);
  if (!/^[a-zA-Z0-9_-]+$/.test(id) || !/^[a-f0-9]{64}$/.test(lfs.oid)) throw Error(path);
  const r = await fetch(base+file,{headers:{Range:'bytes=0-65535'}, signal:AbortSignal.timeout(30000)});
  if (r.status!==206 || !r.headers.get('content-range')?.endsWith('/'+size)) throw Error(`${path}: ${r.status}`);
  const langs = languages(gunzipSync(await r.arrayBuffer(), {finishFlush:constants.Z_SYNC_FLUSH,maxOutputLength:262144}));
  console.log(id,langs.join(','));
  packs.push({id,langs,size,sha256:lfs.oid});
}
packs.sort((a,b)=>Number(b.id==='en-fa')-Number(a.id==='en-fa'));
const lid=list.find(f=>f.path==='models/tinylid.bin.gz');
packs.splice(1,0,{id:'tinylid',langs:['auto'],size:lid.size,sha256:lid.lfs.oid});
await writeFile(new URL('../android/assets/packs.json',import.meta.url),JSON.stringify({base,packs},null,2)+'\n');
