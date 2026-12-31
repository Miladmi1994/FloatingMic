// Shared behavior with Android SpeechText. Keep original offsets when stripping
// a command: folding Arabic marks and stretching can change string length.
((root) => {
  'use strict';
  const fold = s => s.toLowerCase().replace(/[يى]/g,'ی').replace(/ك/g,'ک')
    .replace(/[أإٱ]/g,'ا').replace(/[۰-۹٠-٩]/g,c=>String(c.charCodeAt(0)&15));

  function elongated(text) {
    return text.replace(/ـ/g,'').replace(/[\p{L}\p{M}]+/gu, word => {
      if (word.length < 3) return word;
      if (/^(?:(?:ha)+h?|(?:he)+h?|ه+|خ+)$/i.test(word)) return word.slice(0,6);
      const letters = word.match(/\p{L}\p{M}*|\p{M}/gu);
      let out = '';
      for (let i=0,j;i<letters.length;i=j) {
        j=i+1;
        while (j<letters.length && fold(letters[i][0])===fold(letters[j][0])) j++;
        out += j-i>=3 ? letters[i] : letters.slice(i,j).join('');
      }
      return out.replace(/^(.{2,3})\1{2,}$/u,'$1$1').replace(/(?<=.)(.{2,3})\1{2,}$/u,'$1');
    }).replace(/[ \t]+([ای])(?:[ \t]+\1){2,}(?![\p{L}\p{N}])/gu,(_,v,i,s)=>{
      const prev=s[i-1] || '';
      return !/\p{L}/u.test(prev) ? ' '+v : fold(prev)===v ? '' : v;
    });
  }
  function key(s) {
    return elongated(fold(s).replace(/[ـ\p{M}]/gu,'').replace(/[\s\p{P}\p{Cf}]+/gu,' ').trim())
      .replace(/(?<!\S)تموم(?!\S)/gu,'تمام');
  }
  function strip(text, command) {
    if (!command || command.length>40) return text;
    const tail=/[\s\p{P}\p{Cf}\p{So}\p{Sk}\ufe0f]+$/u;
    const target=key(command.replace(tail,''));
    if (!/[\p{L}\p{N}]/u.test(target)) return text;
    const body=text.replace(tail,'');
    const words=Array.from(body.matchAll(/[^\s\p{P}\p{Cf}]+/gu));
    const first=words[words.length-target.split(' ').length];
    if (!first || key(body.slice(first.index))!==target) return text;
    return text.slice(0,first.index).replace(/[\s\p{Cf}،,؛;«“]+$/u,'').trim();
  }
  function remaining(age,quiet) {return Math.max(0,850-age,Math.min(520-quiet,2400-age));}
  const api={elongated,strip,remaining};
  if(typeof module==='object') module.exports=api; else root.SpeechText=api;
})(globalThis);
