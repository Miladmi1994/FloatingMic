'use strict';
// One focus model for settings listboxes and the native tray's action menu.
(() => {
  let current;
  function close(restore=true) {
    if(!current) return;
    const {panel,anchor,finish}=current;
    current=null;
    anchor?.setAttribute('aria-expanded','false');
    anchor?.removeAttribute('aria-controls');
    if(restore) anchor?.focus({preventScroll:true});
    panel.inert=true;
    panel.classList.add('leaving');
    setTimeout(()=>{panel.remove();if(!current) finish?.();},100);
  }
  function open(anchor,items,value,select,finish) {
    close(false);
    const panel=document.createElement('div');
    current={panel,anchor,finish};
    panel.id='choices-'+(++sequence);
    panel.className='choices';
    panel.setAttribute('role',anchor?'listbox':'menu');
    panel.setAttribute('aria-label',anchor?document.getElementById(anchor.dataset.label).textContent:'FloatingMic');
    const buttons=[];
    for(const item of items){
      const row=document.createElement('button');
      row.type='button';row.tabIndex=-1;row.disabled=!!item.disabled;
      row.setAttribute('role',anchor?'option':'menuitem');
      row.dataset.value=item.id;
      if(anchor) row.setAttribute('aria-selected',String(item.id===value));
      const label=document.createElement('bdi');
      label.textContent=row.title=item.label;
      row.append(label);
      row.onclick=()=>{
        if(current?.panel!==panel) return;
        if(anchor) display(anchor,item);
        select(item.id);
        close();
      };
      panel.append(row);
      if(!row.disabled) buttons.push(row);
    }
    document.body.append(panel);
    if(anchor) {
      anchor.setAttribute('aria-expanded','true');anchor.setAttribute('aria-controls',panel.id);
      const r=anchor.getBoundingClientRect(), above=r.top-14, below=innerHeight-r.bottom-14;
      const up=below<Math.min(320,panel.scrollHeight) && above>below;
      panel.style.width=Math.min(r.width,innerWidth-16)+'px';
      panel.style.left=Math.max(8,Math.min(r.left,innerWidth-r.width-8))+'px';
      panel.style.maxHeight=Math.max(0,Math.min(320,up?above:below))+'px';
      panel.style[up?'bottom':'top']=(up?innerHeight-r.top:r.bottom)+6+'px';
      panel.style.transformOrigin=up?'bottom':'top';
    }
    function focus(row) {
      row?.focus({preventScroll:true});
      row?.scrollIntoView({block:'nearest'});
    }
    panel.onkeydown=e=>{
      let i=buttons.indexOf(document.activeElement);
      if(e.key==='Escape'||e.key==='Tab'){e.preventDefault();close();return;}
      if(e.key==='Enter'||e.key===' '){e.preventDefault();buttons[i]?.click();return;}
      if(e.key==='ArrowDown') i++;
      else if(e.key==='ArrowUp') i--;
      else if(e.key==='Home') i=0;
      else if(e.key==='End') i=buttons.length-1;
      else return;
      e.preventDefault();focus(buttons[(i+buttons.length)%buttons.length]);
    };
    focus(buttons.find(b=>b.dataset.value===value)||buttons[0]);
  }
  let sequence=0;
  function display(anchor,item) {
    const caption=item?.label || (document.documentElement.lang==='fa'?'بدون نتیجه':'No matches');
    anchor.value=item?.id??'';
    anchor.title=caption;
    const label=document.createElement('bdi');label.textContent=caption;
    anchor.replaceChildren(label);
    anchor.setAttribute('aria-label',document.getElementById(anchor.dataset.label).textContent+': '+caption);
  }
  function bind(anchor,items,value,select) {
    const item=items.find(x=>x.id===value) || items[0];
    display(anchor,item);
    anchor.disabled=!items.length;
    anchor.setAttribute('aria-haspopup','listbox');
    anchor.setAttribute('aria-live','polite');
    if(current?.anchor!==anchor) anchor.setAttribute('aria-expanded','false');
    anchor.onclick=()=>current?.anchor===anchor?close():open(anchor,items,anchor.value,select);
    anchor.onkeydown=e=>{
      if(['ArrowUp','ArrowDown'].includes(e.key)) {e.preventDefault();anchor.click();}
    };
  }
  document.addEventListener('pointerdown',e=>{
    if(current && !current.panel.contains(e.target) && !current.anchor?.contains(e.target)) close(false);
  },true);
  document.addEventListener('scroll',e=>{
    if(current?.anchor && !current.panel.contains(e.target)) close(false);
  },true);
  window.addEventListener('resize',()=>{if(current?.anchor) close();});
  window.addEventListener('blur',()=>{
    const previous=current;
    setTimeout(()=>{if(previous===current && !document.hasFocus()) close(false);},50);
  });
  document.addEventListener('contextmenu',e=>e.preventDefault());
  window.FloatingMenu={bind,open,close};
})();
