// Both WebViews run this code on the entire current hypothesis. Replaying
// edits from the beginning makes partial corrections and undo deterministic.
((root) => {
  'use strict';
  const ascii = s => s.replace(/[۰-۹٠-٩]/g,c=>String(c.charCodeAt(0)&15));
  const fold = s => ascii(s.toLowerCase()).replace(/[يى]/g,'ی').replace(/ك/g,'ک').replace(/آ/g,'ا');
  const values = new Map();
  for (const list of ['صفر یک دو سه چهار پنج شش هفت هشت نه ده یازده دوازده سیزده چهارده پانزده شانزده هفده هجده نوزده',
                      'zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen'])
    list.split(' ').forEach((w,i)=>values.set(w,i));
  for (const list of ['بیست سی چهل پنجاه شصت هفتاد هشتاد نود','twenty thirty forty fifty sixty seventy eighty ninety'])
    list.split(' ').forEach((w,i)=>values.set(w,20+i*10));
  'صد دویست سیصد چهارصد پانصد ششصد هفتصد هشتصد نهصد'.split(' ').forEach((w,i)=>values.set(w,100+i*100));
  for(const [w,n] of Object.entries({'چار':4,'شیش':6,'یکصد':100,'دویست':200,'پونزده':15,'شونزده':16,'هیجده':18,'هزار':1000,'میلیون':1e6,'میلیارد':1e9,hundred:100,thousand:1000,million:1e6,billion:1e9})) values.set(w,n);
  const val = w => /^\d{1,15}$/.test(w) ? Number(w) : values.get(w);
  const join = w => w==='و'||w==='and';
  const token = /[\p{L}\p{M}\p{N}\u200c]+/gu;
  // Treat identifiers as opaque, including numeric path/query components.
  const technical = /(?:https?:\/\/|www\.)[^\s،؛؟]+|[a-z0-9_+.%~-]{1,64}@[a-z0-9.-]+|[a-z0-9_]+(?:[.:/+_#?=&%-][a-z0-9_]+)*/gi;
  function protectIdentifiers(text,transform) {
    if(!/[a-z]/i.test(text)) return transform(text);
    const ids=[];
    let marker='qXzV';
    while(text.includes(marker)) marker+='kQ';
    // Both punctuation and emoji parsers must see a word, including at
    // the ends, so spacing rules cannot consume part of the placeholder.
    const masked=text.replace(technical,id=>{
      if(!/[a-z]/i.test(id) || !/[0-9@.:/_]/.test(id)) return id;
      return marker+(ids.push(id)-1)+marker;
    });
    const result=transform(masked);
    return ids.length?result.replace(new RegExp(marker+'([0-9۰-۹]+)'+marker,'g'),(s,i)=>ids[ascii(i)]??s):result;
  }
  function formatNumbers(text,lang,spoken) {
    if (!['fa','en'].includes(lang)) return text;
    const t=ascii(spoken?numbers(text,lang):text);
    return lang==='fa'?t.replace(/[0-9](?![\ufe0f\u20e3])/g,c=>'۰۱۲۳۴۵۶۷۸۹'[c]):t;
  }
  // Parse a maximal sequence before cardinal arithmetic can absorb a pair.
  // A spoken zero must be explicit; never pad an isolated unit.
  function cardAt(words,matches,text,i) {
    const gap=j=>text.slice(matches[j-1].index+matches[j-1][0].length,matches[j].index);
    const adjacent=j=>j<words.length && /^[\s،,.;؛:…-]+$/.test(gap(j));
    const unit=w=>val(w)<10 && !/^\d\d/.test(w);
    const compound=/^(شصت|هفتاد|هشتاد|نود|بیست|سی|چهل|پنجاه)‌+و?‌*(یک|دو|سه|چهار|پنج|شش|هفت|هشت|نه)$/;
    const numeric=w=>val(w)!==undefined || compound.test(w);
    if(i+8>words.length || !numeric(words[i])) return;
    let prev=i-1;
    if(prev>=0 && join(words[prev]) && adjacent(i)) prev--;
    if(prev>=0 && numeric(words[prev]) && adjacent(prev+1)) return;
    let j=i,digits='';
    for(let count=0;count<8;count++) {
      if(count && !adjacent(j)) return;
      if(count && join(words[j]) && !adjacent(++j)) return;
      const w=words[j++], parts=compound.exec(w), n=val(w);
      if(parts) digits+=val(parts[1])+val(parts[2]);
      else if(/^\d{2}$/.test(w)) digits+=w;
      else if(/^\d{3,}$/.test(w)) return;
      else if(n===0 || (n>=20 && n<100 && n%10===0)) {
        const k=join(words[j])?j+1:j;
        if(unit(words[k]) && adjacent(j) && (k===j || adjacent(k)) && (n===0 || val(words[k])>0)) {
          digits+=String(n+val(words[k])).padStart(2,'0');j=k+1;
        } else if(n) digits+=n;
        else return;
      } else if(n>=10 && n<100) digits+=n;
      else return;
    }
    if(adjacent(j) && (numeric(words[j]) || (join(words[j]) && adjacent(j+1) && numeric(words[j+1])))) return;
    if(digits.length===16) return {digits:digits.match(/.{4}/g).join(' '),end:j-i};
  }
  // One cardinal group. Adjacent digit groups are concatenated only in
  // identifier contexts; leading zeroes always stay literal.
  function group(w,i) {
    let subtotal=0, total=0, rank=Infinity, scale=Infinity, end=i;
    if (/^\d{16,}$/.test(w[i])) return {end:i+1,digits:w[i]};
    if (/^0/.test(w[i]) || val(w[i])===0) return {end:i+1,digits:ascii(w[i]).replace(/صفر|zero/,'0')};
    for (let j=i; j<w.length; j++) {
      const link=join(w[j]);
      if (link) j++;
      const word=w[j], n=val(word);
      if (!n) break;
      if (j>i && /^0/.test(word)) break;
      if (subtotal===0 && total>0 && !link && !/^[a-z]/.test(word) && n<100 && !(val(w[j+1])>=1000)) break;
      if (n>=1000 && values.has(word)) {
        if (n>=scale || link) break;
        total+=(subtotal||1)*n; scale=n; subtotal=0; rank=Infinity;
      } else if ((word==='hundred' || word==='صد' && !link) && subtotal>0 && subtotal<10) {
        subtotal*=100; rank=100;
      } else {
        if (n>=rank || (rank!==Infinity && !link && (!/^[a-z]/.test(word) || /^\d/.test(w[j-1])))) break;
        subtotal+=n;
        rank=n>=100 && n%100===0?100:n>=20 && n%10===0?10:1;
      }
      if (!Number.isSafeInteger(total+subtotal)) return {end:i,digits:''};
      end=j+1;
    }
    return {end,digits:String(total+subtotal)};
  }
  function numbers(text,lang) {
    if (!['fa','en'].includes(lang)) return text;
    const matches=Array.from(text.matchAll(token));
    const words=matches.map(m=>fold(m[0]));
    let out='',pos=0;
    for (let i=0;i<words.length;i++) {
      const card=cardAt(words,matches,text,i);
      if(card) {
        out+=text.slice(pos,matches[i].index)+card.digits;
        i+=card.end-1;pos=matches[i].index+matches[i][0].length;continue;
      }
      if (val(words[i])===undefined && !/^\d{16}$/.test(words[i])) continue;
      let limit=i+1;
      while(limit<words.length && limit<i+64 && /^(?:[ \t]+|-)$/u.test(text.slice(matches[limit-1].index+matches[limit-1][0].length,matches[limit].index)) &&
        (val(words[limit])!==undefined || join(words[limit]) || /^(ممیز|point|نیم|ربع)$/.test(words[limit]))) limit++;
      const w=words.slice(i,limit), prev=words[i-1], start=matches[i].index;
      let {digits,end}=group(w,0);
      if (!end) continue;
      const cardContext=/(?:^|\s)(?:کارت(?:[متش])?(?:\s+(?:بانکی|من|اینه|است|هست|منه|مال))*|(?:my\s+)?card(?:\s+number)?(?:\s+is)?)[\s:،]*$/i.test(text.slice(Math.max(0,start-64),start));
      const id=cardContext || /^(شماره|تلفن|موبایل|کارت|کد|پلاک|حساب|رمز|پستی|تماس|phone|number|card|code|pin)$/.test(prev);
      const time=prev==='ساعت' || prev==='time';
      const decimal=['ممیز','point'].includes(w[end]);
      let scaled=false;
      if (time && +digits<=23 && (join(w[end]) || val(w[end])>=10)) {
        const j=end+Number(join(w[end]));
        const mins=w[j]==='نیم'?{digits:'30',end:j+1}:w[j]==='ربع'?{digits:'15',end:j+1}:group(w,j);
        if (mins.end>j && +mins.digits<60) {digits+=':'+mins.digits.padStart(2,'0');end=mins.end;}
      } else if(decimal || (join(w[end]) && w[end+1]==='نیم')) {
        let j=end+1,frac='';
        if(!decimal) {frac='5';j++;}
        else {
          const scaleIndex=w.findIndex((word,k)=>k>=j && values.get(word)>=1000);
          const fraction=scaleIndex<0?w:w.slice(0,scaleIndex);
          while(val(fraction[j])<100) {
            const next=group(fraction,j);
            if(next.end===j) break;
            frac+=next.digits;j=next.end;
          }
        }
        if(frac) {
          const scale=values.get(w[j]);
          if(scale>=1000 && frac.length<=Math.log10(scale)) {
            digits=(digits+frac.padEnd(Math.log10(scale),'0')).replace(/^0+(?=\d)/,'');j++;scaled=true;
          } else digits+='.'+frac;
          end=j;
        }
      } else if (id || digits.startsWith('0') || (w.length>=3 && w.every(s=>val(s)<10))) {
        let j=end, tail='';
        while(j<w.length && val(w[j])!==undefined) {
          const next=group(w,j);
          if(next.end===j) break;
          tail+=next.digits;j=next.end;
        }
        if (tail) {digits+=tail;end=j;}
      }
      const unit=/^(تومان|تومن|ریال|دلار|درصد|کیلو|متر|کیلومتر|سال|ساله|دقیقه|ثانیه|فروردین|اردیبهشت|خرداد|تیر|مرداد|شهریور|مهر|ابان|اذر|دی|بهمن|اسفند|percent|dollars|minutes|seconds|meters)$/.test(words[i+end]);
      const explicit=/^(عدد|مبلغ|قیمت|سال|تاریخ|نسخه|صفحه|منفی|version|year|page|minus)$/.test(prev);
      if (!(id || time || unit || explicit || end>1 || val(w[0])>=20 || (words.length===1 && !['نه','یک','one'].includes(w[0])))) continue;
      if (time && digits.includes(':') && words[i+end]==='دقیقه') end++;
      if (/^\d{16}$/.test(digits) && cardContext && !(join(w[end]) && val(w[end+1])!==undefined)) digits=digits.match(/.{4}/g).join(' ');
      if (/^09\d{9}$/.test(digits)) digits=digits.replace(/^(....)(...)(....)$/,'$1 $2 $3');
      if (!id && /^\d{4,}$/.test(digits) && (scaled || /^(تومان|تومن|ریال|دلار|dollars)$/.test(words[i+end]))) digits=digits.replace(/\B(?=(\d{3})+(?!\d))/g,lang==='fa'?'٬':',');
      out+=text.slice(pos,start)+digits;
      i+=end-1;pos=matches[i].index+matches[i][0].length;
    }
    return out+text.slice(pos);
  }
  const defaults={pause:'مکث دیکته',resume:'ادامه دیکته',next:'پیام بعدی',undo:'برگردان ویرایش',word:'حذف کلمه آخر',clear:'پاک کن دیکته'};
  const escape=s=>s.replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
  function edits(text,config,state) {
    if(!config) return text;
    const map=new Map();
    for (const line of config.split('\n').slice(0,64)) {
      const [key,phrase]=line.split('=').map(s=>s.trim());
      if (Object.prototype.hasOwnProperty.call(defaults,key) && phrase && phrase.length<=40) map.set(fold(phrase),key);
    }
    if(!map.size) return text;
    const re=new RegExp('(?<![\\p{L}\\p{N}])('+[...map.keys()].sort((a,b)=>b.length-a.length).map(escape).join('|')+')(?![\\p{L}\\p{N}])','gu');
    let out='', pos=0, paused=false;
    const undo=[];
    for (const m of fold(text).matchAll(re)) {
      if(!paused) out+=text.slice(pos,m.index);
      pos=m.index+m[0].length;
      while(pos<text.length && /[ ،,.!?؟]/.test(text[pos])) pos++;
      const key=map.get(m[0]);
      if(key==='resume') paused=false;
      else if(key==='pause') paused=true;
      else if(!paused) {
        if(key==='undo') out=undo.pop()??out;
        else {
          undo.push(out);
          if(key==='clear') out='';
          if(key==='word') out=out.trimEnd().replace(/\S+$/u,'');
          if(key==='next') out=out.trimEnd()+'\n';
        }
      }
    }
    if(state) state.paused=paused;
    return (out+(paused?'':text.slice(pos))).trim();
  }
  function process(text,lang,prefs,final,state) {
    let t=root.SpeechText.strip(text,prefs.autoStop?prefs.stopCommand:'');
    t=edits(t,prefs.voiceEdits,state);
    if(!['fa','en'].includes(lang)) return t;
    t=protectIdentifiers(t,value=>{
      if(prefs.elongated) value=root.SpeechText.elongated(value);
      value=root.EmojiCommands.applyEmojiCommands(value);
      value=root.PunctuationCommands.applyPunctuationCommands(value);
      if(lang==='fa' && prefs.englishTerms!==false) {
        const glossary=root.EnglishTerms.applyEnglishTerms(value,prefs.englishTermsCustom||'');
        if(glossary!==value) return formatted(glossary,lang,prefs.spokenNumbers!==false);
      }
      return formatNumbers(value,lang,prefs.spokenNumbers!==false);
    });
    return final?root.PunctuationCommands.applySentenceTone(t,lang):t;
  }
  const formatted=(text,lang,spoken)=>protectIdentifiers(text,value=>formatNumbers(value,lang,spoken));
  root.Dictation={process,numbers:(text,lang)=>formatted(text,lang,true),edits,defaults};
})(globalThis);
