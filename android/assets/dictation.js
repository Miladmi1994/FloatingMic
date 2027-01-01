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
  for(const [w,n] of Object.entries({'چار':4,'شیش':6,'یکصد':100,'دویست':200,'دویس':200,'چارصد':400,'پونصد':500,'شیشصد':600,'هفصد':700,'هشصد':800,'چارده':14,'پونزده':15,'شونزده':16,'هیفده':17,'هیجده':18,'هزار':1000,'میلیون':1e6,'میلیارد':1e9,hundred:100,thousand:1000,million:1e6,billion:1e9})) values.set(w,n);
  const val = w => /^\d{1,15}$/.test(w) ? Number(w) : values.get(w);
  const join = w => w==='و'||w==='and';
  const faCompoundWords = [...values.keys(), 'نیم', 'ربع'].filter(w => /^[\u0600-\u06ff]+$/u.test(w)).sort((a,b) => b.length - a.length);
  const isCompoundAtom = w => values.has(w) || /^\d{1,15}$/.test(w) || w==='و' || w==='نیم' || w==='ربع';
  function splitGluedFa(seg, allowLeadingVa) {
    const memo = new Map();
    function solve(pos, canVa) {
      if (pos === seg.length) return [];
      const key = pos + ':' + (canVa ? 1 : 0);
      if (memo.has(key)) return memo.get(key);
      if (canVa && seg[pos] === 'و' && pos + 1 < seg.length) {
        const rest = solve(pos + 1, false);
        if (rest && rest.length) { const out = ['و', ...rest]; memo.set(key, out); return out; }
      }
      for (const w of faCompoundWords) {
        if (seg.startsWith(w, pos)) {
          const rest = solve(pos + w.length, true);
          if (rest) { const out = [w, ...rest]; memo.set(key, out); return out; }
        }
      }
      memo.set(key, null);
      return null;
    }
    return solve(0, allowLeadingVa);
  }
  function expandToken(raw, folded, start, end, tokenIndex) {
    if (!folded.includes('\u200c') && !folded.includes('و')) {
      return [{ word: folded, start, end, tokenIndex, subPos: 0, subEnd: true }];
    }
    if (isCompoundAtom(folded)) {
      return [{ word: folded, start, end, tokenIndex, subPos: 0, subEnd: true }];
    }
    const hasZwnj = folded.includes('\u200c');
    const pieces = folded.split(/\u200c+/u).filter(Boolean);
    const expanded = [];
    for (let pi = 0; pi < pieces.length; pi++) {
      const piece = pieces[pi];
      if (isCompoundAtom(piece)) { expanded.push(piece); continue; }
      const parts = splitGluedFa(piece, hasZwnj && pi > 0);
      if (!parts || (!hasZwnj && !parts.includes('و'))) {
        return [{ word: folded, start, end, tokenIndex, subPos: 0, subEnd: true }];
      }
      expanded.push(...parts);
    }
    if (expanded.length <= 1 || !expanded.some(p => values.has(p) || /^\d/.test(p))) {
      return [{ word: folded, start, end, tokenIndex, subPos: 0, subEnd: true }];
    }
    return expanded.map((w, idx) => ({
      word: w, start, end, tokenIndex, subPos: idx, subEnd: idx === expanded.length - 1,
    }));
  }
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
  function isCardCadence(lens) {
    if (lens.length === 8 && lens.every(l => l === 2)) return true;
    if (lens.length === 4 && lens.every(l => l === 4)) return true;
    if (lens.length === 16 && lens.every(l => l === 1)) return true;
    if (lens.every(l => l === 1 || l === 2 || l === 4)) {
      let sum = 0, b4 = false, b8 = false, b12 = false;
      for (const l of lens) {
        sum += l;
        if (sum === 4) b4 = true;
        else if (sum === 8) b8 = true;
        else if (sum === 12) b12 = true;
      }
      return sum === 16 && b4 && b8 && b12;
    }
    return false;
  }
  const isScaleWord = w => /^(صد|هزار|میلیون|میلیارد|hundred|thousand|million|billion)$/.test(w || '');
  // Parse a maximal sequence of numeric chunks (with natural pauses/commas)
  // for 16-digit bank card numbers and 11-digit Iranian phone numbers.
  function digitSequenceAt(tokens, words, text, i, cardContext, phoneContext, nonPhoneIdContext) {
    if (tokens[i].subPos !== 0) return null;
    const gap = j => tokens[j].tokenIndex === tokens[j-1].tokenIndex ? '' : text.slice(tokens[j-1].end, tokens[j].start);
    const seqSep = /^[\s،,.;؛:…-]*$/;
    const adjacent = j => j > 0 && j < words.length && seqSep.test(gap(j));
    const isNumericWord = w => w !== undefined && (val(w) !== undefined || /^\d{16,}$/.test(w));
    const isUnit = j => {
      if (j >= words.length) return false;
      const w = words[j], n = val(w);
      if (n === undefined || n < 0 || n >= 10 || /^\d{2,}/.test(w)) return false;
      if (j + 1 < words.length && adjacent(j + 1) && isScaleWord(words[j + 1])) return false;
      return true;
    };
    if (!isNumericWord(words[i])) return null;
    let prev = i - 1;
    if (prev >= 0 && join(words[prev]) && adjacent(i)) prev--;
    if (prev >= 0 && isNumericWord(words[prev]) && adjacent(prev + 1)) return null;
    const readChunk = j => {
      const w = words[j];
      if (/^\d+$/.test(w)) {
        return { digits: w, next: j + 1 };
      }
      const n = val(w);
      if (n === 0) {
        if (j + 1 < words.length && adjacent(j + 1) && isUnit(j + 1)) {
          return { digits: '0' + val(words[j + 1]), next: j + 2 };
        }
        return { digits: '0', next: j + 1 };
      }
      if (n >= 20 && n < 100 && n % 10 === 0) {
        const hasJoin = j + 1 < words.length && join(words[j + 1]) && adjacent(j + 1);
        const k = hasJoin ? j + 2 : j + 1;
        if (k < words.length && adjacent(k) && isUnit(k) && val(words[k]) > 0) {
          return { digits: String(n + val(words[k])), next: k + 1 };
        }
        return { digits: String(n), next: j + 1 };
      }
      // Build a local contiguous slice stopping at the first non-adjacent separator
      // so group() handles 4-digit/3-digit spoken numbers without crossing unrelated pauses.
      let sliceEnd = j + 1;
      while (sliceEnd < words.length && sliceEnd < j + 12 && adjacent(sliceEnd) && (isNumericWord(words[sliceEnd]) || join(words[sliceEnd]))) {
        if (sliceEnd > j && /^0/.test(words[sliceEnd])) break;
        if (sliceEnd > j && gap(sliceEnd) && /[،,.;؛:…\n]/.test(gap(sliceEnd))) break;
        sliceEnd++;
      }
      const g = group(words.slice(j, sliceEnd), 0);
      if (!g.end) return null;
      return { digits: g.digits, next: j + g.end };
    };
    let j = i, digits = '';
    const lens = [];
    for (let steps = 0; steps < 32 && j < words.length; steps++) {
      if (steps > 0) {
        if (!adjacent(j)) break;
        if (join(words[j])) {
          if (j + 1 >= words.length || !adjacent(j + 1) || !isNumericWord(words[j + 1])) break;
          j++;
        } else if (!isNumericWord(words[j])) break;
      }
      const chunk = readChunk(j);
      if (!chunk || !chunk.digits) return null;
      digits += chunk.digits;
      lens.push(chunk.digits.length);
      j = chunk.next;
    }
    if (j <= i || !tokens[j - 1].subEnd) return null;
    if (digits.length === 16 && (cardContext || isCardCadence(lens))) {
      return { digits: digits.match(/.{4}/g).join(' '), end: j - i };
    }
    if (digits.length === 11 && /^09\d{9}$/.test(digits) && !cardContext) {
      return { digits: digits.replace(/^(....)(...)(....)$/, '$1 $2 $3'), end: j - i };
    }
    if (digits.length === 11 && /^0[1-8]\d{9}$/.test(digits) && !nonPhoneIdContext && (phoneContext || lens.length >= 2)) {
      return { digits: digits.replace(/^(...)(....)(....)$/, '$1 $2 $3'), end: j - i };
    }
    return null;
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
      } else if (word==='صد' && !link && subtotal===30 && w[j-1]==='سی') {
        subtotal=300; rank=100;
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
    const rawMatches=Array.from(text.matchAll(token));
    const tokens=[];
    for (let mi=0; mi<rawMatches.length; mi++) {
      const m=rawMatches[mi], f=fold(m[0]);
      tokens.push(...expandToken(m[0], f, m.index, m.index+m[0].length, mi));
    }
    const words=tokens.map(t=>t.word);
    const gapBetween=(a,b)=>tokens[b].tokenIndex===tokens[a].tokenIndex?'':text.slice(tokens[a].end,tokens[b].start);
    let out='',pos=0;
    for (let i=0;i<words.length;i++) {
      if (tokens[i].subPos!==0) continue;
      const start=tokens[i].start;
      const rawBefore=text.slice(Math.max(0,start-64),start);
      const before=rawBefore.slice(rawBefore.search(/[^\n.؟?!]*$/));
      const cardContext=/(?:^|\s)(?:کارت(?:[متش]|ام|ات|اش)?(?:\s+[^\s،:؛]+){0,5}|(?:my\s+)?card(?:\s+number)?(?:\s+is)?)[\s:،]*$/i.test(before);
      const nonPhoneIdContext=/(?:^|\s)(?:کد|ملی|پستی|حساب|کارت|پلاک|رمز|پیگیری|شبا|code|pin|card|account)(?:[متش]|ام|ات|اش)?(?:\s+[^\s،:؛]+){0,4}[\s:،]*$/i.test(before);
      const phoneContext=!nonPhoneIdContext && /(?:^|\s)(?:(?:تلفن|موبایل|تماس|ثابت|phone|mobile|tel)(?:[متش]|ام|ات|اش)?(?:\s+[^\s،:؛]+){0,4}|شماره(?:[متش]|ام|ات|اش)?(?:\s+(?:تلفن|موبایل|تماس|ثابت|من|ما|اینه|هست|است)){0,4})[\s:،]*$/i.test(before);
      const seq=digitSequenceAt(tokens,words,text,i,cardContext,phoneContext,nonPhoneIdContext);
      if(seq) {
        out+=text.slice(pos,start)+seq.digits;
        i+=seq.end-1;pos=tokens[i].end;continue;
      }
      if (val(words[i])===undefined && !/^\d{16}$/.test(words[i])) continue;
      const prev=words[i-1];
      const id=cardContext || phoneContext || nonPhoneIdContext || /^(شماره|تلفن|موبایل|کارت|کد|پلاک|حساب|رمز|پستی|تماس|phone|number|card|code|pin)$/.test(prev);
      let limit=i+1;
      while(limit<words.length && limit<i+64) {
        const g=gapBetween(limit-1,limit);
        const okGap=g==='' || /^(?:[ \t]+|-)$/u.test(g) || (id && /^[\s،,]+$/u.test(g) && (val(words[limit])!==undefined || /^\d+$/.test(words[limit])));
        if(!okGap) break;
        if(!(val(words[limit])!==undefined || join(words[limit]) || /^(ممیز|point|نیم|ربع)$/.test(words[limit]))) break;
        limit++;
      }
      const w=words.slice(i,limit);
      let {digits,end}=group(w,0);
      if (!end) continue;
      const time=prev==='ساعت' || prev==='time';
      const decimal=['ممیز','point'].includes(w[end]);
      let scaled=false;
      if (time && +digits<=23 && (join(w[end]) || val(w[end])>=10 || val(w[end])===0)) {
        const j=end+Number(join(w[end]));
        let mins;
        if ((w[j]==='صفر' || w[j]==='0') && val(w[j+1])>=0 && val(w[j+1])<=9 && !/^\d{2,}/.test(w[j+1])) {
          mins={digits:'0'+val(w[j+1]),end:j+2};
        } else {
          mins=w[j]==='نیم'?{digits:'30',end:j+1}:w[j]==='ربع'?{digits:'15',end:j+1}:group(w,j);
        }
        if (mins.end>j && +mins.digits<60) {digits+=':'+mins.digits.padStart(2,'0');end=mins.end;}
      } else if(decimal || (join(w[end]) && (w[end+1]==='نیم' || w[end+1]==='ربع'))) {
        let j=end+1,frac='';
        if(!decimal) {frac=w[end+1]==='ربع'?'25':'5';j++;}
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
      if (!tokens[i+end-1].subEnd) continue;
      const unit=/^(تومان|تومن|ریال|دلار|درصد|کیلو|متر|کیلومتر|سال|ساله|دقیقه|ثانیه|فروردین|اردیبهشت|خرداد|تیر|مرداد|شهریور|مهر|ابان|اذر|دی|بهمن|اسفند|percent|dollars|minutes|seconds|meters)$/.test(words[i+end]);
      const explicit=/^(عدد|مبلغ|قیمت|سال|تاریخ|نسخه|صفحه|منفی|version|year|page|minus)$/.test(prev);
      if (!(id || time || unit || explicit || end>1 || val(w[0])>=20 || (words.length===1 && !['نه','یک','one'].includes(w[0])))) continue;
      if (time && digits.includes(':') && words[i+end]==='دقیقه') end++;
      if (/^\d{16}$/.test(digits) && cardContext && !(join(w[end]) && val(w[end+1])!==undefined)) digits=digits.match(/.{4}/g).join(' ');
      if (/^09\d{9}$/.test(digits)) digits=digits.replace(/^(....)(...)(....)$/,'$1 $2 $3');
      if (!id && /^\d{4,}$/.test(digits) && (scaled || /^(تومان|تومن|ریال|دلار|dollars)$/.test(words[i+end]))) digits=digits.replace(/\B(?=(\d{3})+(?!\d))/g,lang==='fa'?'٬':',');
      out+=text.slice(pos,start)+digits;
      i+=end-1;pos=tokens[i].end;
    }
    return out+text.slice(pos);
  }
  const defaults={pause:'مکث دیکته',resume:'ادامه دیکته',next:'پیام بعدی',undo:'برگردان ویرایش',word:'حذف کلمه آخر',clear:'پاک کن دیکته'};
  const escape=s=>s.replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
  function foldWithMap(text) {
    let folded='';
    const map=[];
    for (let i=0; i<text.length; i++) {
      const f=fold(text[i]);
      for (let k=0; k<f.length; k++) map.push(i);
      folded+=f;
    }
    map.push(text.length);
    return {folded, map};
  }
  function edits(text,config,state) {
    if(!config) return text;
    const map=new Map();
    for (const line of config.split('\n').slice(0,64)) {
      const [key,phrase]=line.split('=').map(s=>s.trim());
      if (Object.prototype.hasOwnProperty.call(defaults,key) && phrase && phrase.length<=40) map.set(fold(phrase),key);
    }
    if(!map.size) return text;
    const re=new RegExp('(?<![\\p{L}\\p{N}])('+[...map.keys()].sort((a,b)=>b.length-a.length).map(escape).join('|')+')(?![\\p{L}\\p{N}])','gu');
    const {folded, map: idxMap}=foldWithMap(text);
    let out='', pos=0, paused=false;
    const undo=[];
    for (const m of folded.matchAll(re)) {
      const origStart=idxMap[m.index], origEnd=idxMap[m.index+m[0].length];
      if(!paused) out+=text.slice(pos,origStart);
      pos=origEnd;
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
  const stripAutoPeriods = s => s.replace(/[ \t]*(?<!\.)\.(?!\.)(?=\s|$)/g, '').replace(/[ \t]+$/g, '');
  function process(text,lang,prefs,final,state) {
    let t=root.SpeechText.strip(text,prefs.autoStop?prefs.stopCommand:'');
    t=edits(t,prefs.voiceEdits,state);
    if(!['fa','en'].includes(lang)) return protectIdentifiers(t,stripAutoPeriods);
    t=protectIdentifiers(t,value=>{
      if(prefs.elongated) value=root.SpeechText.elongated(value);
      value=root.EmojiCommands.applyEmojiCommands(value);
      value=stripAutoPeriods(value);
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
