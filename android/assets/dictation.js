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
      if (subtotal===0 && total>0 && !link && !/^[a-z]/.test(word)) break;
      if (n>=1000 && values.has(word)) {
        if (n>=scale || link) break;
        total+=(subtotal||1)*n; scale=n; subtotal=0; rank=Infinity;
      } else if (word==='hundred' && subtotal>0 && subtotal<10) {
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
      if (val(words[i])===undefined && !/^\d{16}$/.test(words[i])) continue;
      let limit=i+1;
      while(limit<words.length && limit<i+64 && /^(?:[ \t]+|-)$/u.test(text.slice(matches[limit-1].index+matches[limit-1][0].length,matches[limit].index)) &&
        (val(words[limit])!==undefined || join(words[limit]) || /^(ممیز|point|نیم|ربع)$/.test(words[limit]))) limit++;
      const w=words.slice(i,limit), prev=words[i-1], start=matches[i].index;
      let {digits,end}=group(w,0);
      if (!end) continue;
      const id=/^(شماره|تلفن|موبایل|کارت|کد|پلاک|حساب|رمز|پستی|تماس|phone|number|card|code|pin)$/.test(prev);
      const time=prev==='ساعت' || prev==='time';
      const decimal=['ممیز','point'].includes(w[end]);
      if (time && +digits<=23 && join(w[end])) {
        const mins=w[end+1]==='نیم'?{digits:'30',end:end+2}:w[end+1]==='ربع'?{digits:'15',end:end+2}:group(w,end+1);
        if (mins.end>end+1 && +mins.digits<60) {digits+=':'+mins.digits.padStart(2,'0');end=mins.end;}
      } else if (decimal || id || digits.startsWith('0') || (w.length>=3 && w.every(s=>val(s)<10))) {
        let j=end+(decimal?1:0), tail='';
        while(j<w.length && val(w[j])!==undefined) {
          const next=group(w,j);
          if(next.end===j) break;
          tail+=next.digits;j=next.end;
        }
        if (tail) {digits+=(decimal?'.':'')+tail;end=j;}
      }
      const unit=/^(تومان|تومن|ریال|دلار|درصد|کیلو|متر|کیلومتر|سال|ساله|دقیقه|ثانیه|فروردین|اردیبهشت|خرداد|تیر|مرداد|شهریور|مهر|ابان|اذر|دی|بهمن|اسفند|percent|dollars|minutes|seconds|meters)$/.test(words[i+end]);
      const explicit=/^(عدد|مبلغ|قیمت|سال|تاریخ|نسخه|صفحه|منفی|version|year|page|minus)$/.test(prev);
      if (!(id || time || unit || explicit || end>1 || val(w[0])>=20 || (words.length===1 && !['نه','یک','one'].includes(w[0])))) continue;
      if (time && digits.includes(':') && words[i+end]==='دقیقه') end++;
      if (/^\d+$/.test(digits) && digits.length===16 && (prev==='کارت'||prev==='card')) digits=digits.match(/.{4}/g).join(' ');
      if (/^09\d{9}$/.test(digits)) digits=digits.replace(/^(....)(...)(....)$/,'$1 $2 $3');
      if (!id && /^\d{4,}$/.test(digits) && /^(تومان|تومن|ریال|دلار|dollars)$/.test(words[i+end])) digits=digits.replace(/\B(?=(\d{3})+(?!\d))/g,lang==='fa'?'٬':',');
      out+=text.slice(pos,start)+digits;
      i+=end-1;pos=matches[i].index+matches[i][0].length;
    }
    const result=ascii(out+text.slice(pos));
    return lang==='fa'?result.replace(/[0-9](?![\ufe0f\u20e3])/g,c=>'۰۱۲۳۴۵۶۷۸۹'[c]):result;
  }
  const defaults={pause:'مکث دیکته',resume:'ادامه دیکته',next:'پیام بعدی',undo:'برگردان ویرایش',word:'حذف کلمه آخر',clear:'پاک کن دیکته'};
  const escape=s=>s.replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
  function edits(text,config) {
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
    return (out+(paused?'':text.slice(pos))).trim();
  }
  function process(text,lang,prefs,final) {
    let t=root.SpeechText.strip(text,prefs.autoStop?prefs.stopCommand:'');
    t=edits(t,prefs.voiceEdits);
    if(prefs.elongated && ['fa','en'].includes(lang)) t=root.SpeechText.elongated(t);
    if(!['fa','en'].includes(lang)) return t;
    t=root.EmojiCommands.applyEmojiCommands(t);
    t=root.PunctuationCommands.applyPunctuationCommands(t);
    if(lang==='fa' && prefs.englishTerms!==false) t=root.EnglishTerms.applyEnglishTerms(t,prefs.englishTermsCustom||'');
    if(prefs.spokenNumbers!==false) t=numbers(t,lang);
    else if(lang==='fa') t=ascii(t).replace(/[0-9]/g,c=>'۰۱۲۳۴۵۶۷۸۹'[c]);
    return final?root.PunctuationCommands.applySentenceTone(t,lang):t;
  }
  root.Dictation={process,numbers,edits,defaults};
})(globalThis);
