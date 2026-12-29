// node android/test/continuous.cjs first.wav second.wav (16 kHz mono PCM16)
// Exercises the bundled recognizer without Android; both samples must contain speech.
const fs = require('node:fs');
const zlib = require('node:zlib');
const assert = require('node:assert/strict');
const dir = __dirname + '/../assets/';
const src = fs.readFileSync(dir+'engine.html','utf8').split('<script>')[1].split('</script>')[0];
const load = async name => new Response(name === 'en.tzf'
    ? zlib.gunzipSync(fs.readFileSync(dir+name+'.gz')) : fs.readFileSync(dir+name),
    {headers:{'content-type':name.endsWith('wasm')?'application/wasm':'application/octet-stream'}});
const samples = process.argv.slice(2).map(file => {
    const wav = fs.readFileSync(file);
    assert.equal(wav.readUInt32LE(24),16000);
    assert.equal(wav.readUInt16LE(22),1);
    assert.equal(wav.readUInt16LE(34),16);
    return Buffer.concat([wav.subarray(wav.indexOf('data')+8),Buffer.alloc(64000)]);
});
assert.equal(samples.length,2);
async function run(lang) {
    const w = {}, messages = new Map(), results = [];
    const bridge = {
        onReady() {}, onError(e) { throw Error(e); },
        onPartial(c,p,id) { messages.set(id,(c+' '+p).trim()); },
        onResult(t,id) { results.push([id,t]); }
    };
    await new Function('window','Android','location','fetch',src+';return ready;')(
        w,bridge,{search:'?lang='+lang},load);
    for (let id=1; id<=6; id++) {
        w.startStream(id); // Send resets the decoder without finishing the old message.
        const pcm = samples[(id-1)%2];
        for (let i=0;i<pcm.length;i+=1024) w.pushPcm16(pcm.subarray(i,i+1024).toString('base64'));
        assert.ok(messages.get(id));
        if (id>1) assert.ok(!messages.get(id).includes(messages.get(id-1)));
        console.log(lang,id,messages.get(id));
    }
    await w.finishTranscribe();
    assert.deepEqual(results,[[6,messages.get(6)]]);
}
run('en').then(()=>run('fa')).catch(e=>{console.error(e);process.exitCode=1;});
