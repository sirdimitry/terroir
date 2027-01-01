'use strict';
const $=s=>document.querySelector(s), b=window.Terroir, e=s=>String(s??'').replace(/[&<>"']/g,x=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[x]));
let shelf=JSON.parse(b.getShelf()), prefs=Object.assign({capacity:30,store:'',address:'',reduced:false,lang:'ru',labelPhoto:true},JSON.parse(b.prefs())), stats={}, tab='shelf', history=[], records=[], current=null, pendingForm=null,catalogQuery='',scanData={},dbProgress={},busy={},seq=0,callbacks={},currentStoreList=[],selectedCity="",lentaPending=null,storeSwitching=false,matchRecords=[];
if(!prefs.visualSearchIntroduced){prefs.labelPhoto=true;prefs.visualSearchIntroduced=true;b.savePrefs(JSON.stringify(prefs));}
const sourceNames={roskachestvo:'Роскачество',xwines:'X-Wines',lwin:'LWIN',winesensed:'WineSensed',openfoodfacts:'Open Food Facts',lenta:'Лента'};
const icons={shelf:'<path d="M4 20h16M6 17V5h3v12M11 17V3h3v14M16 17V7h3v10"/>',catalog:'<path d="M5 4h14l-2 8a5 5 0 0 1-10 0Z M12 17v4M8 21h8" />',taste:'<path d="M3 6h18M3 12h18M3 18h18"/><circle cx="8" cy="6" r="2" fill="currentColor"/><circle cx="15" cy="12" r="2" fill="currentColor"/><circle cx="11" cy="18" r="2" fill="currentColor"/>',scan:'<path d="M8 3H3v5M16 3h5v5M21 16v5h-5M8 21H3v-5M7 9v6M10 9v6M14 9v6M17 9v6"/>'};
window.addEventListener('error',()=>b.traceTask('web','error',0));
window.addEventListener('unhandledrejection',()=>b.traceTask('web','error',0));
function call(method,...args){return tracked(method,null,...args)}
function tracked(method,key,...args){return new Promise((resolve,reject)=>{let id='r'+(++seq);let start=performance.now();b.traceTask(method,'start',0);callbacks[id]={resolve,reject,key,method,start};if(key){busy[key]=true;dbProgress[key]={percent:0,text:'Подготавливаю…'};updateProgress(key)}try{b[method](id,...args)}catch(ex){b.traceTask(method,'error',Math.round(performance.now()-start));delete callbacks[id];if(key)busy[key]=false;reject(ex)}})}
window.nativeDone=(id,value)=>{let c=callbacks[id];if(!c)return;b.traceUi(tab,'');b.traceTask(c.method,'end',Math.round(performance.now()-c.start));delete callbacks[id];if(c.key){busy[c.key]=false;dbProgress[c.key]={percent:100,text:'Готово'};updateProgress(c.key)}c.resolve(value)};
window.nativeFail=(id,msg)=>{let c=callbacks[id];if(!c)return;b.traceUi(tab,'');b.traceTask(c.method,'error',Math.round(performance.now()-c.start));delete callbacks[id];if(c.key){busy[c.key]=false;dbProgress[c.key]={percent:0,text:String(msg),error:true};updateProgress(c.key)}c.reject(new Error(msg))};
window.nativeProgress=(id,value)=>{let c=callbacks[id];if(c?.key){dbProgress[c.key]=value;updateProgress(c.key)}};
function progressHTML(key){let p=dbProgress[key];if(!p)return '';if(p.error)return '<div class="notice error">'+e(p.text)+'</div>';return '<div class="progress"><span style="width:'+Math.max(0,Math.min(100,+p.percent||0))+'%"></span></div><small>'+e(p.text)+'</small>'}
function updateProgress(key){if(key==='lenta')refreshFreshness();let el=document.getElementById('progress-'+key);if(el)el.innerHTML=progressHTML(key);let card=document.querySelector('[data-db="'+key+'"]');if(card)card.querySelectorAll('button[data-dbaction]').forEach(x=>x.disabled=!!busy[key])}
let nativeIme=false,imeOpen=false,viewportBaseline=0,viewportWidth=0,imeTimer=0;
function textEntry(el){if(!el||el.disabled||el.readOnly)return false;return el.matches('textarea,[contenteditable="true"]')||el.matches('input:not([type="button"]):not([type="submit"]):not([type="reset"]):not([type="checkbox"]):not([type="radio"]):not([type="range"]):not([type="file"]):not([type="color"]):not([type="hidden"])')}
function editableViewport(){let vv=window.visualViewport;return {height:vv?.height||window.innerHeight,top:vv?.offsetTop||0,width:vv?.width||window.innerWidth}}
function scrollDelta(rect,top,bottom,extra=0){let targetBottom=Math.min(bottom,rect.bottom+extra);if(rect.top<top)return rect.top-top;if(rect.bottom>bottom)return rect.bottom-bottom+Math.max(0,Math.min(extra,bottom-top-rect.height));if(extra&&rect.bottom+extra>bottom)return Math.min(rect.top-top,rect.bottom+extra-bottom);return 0}
function keepInputVisible(){let el=document.activeElement;if(!imeOpen||!textEntry(el))return;let v=editableViewport(),frame=el.closest('.sheet'),header=document.querySelector('header'),top=Math.max(v.top,frame?frame.getBoundingClientRect().top:header?.getBoundingClientRect().bottom||0)+10,bottom=v.top+v.height-12;let r=el.getBoundingClientRect(),suggest=el.nextElementSibling,extra=0;if(suggest&&(suggest.classList.contains('taste-suggest')||suggest.id==='citySuggestions')&&!suggest.hidden){extra=Math.min(116,Math.max(0,bottom-top-r.height));suggest.style.maxHeight=Math.max(48,Math.min(236,bottom-top-r.height-12))+'px'}let delta=scrollDelta(r,top,bottom,extra);if(Math.abs(delta)>1){if(frame)frame.scrollTop+=delta;else window.scrollBy({top:delta,behavior:'instant'})}}
function updateKeyboard(){let v=editableViewport(),active=textEntry(document.activeElement);if(Math.abs(v.width-viewportWidth)>30){viewportWidth=v.width;viewportBaseline=v.height}if(!active&&!nativeIme)viewportBaseline=Math.max(viewportBaseline,v.height);else if(!viewportBaseline)viewportBaseline=v.height;let next=!!(active&&(nativeIme||viewportBaseline-v.height>90));document.body.classList.toggle('ime-open',next);imeOpen=next;clearTimeout(imeTimer);if(next){requestAnimationFrame(keepInputVisible);imeTimer=setTimeout(keepInputVisible,180)}else{document.querySelectorAll('.taste-suggest,#citySuggestions').forEach(el=>el.style.removeProperty('max-height'))}}
window.nativeKeyboard=visible=>{nativeIme=!!visible;updateKeyboard()};document.addEventListener('focusin',()=>{updateKeyboard();setTimeout(updateKeyboard,320)});document.addEventListener('focusout',()=>setTimeout(updateKeyboard,50));document.addEventListener('input',()=>{if(imeOpen)requestAnimationFrame(keepInputVisible)});window.addEventListener('resize',updateKeyboard);if(window.visualViewport)window.visualViewport.addEventListener('resize',updateKeyboard);requestAnimationFrame(updateKeyboard);
// Action feedback describes real operations; it is deliberately not a synthetic progress timer.
const feedbackStates=new Map(),feedbackTimers=new Map();
function syncActionFeedback(){for(const el of document.querySelectorAll('button[data-act="save-bottle"],button[data-act="search-cat"],button[data-act="refresh-cat"],button[data-act="refresh-shelf"],button[data-act="check-update"]')){const state=feedbackStates.get(el.dataset.act);if(state){el.dataset.feedback=state;if(state==='busy')el.setAttribute('aria-busy','true');else el.removeAttribute('aria-busy')}else{delete el.dataset.feedback;el.removeAttribute('aria-busy')}}}
function actionFeedback(action,state=''){clearTimeout(feedbackTimers.get(action));if(state)feedbackStates.set(action,state);else feedbackStates.delete(action);syncActionFeedback();if(state==='success'||state==='error')feedbackTimers.set(action,setTimeout(()=>{feedbackStates.delete(action);feedbackTimers.delete(action);syncActionFeedback()},1700))}
let lastSavedUid='',savedHighlightTimer=0;
function markSavedBottle(uid){lastSavedUid=String(uid||'');clearTimeout(savedHighlightTimer);savedHighlightTimer=setTimeout(()=>{lastSavedUid='';document.querySelectorAll('.bottle.just-saved').forEach(el=>el.classList.remove('just-saved'))},2000)}
function toast(txt,state='info'){const icon=state==='success'?'&#10003;':state==='error'?'!':'';$('#toast').innerHTML='<div class="toast toast-'+state+'">'+(icon?'<span class="toast-mark" aria-hidden="true">'+icon+'</span>':'')+'<span>'+e(txt)+'</span></div>';clearTimeout(toast.timer);toast.timer=setTimeout(()=>$('#toast').innerHTML='',3500)}
function save(){const ok=b.saveShelf(JSON.stringify(shelf));if(!ok)toast('Не удалось сохранить полку');return ok}
function savePrefs(){b.savePrefs(JSON.stringify(prefs));document.body.classList.toggle('reduced',prefs.reduced)}savePrefs();
const roots=['shelf','catalog','taste','scan'];let activeRoot='shelf',rootPages={},lastShown='',navigationGeneration=0,storeQuery=null;
let navSignature="";function nav(){const signature=activeRoot+"|"+prefs.lang;if(navSignature===signature&&$("#nav").children.length)return;navSignature=signature;let list=[['shelf','Полка'],['catalog','Каталог'],['taste','Подбор'],['scan','Сканер']];$('#nav').innerHTML=list.map(([n,t])=>'<button data-act="tab" data-v="'+n+'" class="'+(activeRoot===n?'selected':'')+'" aria-label="'+t+'"><svg viewBox="0 0 24 24">'+icons[n]+'</svg>'+t+'</button>').join('')}
const chromeObserver=typeof ResizeObserver==='function'?new ResizeObserver(()=>{let navEl=$('#nav'),headEl=$('header');document.documentElement.style.setProperty('--nav-h',(navEl.offsetHeight||0)+'px');document.documentElement.style.setProperty('--head-h',(headEl.offsetHeight||0)+'px')}):null;chromeObserver?.observe($('#nav'));chromeObserver?.observe($('header'));
function show(html,animate=true){b.traceUi(tab,'');const same=lastShown===tab,y=same?window.scrollY||0:0;lastShown=tab;$('#main').innerHTML='<div class="'+(animate&&!same?'section':'')+'">'+html+'</div>';nav();syncActionFeedback();if(!same&&animate)window.scrollTo(0,0);else if(same&&y)window.scrollTo(0,y);queueUiDraft()}
function rememberScreen(){if(tab==='taste')rememberTaste();else if(tab==='catalog')catalogQuery=$('#catq')?.value??catalogQuery;else if(tab==='scan'){scanData.text=$('#scanQuery')?.value??scanData.text;scanData.barcode=$('#barcode')?.value??scanData.barcode}else if(tab==='search')searchQuery=$('#searchq')?.value??searchQuery;else if(tab==='form'&&pendingForm)readForm();else if(tab==='stores')storeQuery=$('#storeq')?.value??storeQuery}
function snapshotScreen(){return {tab,current,pendingForm,scroll:window.scrollY||0}}
function restoreScreen(s){const generation=++navigationGeneration;tab=s.tab;current=s.current?.uid?shelf.find(x=>x.uid===s.current.uid)||s.current:s.current??null;pendingForm=s.pendingForm??null;lastShown='';let result=render();Promise.resolve(result).finally(()=>requestAnimationFrame(()=>{if(generation===navigationGeneration&&tab===s.tab)window.scrollTo(0,s.scroll||0)}))}
function saveRoot(discard=false){rememberScreen();if(discard){let base=history.find(x=>x.tab===activeRoot);rootPages[activeRoot]={screen:base||{tab:activeRoot,scroll:0},history:[]};}else rootPages[activeRoot]={screen:snapshotScreen(),history:history.slice()}}
function switchRoot(t){if(!roots.includes(t)||activeRoot===t)return;saveRoot();closeSheet(true);activeRoot=t;let saved=rootPages[t];history=saved?.history?.slice()||[];restoreScreen(saved?.screen||{tab:t,scroll:0})}
function setTab(t,discard=false){if(roots.includes(t)){if(activeRoot!==t)saveRoot(discard);else rememberScreen();activeRoot=t;delete rootPages[t]}else rememberScreen();history=[];restoreScreen({tab:t,scroll:0})}
function push(t){rememberScreen();history.push(snapshotScreen());if(t==='stores'&&storeQuery===null){selectedCity=prefs.address.split(' · ')[0]||'';storeQuery=selectedCity}restoreScreen({tab:t,current,pendingForm,scroll:0})}
window.handleBack=()=>{if(document.getElementById("overlay")){closeSheet();return true}if(history.length){rememberScreen();let s=history.pop();restoreScreen(s);return true}if(activeRoot!=='shelf'){switchRoot('shelf');return true}if(tab!=='shelf'){setTab('shelf');return true}return false};
const btn=(text,action,value='',cls='')=>'<button class="'+cls+'" data-act="'+action+'" data-v="'+e(value)+'">'+e(text)+'</button>';
const headline=(title,sub='')=>'<div class="eyebrow">ЛИЧНАЯ ВИННАЯ КОЛЛЕКЦИЯ</div><h1 style="margin-top:8px">'+e(title)+'</h1>'+(sub?'<p class="smalltext">'+e(sub)+'</p>':'');
const bottleSVG='<div class="placeholder"><svg viewBox="0 0 60 136"><path d="M23 3h14v33c0 11 7 11 11 24l2 58c0 11-2 14-9 14H19c-7 0-9-3-9-14l2-58c4-13 11-13 11-24Z"/><path d="M23 14h14M14 75h32v39H14Z" stroke="#aaa99a" fill="none"/></svg></div>';
function pic(o){let u=String(o.photo||'');if(/^https:\/\/(terroir\.local\/photo\/[a-f0-9-]+\.jpg|cdn\.api\.lenta\.com\/|rskrf\.ru\/|images\.openfoodfacts\.org\/)/i.test(u))return '<img loading="lazy" src="'+e(u)+'" alt="" onerror="this.outerHTML=bottleSVG">';return bottleSVG}
function money(n){let v=Number(n);return Number.isFinite(v)&&v>0?new Intl.NumberFormat('ru-RU',{maximumFractionDigits:2}).format(v)+' ₽':''}
function dt(n){return n?new Date(+n).toLocaleString('ru-RU',{day:'2-digit',month:'2-digit',year:'2-digit',hour:'2-digit',minute:'2-digit'}):'—'}
function size(n){return !n?'—':n<1024*1024?Math.round(n/1024)+' КБ':(n/1024/1024).toFixed(1)+' МБ'}
function compactName(x){return String(x||'').normalize('NFD').replace(/\p{M}/gu,'').toLowerCase().replace(/ё/g,'е').replace(/[^\p{L}\p{N}]+/gu,' ').trim()}
function volumeML(v){let x=String(v||'').toLowerCase().replace(',','.');let m=x.match(/(\d+(?:\.\d+)?)\s*(ml|мл|l|л)(?:\s|$)/i);if(!m)return '';return String(Math.round(Number(m[1])*(m[2]==='l'||m[2]==='л'?1000:1)))}
function exact(o,x){return !!(o.year&&x.year&&o.year===x.year&&volumeML(o.volume)&&volumeML(o.volume)===volumeML(x.volume)&&compactName(o.name)===compactName(x.name))}
function shownName(x,compact=false){
 let n=String(x.name||'').trim();let quoted=n.match(/\u00ab([^\u00bb]+)\u00bb/);if(quoted&&quoted[1].length>=5)n=quoted[1].trim();
 // Strip only standard descriptive/legal prefixes, keep the full stored name unchanged.
 n=n.replace(/^(?:\u0412\u0438\u043d\u043e|wine)\s+(?:(?:\u0440\u043e\u0441\u0441\u0438\u0439\u0441\u043a\u043e\u0435|\u0433\u0435\u043e\u0433\u0440\u0430\u0444\u0438\u0447\u0435\u0441\u043a\u043e\u0433\u043e|\u0437\u0430\u0449\u0438\u0449\u0435\u043d\u043d\u043e\u0433\u043e|\u0443\u043a\u0430\u0437\u0430\u043d\u0438\u044f|\u0441\u0443\u0445\u043e\u0435|\u0431\u0435\u043b\u043e\u0435|\u043a\u0440\u0430\u0441\u043d\u043e\u0435|\u0438\u0433\u0440\u0438\u0441\u0442\u043e\u0435|\u0437\u0433\u0443|\u0437\u043d\u043c\u043f|\u0432\u044b\u0434\u0435\u0440\u0436\u0430\u043d\u043d\u043e\u0435)\s+)*/iu,'').trim()||n;
 if(/^\d{4}$/.test(String(x.year||'')))n=n.replace(/(?:\s*[,(/-]?\s*(?:19|20)\d{2}\s*(?:\u0433\.?|\))?\s*)$/u,'').trim()+' '+x.year;
 if(compact){let cut=n.match(/^[\p{L}\p{N}&' .-]+/u);if(cut&&cut[0].trim().length>=5)n=cut[0].trim();n=n.replace(/\s+(?:0[.,]75|750)\s*(?:ml|l|\u043b|\u043c\u043b)?$/iu,'');}
 return n||String(x.name||'');
}
function shelfDisplayName(x){let n=shownName(x,true).replace(/\s+(?:19|20)\d{2}\s*$/,'').trim();if(n.length<=35)return n;
 let words=n.split(/\s+/),out='';for(let word of words){if((out?out+' '+word:word).length>35)break;out+=(out?' ':'')+word}
 if(!out)out=Array.from(n).slice(0,32).join('');return out.trim()+'…';}
function ratingCompatible(x){let year=String(x.year||'').trim(),source=String(x.ratingYear||'').trim(),named=String(x.name||'').match(/(?:19|20)\d{2}\s*(?:\u0433\.?|\))?\s*$/u)?.[0].match(/\d{4}/)?.[0];return !year||(!source&&!named)||year===(source||named)}
function labelRole(text,barcode){
 const t=String(text||'').trim(),lines=t.split(/\r?\n/).filter(x=>x.trim()).length;
 let back=(/(?:importer|importateur|ingredients|sulphites|contains|(?:\u0438\u043c\u043f\u043e\u0440\u0442\u0435\u0440|\u0441\u043e\u0441\u0442\u0430\u0432|\u0441\u043e\u0434\u0435\u0440\u0436\u0438\u0442|\u043f\u0440\u043e\u0438\u0437\u0432\u043e\u0434\u0438\u0442\u0435\u043b\u044c))/iu.test(t)?3:0)+(/\d\s*%\s*(?:vol|alc|\u043e\u0431)/i.test(t)?1:0)+(/\d\s*(?:ml|cl|\u043c\u043b)\b/i.test(t)?1:0)+(barcode?3:0)+(lines>=7&&t.length>=180?2:0);
 let front=(/\b(?:19|20)\d{2}\b/.test(t)?2:0)+(lines<=5&&t.length<120?2:0)+(/\b(?:sauvignon|cabernet|merlot|chardonnay|champagne|brut|riesling|pinot|tradition)\b/i.test(t)?2:0);
 return back>=4&&back>front?'back':front>=4&&back<2?'front':'unknown';
}
function frontYear(text){let ys=[...new Set(String(text||'').match(/\b(?:19|20)\d{2}\b/g)||[])].filter(x=>+x<=new Date().getFullYear());return ys.length===1?ys[0]:''}
function setYearFromLabel(f,year){if(!year)return;let source=f.fieldSources?.year;if(!f.year||(!['manual','label'].includes(source)&&!f.uid)){f.year=year;f.fieldSources={...(f.fieldSources||{}),year:'label'}}}
function labelPhotoFor(x){if(x.photoRole==='front'&&x.photo&&/^https:\/\/terroir\.local\/photo\//.test(x.photo))return x.photo;if(!x.photo&&!x.backRole&&x.backPhoto&&(x.backRoleSuggestion==='front'||labelRole(x.backText,'')==='front'))return x.backPhoto;return ''}
function sameStore(o){return o.linked && String(o.linked.shop)===String(prefs.store)}
const shelfPriceAttempt=new Set();
function confirmedLenta(o,x){
 if(!catalogueCompatible(o,x))return false;
 if(!prefs.store||String(x.shop)!==String(prefs.store))return false;
 if(o.year&&x.year&&String(o.year)!==String(x.year))return false;
 if(o.volume&&x.volume&&volumeML(o.volume)&&volumeML(x.volume)&&volumeML(o.volume)!==volumeML(x.volume))return false;
 if(o.linked?.id&&String(o.linked.id)===String(x.id))return !o.year||!o.linked.year||o.year===o.linked.year;
 if(o.source==='lenta'&&String(o.id)===String(x.id))return true;
 const key=v=>String(v||'').replace(/^0+/,'');
 if(o.barcode&&x.barcode&&key(o.barcode)===key(x.barcode))return (!o.volume||!x.volume||!volumeML(o.volume)||!volumeML(x.volume)||volumeML(o.volume)===volumeML(x.volume));
 let a=wineCore(shownName(o)),c=wineCore(shownName(x));return a.length>=2&&a.length===c.length&&a.every(k=>c.includes(k))&&!!volumeML(o.volume)&&volumeML(o.volume)===volumeML(x.volume)&&(!o.year||!x.year||o.year===x.year);
}
let shelfPriceWorking=null;
// Exact SKU lookup never depends on which alphabetical catalogue page is visible.
async function lentaMatches(entry,shop,revision,cache){
 const sku=entry.linked?.id||(entry.source==='lenta'?entry.id:'');
 if(sku){let k='sku|'+sku;if(!cache.has(k))cache.set(k,await call('lentaSku',shop,String(sku)));const rows=cache.get(k).filter(x=>confirmedLenta(entry,x));if(rows.length)return rows;}
 const matches=new Map();
 for(const q of [...new Set([entry.barcode,shownName(entry),entry.name].filter(Boolean))].slice(0,3)){
  let offset=0;do{
   const k=q+'|'+offset;if(!cache.has(k))cache.set(k,await call('lentaPage',shop,q,offset,100));const page=cache.get(k);
   if(String(page.revision)!==revision)throw Error(catalogText('changed'));
   for(const x of page.items)if(confirmedLenta(entry,x))matches.set(x.id,x);
   offset+=page.items.length;if(matches.size>1||offset>=page.total||!page.items.length)break;
  }while(true);
  if(matches.size)break;
 }
 return [...matches.values()];
}
function syncShelfPrices(){
 if(shelfPriceWorking)return shelfPriceWorking;
 if(!prefs.store||!stats.lenta?.updated)return Promise.resolve(false);
 const store=String(prefs.store),revision=String(stats.lenta.updated),cache=new Map();
 const promise=(async()=>{let changed=false,complete=true;
  for(const entry of shelf.map(x=>({...x,linked:x.linked?{...x.linked}:null}))){
   if(String(prefs.store)!==store||String(stats.lenta?.updated)!==revision){complete=false;break;}
   const uid=entry.uid,signature=[uid,store,revision,entry.barcode,entry.year,entry.volume,entry.name,entry.linked?.id||''].join('|');
   if(!uid||shelfPriceAttempt.has(signature))continue;shelfPriceAttempt.add(signature);
   try{
    const matches=await lentaMatches(entry,store,revision,cache);
    let row=shelf.find(x=>x.uid===uid);if(!row||row.name!==entry.name||row.year!==entry.year||row.barcode!==entry.barcode||row.volume!==entry.volume||row.linked?.id!==entry.linked?.id||String(prefs.store)!==store||String(stats.lenta?.updated)!==revision)continue;
    if(matches.length===1){const before=JSON.stringify([row.linked||{},row.catalogPhoto||'']),old=row.linked;linkLenta(row,matches[0]);if(!money(row.linked.price)&&old&&String(old.shop)===store&&String(old.id)===String(row.linked.id)&&money(old.price)){row.linked.price=old.price;row.linked.seen=old.seen;row.linked.unconfirmed=true;}if(before!==JSON.stringify([row.linked,row.catalogPhoto||'']))changed=true;}
    else if(sameStore(row)&&row.linked.price&&!row.linked.unconfirmed){row.linked.unconfirmed=true;changed=true;}
   }catch(_){shelfPriceAttempt.delete(signature);complete=false;const row=shelf.find(x=>x.uid===uid);if(row&&sameStore(row)&&row.linked.price&&String(row.linked.id)===String(entry.linked?.id)&&!row.linked.unconfirmed){row.linked.unconfirmed=true;changed=true;}/* never erase a confirmed price on an interrupted lookup */}
  }
  if(changed){if(!save())return false;if(tab==='shelf')renderShelf();else if(tab==='detail'&&current?.uid){current=shelf.find(x=>x.uid===current.uid)||current;renderDetail()}}
  return complete;
 })();shelfPriceWorking=promise;promise.finally(()=>{if(shelfPriceWorking===promise)shelfPriceWorking=null;if(store!==String(prefs.store)||revision!==String(stats.lenta?.updated))syncShelfPrices()});return promise;
}
function shelfPrice(o){return sameStore(o)&&(!o.year||!o.linked.year||o.year===o.linked.year)?money(o.linked.price):''}
function shelfPriceOld(o){return !!(sameStore(o)&&(o.linked.unconfirmed||!o.linked.seen||Date.now()-Number(o.linked.seen)>30*60000||catalogRefreshError));}
function priceHTML(o){let price=shelfPrice(o);return '<span class="price">'+(price?'<small>'+e(prefs.lang==='ru'?'\u041b\u0435\u043d\u0442\u0430':'Lenta')+(shelfPriceOld(o)?' *':'')+'</small><strong>'+e(price)+'</strong>':'')+'</span>'}

const shelfArtAttempts=new Set();
function artKey(x){return [x.barcode||'',x.catalogPhoto||x.photo||'',x.year||'',x.volume||'',labelPhotoFor(x)||'',x.linked?.id||x.id||''].join('|')}
// A catalogue's selected packshot is authoritative, even before background removal.
function exactLentaPhoto(url,sku){
 try{let u=new URL(String(url||''));return /^\d+$/.test(String(sku||''))&&u.protocol==='https:'&&u.hostname==='cdn.api.lenta.com'&&!u.port&&!u.username&&!u.password&&u.pathname.includes('/photo/'+sku+'/')?u.href:''}catch(_){return ''}
}
// Identity, catalogue visuals, personal evidence and shop prices are independent.
// The catalogue photo is authoritative only for a compatible, explicitly linked product.
const catalogueRanks={lenta:0,roskachestvo:1,openfoodfacts:2,xwines:3,lwin:4,winesensed:5};
function catalogueIdentity(x){return ['barcode','name','brand','year','volume','abv','kind'].map(k=>conflictNorm(k,x[k])||compactName(x[k])).join('|')}
function catalogueCompatible(a,b){
 for(const k of ['barcode','year','volume','abv']){
  const x=conflictNorm(k,a[k]),y=conflictNorm(k,b[k]);if(x&&y&&x!==y)return false;
 }
 const brandA=roman(a.brand||''),brandB=roman(b.brand||'');
 if(brandA&&brandB&&substantialConflict('brand',brandA,brandB))return false;
 const an=wineCore(a.name||''),bn=wineCore(b.name||'');
 if(an.length>=2&&bn.length>=2&&!an.some(v=>bn.includes(v)))return false;
 if(a.kind&&b.kind&&compactName(a.kind)!==compactName(b.kind)){
  const kind=v=>{let t=roman(v);return /sparkling|igrist|champagne/.test(t)?'sparkling':/still|tikh/.test(t)?'still':''};
  const x=kind(a.kind),y=kind(b.kind);if(x&&y&&x!==y)return false;
 }
 return true;
}
function catalogueSafePhoto(source,id,url){
 if(source==='lenta')return exactLentaPhoto(url,id);
 try{const u=new URL(String(url||'')),host={roskachestvo:'rskrf.ru',openfoodfacts:'images.openfoodfacts.org'}[source];
  return host&&u.protocol==='https:'&&u.hostname===host&&!u.port&&!u.username&&!u.password?u.href:''
 }catch(_){return ''}
}
function catalogueRef(x){
 const l=x.linked||(x.source==='lenta'?x:null);
 if(l&&catalogueCompatible(x,l)){
  const id=String(l.id||''),url=exactLentaPhoto(x.catalogPhoto,id)||exactLentaPhoto(x.photo,id);
  if(url)return {source:'lenta',id,url,key:['lenta',id,url,catalogueIdentity(x)].join('|')};
 }
 const m=x.catalogMatch;
 if(m&&m.identity===catalogueIdentity(x)){
  const url=catalogueSafePhoto(m.source,m.id,m.url);
  if(url)return {source:m.source,id:m.id,url,key:[m.source,m.id,url,m.identity].join('|')};
 }
 return null
}
const localCataloguePhoto=u=>/^https:\/\/terroir\.local\/photo\/[a-f0-9-]+\.jpg$/i.test(u||'');
const localCatalogueArt=u=>/^https:\/\/terroir\.local\/art\/[a-f0-9-]+\.png$/i.test(u||'');
function catalogueMarkup(x){
 const ref=catalogueRef(x);if(!ref)return '';
 const cache=x.catalogImageCache?.key===ref.key?x.catalogImageCache:{};
 const old=ref.source==='lenta'&&x.catalogPackshotKey===artKey(x)&&localCataloguePhoto(x.catalogPackshot)?x.catalogPackshot:'';
 const own=ref.source==='lenta'&&x.source==='lenta'&&String(x.id)===String(ref.id)&&x.photoRole!=='front'&&localCataloguePhoto(x.photo)?x.photo:'';
 const list=[...new Set([localCataloguePhoto(cache.photo)?cache.photo:'',own,old,ref.url].filter(Boolean))];
 const main=list.shift(),source=sourceNames[ref.source]||ref.source;
 const raw='<img class="shelf-packshot catalog-fallback" alt="'+e(source)+'" loading="lazy" src="'+e(main)+'" data-uid="'+e(x.uid||'')+'" data-key="'+e(ref.key)+'" data-next="'+e(JSON.stringify(list))+'" onload="shelfPackshotLoaded(this)" onerror="shelfPackshotFailed(this)">';
 const cutArt=localCatalogueArt(cache.art)?cache.art:!frontLabel(x)&&ref.source==='lenta'&&x.artKey===artKey(x)&&localCatalogueArt(x.art)?x.art:'';
 const cut=cutArt?'<img class="shelf-packshot cutout" alt="'+e(source)+'" loading="lazy" src="'+e(cutArt)+'" data-uid="'+e(x.uid||'')+'" data-key="'+e(ref.key)+'" onload="shelfPackshotLoaded(this)" onerror="shelfPackshotFailed(this)">':'';
 return raw+cut+'<small class="catalog-origin">'+e(syncText('image')+': '+source)+'</small>';
}
const catalogueImageAttempts=new Map();
function repaintCatalogue(row){
 if(tab==='shelf'){let i=shelf.indexOf(row),el=$('.bottle[data-act="shelf-detail"][data-v="'+i+'"] .shelf-art');if(el)el.outerHTML=shelfBottleHTML(row)}
 else if(tab==='detail'&&current?.uid===row.uid){const el=$('.hero .shelf-art');if(el)el.outerHTML=shelfBottleHTML(row)}
}
function ensureCatalogueImage(row,force=false){
 const ref=catalogueRef(row);if(!ref||!row.uid||typeof b.cachePic!=='function'||document.hidden||!window.shelfForeground)return;
 if(row.catalogImageCache?.key===ref.key&&localCataloguePhoto(row.catalogImageCache.photo))return;
 const k=row.uid+'|'+ref.key,prev=catalogueImageAttempts.get(k);
 if(prev?.working||(!force&&prev&&Date.now()-prev.at<60000))return;
 catalogueImageAttempts.set(k,{working:true,at:Date.now()});
 call('cachePic',ref.url).then(result=>{
  const x=shelf.find(y=>y.uid===row.uid);if(!x||catalogueRef(x)?.key!==ref.key||!localCataloguePhoto(result?.photo))return;
  x.catalogImageCache={key:ref.key,photo:result.photo,art:localCatalogueArt(result.art)?result.art:''};save();repaintCatalogue(x);
 }).catch(()=>{}).finally(()=>{catalogueImageAttempts.set(k,{working:false,at:Date.now()})});
}
function shelfCataloguePhotos(x){
 let sku=String(x.source==='lenta'?x.id||x.linked?.id||'':x.linked?.id||'');
 if(!/^\d+$/.test(sku)||x.year&&x.linked?.year&&String(x.year)!==String(x.linked.year))return [];
 const remote=exactLentaPhoto(x.catalogPhoto,sku)||exactLentaPhoto(x.photo,sku),local=u=>/^https:\/\/terroir\.local\/photo\/[a-f0-9-]+\.jpg$/i.test(u||'');
 let cached=x.catalogPackshotKey===artKey(x)&&local(x.catalogPackshot)?x.catalogPackshot:'';
 let own=x.source==='lenta'&&x.photoRole!=='front'&&local(x.photo)?x.photo:'';
 return [...new Set([cached,own,remote].filter(Boolean))];
}
function shelfPackshotLoaded(img){
 const parent=img.parentElement;if(!parent)return;img.dataset.ready='true';
 parent.classList.add('packshot-ready');if(img.classList.contains('cutout'))parent.classList.add('cutout-ready');
}
function shelfPackshotFailed(img){
 const p=img.parentElement;if(!p)return;
 const row=shelf.find(x=>x.uid===img.dataset.uid),cache=row?.catalogImageCache;
 if(cache?.key===img.dataset.key&&(img.src===cache.photo||img.src===cache.art)){
   delete row.catalogImageCache;save();
   ensureCatalogueImage(row)
 }
 if(img.dataset.next){const next=JSON.parse(img.dataset.next);if(next.length){img.src=next.shift();img.dataset.next=JSON.stringify(next);return}}
 const cut=img.classList.contains('cutout');img.remove();if(cut)p.classList.remove('cutout-ready');
 if(!p.querySelector('.shelf-packshot[data-ready="true"]'))p.classList.remove('packshot-ready');
}
function frontLabel(x){return x.photoRole==='front'&&/^https:\/\/terroir\.local\/photo\/[a-f0-9-]+\.jpg$/i.test(x.photo||'')?x.photo:''}
function paperReady(x){return !!frontLabel(x)&&['rect','oval'].includes(x.frontPaper)}
function labelKey(x){return 'paper4|'+(x.frontPaper||'')+'|'+frontLabel(x)}
function outlineText(){
 return ({ru:'Выделить этикетку',en:'Outline label',fr:'Délimiter l’étiquette',es:'Delimitar etiqueta',it:'Delinea etichetta'})[prefs.lang]||'Outline label'
}
function labelFailed(img){
 const row=shelf.find(x=>x.uid===img.dataset.uid);
 if(row&&row.labelArt===img.getAttribute('href')){
    delete row.labelArtKey;delete row.artRetry;save();
    shelfArtAttempts.delete(row.uid+'|'+artKey(row));
 }
 b.labelState('front','missing',true,img.dataset.back==='1');
 const box=img.closest('.shelf-art');box.classList.add('lost-label');box.setAttribute('aria-label',outlineText());
 const notice=box.querySelector('.shelf-label');notice.textContent='✎';notice.hidden=false;
 img.remove()
}
let glassSequence=0;
// Inspect the already decoded local PNG in the same paint. Keep the native
// cylindrical mesh and let SVG scale it uniformly, including older cached art.
function fitPersonalLabel(image){
 const svg=image.ownerSVGElement;
 if(!svg||!image.isConnected)return;
 const box=['width','height'].map(k=>image.getAttribute(k));
 let ratio=0;
 try{
   image.removeAttribute('width');image.removeAttribute('height');
   const size=image.getBBox();
   if(size.width>0)ratio=size.height/size.width;
 }catch(_){ratio=0}finally{
   image.setAttribute('width',box[0]);image.setAttribute('height',box[1]);
 }
 if(ratio>1.8&&svg.dataset.still==='1'){
   // Slim, high-shouldered glass. The straight wall spans y=48..125.
   svg.querySelector('.body').setAttribute('d','M23 3h14v28c0 8 10 8 10 17v77q0 7-7 7H20q-7 0-7-7V48c0-9 10-9 10-17Z');
   svg.querySelector('.shine').setAttribute('d','M25 5v25q0 6-5 10l-3 5');
   svg.querySelector('.base').setAttribute('d','M17 127q13 3 26 0');
   image.setAttribute('x',14);image.setAttribute('y',50);
   image.setAttribute('width',32);image.setAttribute('height',74);
 }
 image.dataset.fit='ready';
 b.labelState('front','visible',true,image.dataset.back==='1');
}
function personalBottle(x,glass,sparkling,shape,photo){
 const gradient='glass'+(++glassSequence),width=sparkling?42:36;
 const paper=photo&&paperReady(x);
 const overlay=paper?'<image class="paper" x="'+(30-width/2)+'" y="65" width="'+width+'" height="55" preserveAspectRatio="xMidYMid meet" href="'+e(photo)+'" data-uid="'+e(x.uid||'')+'" data-back="'+(x.backPhoto?1:0)+'" onload="fitPersonalLabel(this)" onerror="labelFailed(this)"/>':'';
 return '<div class="shelf-art personal-glass '+(paper?'with-paper':'lost-label')+'" aria-label="'+e(paper?labelText('front'):outlineText())+'">'+
 '<svg aria-hidden="true" viewBox="0 0 60 136" data-still="'+(sparkling?0:1)+'"><defs><linearGradient id="'+gradient+'">'+
 '<stop stop-color="#101410"/><stop offset=".09" stop-color="'+glass+'"/><stop offset=".18" stop-color="#727865"/><stop offset=".25" stop-color="'+glass+'"/><stop offset=".62" stop-color="#22291e"/><stop offset=".85" stop-color="'+glass+'"/><stop offset="1" stop-color="#0e130d"/></linearGradient></defs>'+
 '<path class="body" fill="url(#'+gradient+')" stroke="#121810" stroke-width=".6" d="'+shape+'"/>'+
 '<path fill="#352522" d="M22 3h16v26H22z"/><path d="M22 6h16M22 26h16" stroke="#ae9062"/>'+
 '<path class="shine" fill="none" stroke="#fff" opacity=".29" stroke-width="1.5" stroke-linecap="round" d="M25 5v30q0 7 -6 15M16 57l-1 5"/>'+
 '<path class="base" d="M14 126q16 4 32 0" fill="none" stroke="#10140d" stroke-width="3"/>'+overlay+
 '</svg><span class="shelf-label" '+(paper?'hidden':'')+'>'+(paper?'':'✎')+'</span>'+catalogueMarkup(x)+'</div>'
}
function shelfBottleHTML(x){
 let photo=String((x.labelArtKey===artKey(x)||frontLabel(x)&&x.labelArtKey===labelKey(x))?x.labelArt||'':'');if(!/^https:\/\/terroir\.local\/art\/[a-f0-9-]+\.png$/i.test(photo))photo='';
 const k=String(x.kind||'').toLowerCase(),glass=/(white|blanc|бел)/.test(k)?'#858750':/(rose|rosé|роз)/.test(k)?'#ae7770':'#373b35';
 const name='';const sparkling=/sparkling|champagne|igrist|\u0438\u0433\u0440\u0438\u0441\u0442/.test(k);const shape=sparkling?'M22 3h16v30c0 11 8 18 13 32l3 52c0 11-4 15-12 15H18c-8 0-12-4-12-15l3-52c5-14 13-21 13-32Z':'M23 3h14v33c0 11 7 11 11 24l2 58c0 11-2 14-9 14H19c-7 0-9-3-9-14l2-58c4-13 11-13 11-24Z';
 let result='<div class="shelf-art"><svg aria-hidden="true" viewBox="0 0 60 136"><path fill="'+glass+'" stroke="#34392c" stroke-width=".6" d="'+shape+'"/><path fill="#252a26" d="M23 3h14v30H23Z"/><path fill="#f1e4c9" d="M13 70h34v42H13Z"/><path fill="none" stroke="#fff" opacity=".21" stroke-width="3" stroke-linecap="round" d="M17 60v59"/></svg><span class="shelf-label">'+(photo?'<img loading="lazy" src="'+e(photo)+'" alt="" onerror="this.remove()">':e(name))+'</span>';
 const front=frontLabel(x);
 if(front)return personalBottle(x,glass,sparkling,shape,x.labelArtKey===labelKey(x)?photo:'');
 const preferred=catalogueMarkup(x);if(preferred)return result+preferred+'</div>';
 if(x.linked&&!catalogueCompatible(x,x.linked))return result+'</div>';
 const backups=shelfCataloguePhotos(x);if(backups.length){const source=backups.shift();result+='<img class="shelf-packshot catalog-fallback" alt="" loading="lazy" src="'+e(source)+'" data-next="'+e(JSON.stringify(backups))+'" onload="shelfPackshotLoaded(this)" onerror="shelfPackshotFailed(this)">';}
 if((x.artKey===artKey(x)||x.artKey===[x.barcode||'',x.photo||'',x.year||'',x.volume||'',labelPhotoFor(x)||'',x.linked?.id||x.id||''].join('|')||x.artKey===artKey(x).split('|').slice(0,4).join('|'))&&/^https:\/\/terroir\.local\/art\/[a-f0-9-]+\.png$/i.test(x.art||''))result+='<img class="shelf-packshot cutout" alt="" loading="lazy" src="'+e(x.art)+'" onload="shelfPackshotLoaded(this)" onerror="shelfPackshotFailed(this)">';
 return result+'</div>';
}
const artInFlight=new Set();
function shouldRetryArt(previous,key,now,restored,revision){
 if(!previous||previous.key!==key)return true;
 if(previous.final&&String(previous.catalogRevision||'')===String(revision||''))return previous.missing===true&&restored&&previous.nextAt<=now;
 return previous.nextAt<=now||(!previous.final&&restored);
}
function ensureShelfArt(visible,networkRestored=false){
 if(typeof b.bottleArt!=='function'||document.hidden||!window.shelfForeground)return;
 let jobs=[];try{jobs=JSON.parse(b.outstandingShelfJobs()||'[]')}catch(_){}
 for(const row of visible){ensureCatalogueImage(row,networkRestored);if(!row.uid||(!row.barcode&&!row.photo&&!row.id&&!row.linked?.id&&!labelPhotoFor(row)))continue;
  const key=artKey(row),uid=row.uid,attempt=uid+'|'+key,now=Date.now();
  if(frontLabel(row)&&!paperReady(row))continue;
  if(!frontLabel(row)&&(catalogueRef(row)||row.linked&&!catalogueCompatible(row,row.linked)))continue;
  if(frontLabel(row)?row.labelArt&&row.labelArtKey===labelKey(row):row.art&&(row.artKey===key||row.artKey===[row.barcode||'',row.photo||'',row.year||'',row.volume||'',labelPhotoFor(row)||'',row.linked?.id||row.id||''].join('|'))||row.labelArt&&row.labelArtKey===key)continue;
  if(artInFlight.has(attempt)||jobs.some(j=>j.uid===uid&&j.photoState==='pending'&&!j.attempts&&j.photoUrl===row.photo))continue;
  let previous=row.artRetry?.policy===(frontLabel(row)?'paper4':'catalog-fallback-v1')?row.artRetry:{},same=previous.key===key;
  if(!shouldRetryArt(previous,key,now,networkRestored,stats.lenta?.updated))continue;
  if(!same&&shelfArtAttempts.has(attempt)&&!networkRestored)continue;
  shelfArtAttempts.add(attempt);artInFlight.add(attempt);
  const markFailure=(retryable,missing)=>{let x=shelf.find(x=>x.uid===uid);if(!x||artKey(x)!==key)return;let n=same?Number(previous.count||0)+1:1;x.artRetry={policy:frontLabel(x)?'paper4':'catalog-fallback-v1',key,count:n,nextAt:Date.now()+Math.min(3600000,15000*Math.pow(2,Math.min(8,n-1))),final:!retryable,missing:!!missing,catalogRevision:String(stats.lenta?.updated||'')};save()};
  call('bottleArt',JSON.stringify({...row,labelPhoto:labelPhotoFor(row)})).then(result=>{
   const x=shelf.find(x=>x.uid===uid);if(!x||artKey(x)!==key)return;
   const sku=x.source==='lenta'?x.id||x.linked?.id:x.linked?.id,remote=exactLentaPhoto(result?.catalogPhoto,sku);
   const cached=remote&&/^https:\/\/terroir\.local\/photo\/[a-f0-9-]+\.jpg$/i.test(result?.cachedCatalogPhoto||'');
   if(!result?.art&&!result?.labelArt&&!cached){markFailure(result?.retryable==='true'||result?.retryable===true,result?.missing==='true');return}
   if(cached){x.catalogPhoto=remote;x.catalogPackshot=result.cachedCatalogPhoto;x.catalogPackshotKey=artKey(x)}
   const resolvedKey=artKey(x);
   if(result.art){x.art=result.art;x.artKey=resolvedKey;x.artSource=result.artSource||''}
   if(result.labelArt){x.labelArt=result.labelArt;x.labelArtKey=frontLabel(x)?labelKey(x):resolvedKey}
   if(!result.art&&!result.labelArt)x.artRetry={policy:'catalog-fallback-v1',key:resolvedKey,final:true,missing:false,nextAt:Date.now()+3600000,catalogRevision:String(stats.lenta?.updated||'')};else delete x.artRetry;
   save();if(tab==='shelf'){let i=shelf.indexOf(x),el=document.querySelector('.bottle[data-act="shelf-detail"][data-v="'+i+'"] .shelf-art');if(el)el.outerHTML=shelfBottleHTML(x)}else if(tab==='detail'&&current?.uid===uid){current=x;renderDetail()}
  }).catch(()=>markFailure(true,false)).finally(()=>artInFlight.delete(attempt));
 }
}
const legacyLabelAttempts=new Set();
function checkLegacyLabels(rows){for(const x of rows){if(!x.uid||x.photo||x.backRole||!x.backPhoto||x.backRoleSuggestion||legacyLabelAttempts.has(x.uid+'|'+x.backPhoto))continue;const uid=x.uid,url=x.backPhoto;legacyLabelAttempts.add(uid+'|'+url);call('readBack',url).then(r=>{let row=shelf.find(y=>y.uid===uid);if(!row||row.photo||row.backPhoto!==url)return;let role=labelRole(r.text,'');if(role==='front'){row.backRoleSuggestion='front';save();if(tab==='shelf')renderShelf();else if(tab==='detail'&&current?.uid===uid)renderDetail()}}).catch(()=>{})}}
function bottleCount(n){let a=Number(n)||0;if(prefs.lang==='ru'){let m=a%100,k=a%10;let word=m>=11&&m<=14?'\u0431\u0443\u0442\u044b\u043b\u043e\u043a':k===1?'\u0431\u0443\u0442\u044b\u043b\u043a\u0430':k>=2&&k<=4?'\u0431\u0443\u0442\u044b\u043b\u043a\u0438':'\u0431\u0443\u0442\u044b\u043b\u043e\u043a';return a+' '+word}const words={en:['bottle','bottles'],fr:['bouteille','bouteilles'],es:['botella','botellas'],it:['bottiglia','bottiglie']};return a+' '+(words[prefs.lang]||words.en)[a===1?0:1]}
function shelfColumns(cap){return cap<=10?2:cap<=20?3:cap<=30?4:5}
function renderShelf(){let cap=prefs.capacity==='all'?Math.max(10,shelf.length):+prefs.capacity;let columns=shelfColumns(cap);let visible=shelf.slice(0,cap);let count=cap;let cells=Array.from({length:count},(_,i)=>{let x=visible[i];return x?'<button class="bottle'+(x.uid&&x.uid===lastSavedUid?' just-saved':'')+'" data-act="shelf-detail" data-v="'+i+'">'+shelfBottleHTML(x)+'<span class="name">'+e(shelfDisplayName(x))+'</span><span class="shelf-vintage">'+e(x.year||'')+'</span>'+priceHTML(x)+'</button>':'<button class="bottle emptyBottle" data-act="add-manual" aria-label="Добавить бутылку">'+bottleSVG+'<span class="smalltext">＋</span></button>'}).join('');
show(headline('Моя полка')+'<div class="row between"><p style="font-weight:750;margin:12px 0">'+e(bottleCount(shelf.length))+'</p>'+btn('+ Добавить','add-menu')+'</div><div class="caps"><span class="smalltext">Показать</span>'+[10,20,30,50,'all'].map(n=>btn(n==='all'?'Все':n,'capacity',n,(String(n)===String(prefs.capacity)?'active':''))).join('')+'</div><div id="progress-init"></div><div class="rule"></div><div class="shelf" data-cols="'+columns+'">'+cells+'</div>'+(shelf.length?'<p class="smalltext">'+Math.min(cap,shelf.length)+' из '+shelf.length+' записей.</p>'+(visible.some(x=>shelfPrice(x)&&shelfPriceOld(x))?'<p class="smalltext">* '+e(catalogText('oldPrice'))+'</p>':''):'<div class="emptyNote"><h3>Твоя история начинается здесь.</h3><p class="smalltext">Добавь свою бутылку по фотографии, штрихкоду или из справочника.</p>'+btn('Добавить первую','add-menu','','primary')+'</div>')+(cap<shelf.length?btn('Показать все','capacity','all'):'')+'<div class="rule"></div>'+btn('Обновить цены на полке','refresh-shelf','','small')+'<div id="progress-lenta">'+progressHTML('lenta')+'</div><p class="smalltext">Личная коллекция хранится только на устройстве.</p>');ensureShelfArt(visible);checkLegacyLabels(visible);syncShelfPrices()}
function stockLabel(x){let raw=String(x.stock??'').trim();if(!raw||!Number.isFinite(Number(raw)))return 'Наличие неизвестно';return Number(raw)>0?'В наличии: '+raw+' шт.':'Нет в наличии'}
function stockClass(x){let raw=String(x.stock??'').trim();return !raw||!Number.isFinite(Number(raw))?'stock-unknown':Number(raw)>0?'stock-yes':'stock-no'}
let catalogRefreshError='';
const catalogCopy={ru:{checked:'Последняя проверка:',changed:'Каталог изменился. Повтори поиск.',old:'Показаны прежние результаты',next:'Показать ещё',of:'из',results:'Позиции',oldPrice:'Последняя известная цена. Актуальность не подтверждена.',searchError:'Поиск не завершён',retry:'Повторить поиск'},en:{checked:'Last checked:',changed:'Catalog changed. Search again.',old:'Showing previous results',next:'Show more',of:'of',results:'Items',oldPrice:'Last known price. Current price not confirmed.',searchError:'Search incomplete',retry:'Search again'},fr:{checked:'Dernière vérification :',changed:'Le catalogue a changé. Relancez la recherche.',old:'Résultats précédents',next:'Afficher plus',of:'sur',results:'Articles',oldPrice:'Dernier prix connu. Prix actuel non confirmé.',searchError:'Recherche incomplète',retry:'Relancer la recherche'},es:{checked:'Última comprobación:',changed:'El catálogo ha cambiado. Repite la búsqueda.',old:'Resultados anteriores',next:'Mostrar más',of:'de',results:'Artículos',oldPrice:'Último precio conocido. Precio actual no confirmado.',searchError:'Búsqueda incompleta',retry:'Repetir búsqueda'},it:{checked:'Ultima verifica:',changed:'Il catalogo è cambiato. Ripeti la ricerca.',old:'Risultati precedenti',next:'Mostra altri',of:'di',results:'Articoli',oldPrice:'Ultimo prezzo noto. Prezzo attuale non confermato.',searchError:'Ricerca incompleta',retry:'Ripeti la ricerca'}};
function catalogText(k){return (catalogCopy[prefs.lang]||catalogCopy.ru)[k]}
function freshnessHTML(){const data=stats.lenta,match=data&&String(data.note||'').match(/(?:магазин[а-я]*|shop)\s+(\d+)/i),time=data&&Number(data.updated),same=match&&match[1]===String(prefs.store);if(!same||!time||!data.count)return '<div class="catalog-fresh stale">Каталог для этого магазина ещё не проверен.'+(catalogRefreshError?'<small>'+e(catalogRefreshError)+'</small>':'')+'</div>';const recent=Date.now()-time<30*60000&&!catalogRefreshError;return '<div class="catalog-fresh '+(recent?'recent':'stale')+'" role="status" style="padding:5px 10px;margin:6px 0 12px;gap:2px">'+(recent?'':'<strong>Требуется обновление</strong>')+'<span>'+e(catalogText('checked'))+' '+e(dt(time))+'</span>'+(recent?'':'<small>Цены и остатки могут измениться. Рекомендуем обновлять каждые 30 минут.</small>')+(catalogRefreshError?'<small>'+e(catalogRefreshError)+'</small>':'')+'</div>'}
function refreshFreshness(){let el=$('#catalog-fresh');if(el)el.innerHTML=freshnessHTML()}
function ratingText(v){let raw=String(v??'').trim();if(!raw)return '';let n=Number(raw.replace(',','.'));return Number.isFinite(n)?new Intl.NumberFormat(prefs.lang||'ru',{maximumFractionDigits:2,minimumFractionDigits:2}).format(n):raw}
function grapesText(v){return String(v??'').replace(/^\[|\]$/g,'').replace(/['"]/g,'').trim()}
function ratingButton(x,i,detail=false){let score=ratingText(x.rating);if(!score)return '';return '<button type="button" class="cost rating rating-help" data-act="'+(detail?'rating-detail':'rating-help')+'" data-v="'+e(i)+'" aria-label="Что означает оценка? '+e(score)+'"><small>Оценка</small><span class="score">★ '+e(score)+' <span class="rating-question" aria-hidden="true">?</span></span></button>'}
function showRatingHelp(x){if(!x||!x.rating)return;let ros=x.source==='roskachestvo';sheet('<div class="sheet-grip"></div><div class="row between"><h2>Что означает оценка?</h2>'+btn('Закрыть','close-sheet','','quiet small')+'</div><div class="rating-explainer"><div class="eyebrow">'+e(sourceNames[x.source]||'Источник данных')+'</div><strong>★ '+e(ratingText(x.rating))+(ros?' / 5':'')+'</strong><p>'+e(x.name)+'</p></div>'+(ros?'<p>Это оценка качества вина экспертами «Винного гида России», не цена и не отзывы покупателей.</p><p>Эксперты оценивают внешний вид, аромат и вкус по 100-балльной шкале OIV и ГОСТ. Роскачество переводит результат в шкалу от 0 до 5. Чем выше балл, тем выше экспертная оценка качества.</p><p class="smalltext">С 2025 года повышенный стандарт исследования составляет 81 балл из 100 (4,05 из 5). Для более ранних исследований критерий мог отличаться.</p>'+btn('Почитать о методике ↗','rating-method','','primary'):'<p>Оценка взята из указанного источника. Его шкала не подтверждена; мы не пересчитываем баллы.</p>'))}
function listHTML(items,action='record',base=0,keep=false){if(!keep)records=items;return '<div class="list">'+items.map((x,j)=>{let i=j+base;let market=x.source==='lenta',price=market?money(x.price):'';let target=' data-act="'+action+'" data-v="'+i+'"';return '<article class="item wine-item"><div class="item-main"><button type="button" class="wine-main-action"'+target+'>'+pic(x)+'<div class="text"><strong>'+e(x.name)+'</strong><small>'+e([x.brand,x.country,grapesText(x.grapes)].filter(Boolean).join(' · '))+'</small><small class="'+(market?stockClass(x):'')+'">'+e(market?stockLabel(x):sourceNames[x.source]||'')+'</small>'+(x.approxNotes?'<small class="approx-note">'+e(x.approxNotes)+'</small>':'')+'</div></button>'+ratingButton(x,i)+'</div>'+(price?'<button class="price-footer"'+target+'><span>Цена в Ленте</span><strong>'+e(price)+'</strong></button>':'<button class="price-unknown-footer"'+target+'>Цена в Ленте неизвестна</button>')+'</article>'}).join('')+'</div>'}



let catalogState=null,catalogInFlight=null;
async function renderCatalog(){show(headline('Каталог Ленты')+'<button class="store" data-act="stores">⌖ '+e(prefs.address||'Выбрать магазин')+'　⌄</button><div id="catalog-fresh">'+freshnessHTML()+'</div><input id="catq" autocomplete="off" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="product-suggest-catq" placeholder="Название, производитель или сорт" value="'+e(catalogQuery)+'"><div id="product-suggest-catq" class="taste-suggest product-suggest" role="listbox" hidden></div><div class="row" style="margin-top:8px">'+btn('Найти','search-cat','','small')+btn('Обновить каталог','refresh-cat','','small right')+'</div><div id="progress-lenta">'+progressHTML('lenta')+'</div><div id="catalog-results"><p class="smalltext">Загрузка локального каталога…</p></div>');if(catalogState&&catalogState.shop===String(prefs.store)){paintCatalog();return}if(catalogInFlight&&catalogInFlight.shop===String(prefs.store))return catalogInFlight.promise;return fillCatalog()}
function paintCatalog(){const el=$('#catalog-results'),state=catalogState;if(tab!=='catalog'||!el||!state||state.shop!==String(prefs.store))return;const a=state.items||[],notice=state.error?'<div class="notice error" role="status"><strong>'+e(catalogText('searchError'))+'</strong><p>'+e(state.error)+'</p>'+(a.length?'<small>'+e(catalogText('old'))+': '+e(state.query||'—')+'</small>':'')+'<div>'+btn(catalogText('retry'),'search-cat','','small')+'</div></div>':'';el.innerHTML=notice+(a.length?'<p class="smalltext">'+e(catalogText('results'))+': '+a.length+' '+e(catalogText('of'))+' '+(state.total??a.length)+'</p>'+listHTML(a)+(a.length<state.total&&!state.error?'<div class="row" style="margin-top:12px">'+btn(catalogText('next'),'catalog-more','','small')+'</div>':''):state.error?'':'<div class="emptyNote">Нет совпадений в локальном каталоге. При необходимости обнови его для выбранного магазина.</div>')}
async function fillCatalog(query=catalogQuery,more=false){const shop=String(prefs.store),q=String(query),run=++catalogRun,previous=catalogState&&catalogState.shop===shop?catalogState:null;const append=!!(more&&previous&&previous.query===q&&!previous.error);const action=append?'catalog-more':'search-cat';actionFeedback(action,'busy');const promise=(async()=>{try{let page=await call('lentaPage',shop,q,append?previous.items.length:0,100);if(run!==catalogRun||shop!==String(prefs.store))return false;if(append&&page.revision!==previous.revision)throw Error(catalogText('changed'));catalogState={shop,query:q,items:append?[...previous.items,...page.items]:page.items,total:page.total,revision:page.revision};paintCatalog();actionFeedback(action);return true}catch(ex){if(run===catalogRun&&shop===String(prefs.store)){catalogState={...(previous||{shop,query:q,items:[]}),error:ex.message};paintCatalog();actionFeedback(action,'error')}return false}})();catalogInFlight={shop,query:q,promise};try{return await promise}finally{if(catalogInFlight?.promise===promise){catalogInFlight=null;if(feedbackStates.get(action)==='busy')actionFeedback(action)}}}
async function renderStores(){if(storeQuery===null){selectedCity=prefs.address.split(' · ')[0]||'';storeQuery=selectedCity}show(btn('← Назад','back','','quiet')+headline('Магазин','Выбери магазин для актуальных цен и наличия.')+'<div class="smalltext" style="margin-bottom:8px">Текущий магазин: '+e(prefs.address)+'</div><input id="storeq" autocomplete="off" role="combobox" aria-autocomplete="list" aria-controls="citySuggestions" aria-expanded="false" placeholder="Любой город или адрес" value="'+e(storeQuery)+'"><div id="citySuggestions" class="city-suggestions" role="listbox" hidden></div><div class="row wrap" style="margin-top:8px">'+btn('Все города','store-clear','','small')+btn('Обновить список','store-refresh','','small')+'</div><div id="progress-lenta">'+progressHTML('lenta')+'</div><div id="storesResult"><p class="smalltext">Читаю локальный список магазинов…</p></div>');try{if(!currentStoreList.length)currentStoreList=JSON.parse(b.storesCached());if(tab==='stores')fillStores();if(!currentStoreList.length){$('#storesResult').innerHTML='<p class="smalltext">Загружаю список магазинов…</p>';currentStoreList=await call('storesLive');if(tab==='stores')fillStores()}}catch(ex){if(tab==='stores')$('#storesResult').innerHTML='<div class="notice error">'+e(ex.message)+'</div>'}}
function storeNorm(s){return String(s||'').toLowerCase().replace(/ё/g,'е').replace(/\s+/g,' ').trim()}
function groceryStores(){return currentStoreList.filter(x=>['supermarket','hypermarket','AL','EC','MS'].includes(x.type))}
function cityMatches(q,stores){let cities=new Map();for(let x of stores){let name=String(x.cityName||'').trim(),key=storeNorm(name);if(!key)continue;if(!cities.has(key))cities.set(key,{name,count:0,key});cities.get(key).count++}return [...cities.values()].filter(x=>x.key.startsWith(q)||x.key.includes(q)).sort((a,b)=>Number(!a.key.startsWith(q))-Number(!b.key.startsWith(q))||a.name.localeCompare(b.name,'ru'))}
function fillStores(){let input=$('#storeq'),suggest=$('#citySuggestions');if(!input||!suggest)return;let q=storeNorm(input.value),tokens=q.split(' ').filter(Boolean),stores=groceryStores(),cities=q&&!selectedCity?cityMatches(q,stores):[];suggest.hidden=!cities.length;input.setAttribute('aria-expanded',String(!!cities.length));suggest.innerHTML=cities.length?cities.map(x=>'<button type="button" class="city-option" role="option" data-act="choose-city" data-v="'+e(x.name)+'"><span>'+e(x.name)+'</span><small>'+x.count+'</small></button>').join(''):'';let a=selectedCity?stores.filter(x=>storeNorm(x.cityName)===storeNorm(selectedCity)):stores.filter(x=>tokens.every(t=>storeNorm(x.cityName+' '+x.address).includes(t)));let rows=a.slice(0,100);$('#storesResult').innerHTML='<p class="smalltext">'+(q?'Найдено магазинов: '+a.length:'Всего магазинов: '+a.length)+(a.length>100?' · Введи город или адрес для уточнения':'')+'</p>'+(rows.length?'<div class="list">'+rows.map(x=>'<button class="item store-item" data-act="choose-store" data-v="'+e(x.id)+'"><div class="text"><strong>'+e(x.cityName+' · '+x.address)+'</strong><small>'+e(x.type==='hypermarket'?'Гипермаркет':x.type==='supermarket'?'Супермаркет':'Лента')+'</small></div>'+(String(x.id)===String(prefs.store)?'✓':'')+'</button>').join('')+'</div>':'<div class="emptyNote">Город или адрес не найден. Попробуй другую часть названия.</div>')}

function emptyTaste(){return {kind:'',sweetness:'',grape:'',body:0,acid:0,country:'',region:'',maker:'',year:'',abv:'',blend:'',food:'',minPrice:'',maxPrice:'',inStock:false}}
let tasteAdvancedOpen=false;let taste=emptyTaste(),tasteRequest=0,tasteResultState=null,tasteRefsOpen=false,tasteScroll=0;
function rememberTaste(){readTaste();if($('#taste-advanced'))tasteAdvancedOpen=$('#taste-advanced').open;tasteScroll=window.scrollY||0}
function optList(opts,selected){return opts.map(([v,n])=>'<option value="'+e(v)+'" '+(String(v)===String(selected)?'selected':'')+'>'+e(n)+'</option>').join('')}
function readTaste(){for(let k of ['sweetness','grape','body','acid','country','region','maker','year','abv','blend','food','minPrice','maxPrice']){let el=$('#taste-'+k);if(el)taste[k]=el.value.trim()}taste.body=+taste.body||0;taste.acid=+taste.acid||0;let stock=$('#taste-inStock');if(stock)taste.inStock=stock.checked}
const grapeAliases={'Carmenère':['Карменер','Карменьер','Карменерь','Карменньер','Carmenere'],'Chardonnay':['Шардоне'],'Cabernet Sauvignon':['Каберне Совиньон'],'Cabernet Franc':['Каберне Фран'],'Sauvignon Blanc':['Совиньон Блан'],'Riesling':['Рислинг','Рислинг Рейнский'],'Merlot':['Мерло'],'Pinot Noir':['Пино Нуар'],'Pinot Grigio':['Пино Гриджо'],'Pinot Gris':['Пино Гри'],'Sangiovese':['Санджовезе'],'Tempranillo':['Темпранильо'],'Malbec':['Мальбек'],'Syrah':['Сира'],'Shiraz':['Шираз'],'Saperavi':['Саперави'],'Muscat':['Мускат'],'Nebbiolo':['Неббиоло'],'Gewürztraminer':['Гевюрцтраминер'],'Grenache':['Гренаш'],'Garnacha':['Гарнача'],'Zinfandel':['Зинфандель'],'Primitivo':['Примитиво'],'Viognier':['Вионье'],'Chenin Blanc':['Шенен Блан'],'Grüner Veltliner':['Грюнер Вельтлинер'],'Glera':['Глера'],'Verdejo':['Вердехо'],'Albariño':['Альбариньо']};
const countryAliases={'Russia':['Россия','RU'],'France':['Франция','FR'],'Italy':['Италия','IT'],'Spain':['Испания','ES'],'Portugal':['Португалия','PT'],'Georgia':['Грузия','GE'],'Germany':['Германия','DE'],'Chile':['Чили','CL'],'Argentina':['Аргентина','AR'],'United States':['США','US','Америка'],'Australia':['Австралия','AU'],'New Zealand':['Новая Зеландия','NZ'],'South Africa':['ЮАР','ZA'],'Austria':['Австрия','AT'],'Hungary':['Венгрия','HU'],'Greece':['Греция','GR'],'Moldova':['Молдова','MD'],'Armenia':['Армения','AM'],'Brazil':['Бразилия','BR'],'Canada':['Канада','CA']};
function suggestNorm(v){return String(v??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/ё/g,'е').replace(/[^\p{L}\p{N}]+/gu,' ').trim()}
function roman(v){let m={'а':'a','б':'b','в':'v','г':'g','д':'d','е':'e','ж':'zh','з':'z','и':'i','й':'i','к':'k','л':'l','м':'m','н':'n','о':'o','п':'p','р':'r','с':'s','т':'t','у':'u','ф':'f','х':'h','ц':'ts','ч':'ch','ш':'sh','щ':'sch','ъ':'','ы':'y','ь':'','э':'e','ю':'yu','я':'ya'};return suggestNorm(v).replace(/[а-я]/g,x=>m[x]??x).replace(/c(?=[aoukr])/g,'k').replace(/qu/g,'k').replace(/ph/g,'f').replace(/w/g,'v').replace(/y/g,'i')}
function dist(a,b){let r=Array.from({length:b.length+1},(_,i)=>i);for(let i=1;i<=a.length;i++){let p=r[0];r[0]=i;for(let j=1;j<=b.length;j++){let q=r[j];r[j]=Math.min(r[j]+1,r[j-1]+1,p+(a[i-1]===b[j-1]?0:1));p=q}}return r[b.length]}
let suggestCache={};function suggestItems(field,query){let q=suggestNorm(query),rq=roman(query);if(!q)return [];let aliases=field==='grape'?grapeAliases:field==='country'?countryAliases:{};if(!suggestCache[field]){let seen=new Set(),a=[];for(let [name,n] of (TASTE_INDEX[field]||[])){if(field==='country'&&Object.values(aliases).some(v=>v.slice(1).includes(name)))continue;let key=Object.keys(aliases).find(k=>suggestNorm(k)===suggestNorm(name)),vals=key?aliases[key]:[],id=suggestNorm(name);if(seen.has(id))continue;seen.add(id);a.push({name,n,ru:vals.find(x=>/[а-я]/i.test(x))||'',keys:[name,...vals].map(suggestNorm),roman:[name,...vals].map(roman)})}suggestCache[field]=a}let found=[];for(let x of suggestCache[field]){let rank=99;if(x.keys.some(k=>k===q))rank=0;else if(x.keys.some(k=>k.startsWith(q)))rank=1;else if(x.roman.some(k=>k.startsWith(rq)))rank=2;else if(x.keys.some(k=>k.includes(q))||x.roman.some(k=>k.includes(rq)))rank=3;else if(field==='grape'&&q.length>=4&&x.roman.some(k=>Math.abs(k.length-rq.length)<=2&&dist(k,rq)<= (q.length>=7?2:1)))rank=4;if(rank<99)found.push({...x,rank})}return found.sort((a,b)=>a.rank-b.rank||b.n-a.n||a.name.localeCompare(b.name)).slice(0,8)}
function suggestionInput(field,placeholder){return '<input id="taste-'+field+'" autocomplete="off" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="suggest-'+field+'" value="'+e(taste[field])+'" placeholder="'+e(placeholder)+'"><div id="suggest-'+field+'" class="taste-suggest" role="listbox" hidden></div>'}
function hideTasteSuggestions(){document.querySelectorAll('.taste-suggest').forEach(el=>{el.hidden=true;let k=el.id.slice(8);$('#taste-'+k)?.setAttribute('aria-expanded','false')})}
const productSearchFields={catq:'lenta',searchq:'',scanQuery:''};let productSuggestTimer=0,productSuggestRun=0;
function hideProductSuggestions(){clearTimeout(productSuggestTimer);productSuggestRun++;for(let k of Object.keys(productSearchFields)){let el=$('#product-suggest-'+k),input=$('#'+k);if(el){el.hidden=true;el.innerHTML=''}if(input)input.setAttribute('aria-expanded','false')}}
function scheduleProductSuggestions(id){let input=$('#'+id),el=$('#product-suggest-'+id);if(!input||!el)return;let q=input.value.trim();hideProductSuggestions();if(!q||q.length>150)return;const run=++productSuggestRun;productSuggestTimer=setTimeout(async()=>{try{let found=await call('suggestProducts',productSearchFields[id],String(prefs.store),q);if(run!==productSuggestRun||!document.body.contains(input)||input.value.trim()!==q)return;el.hidden=!found.length;input.setAttribute('aria-expanded',String(!!found.length));el.innerHTML=found.map(x=>'<button type="button" class="city-option" role="option" data-act="product-suggestion" data-field="'+id+'" data-v="'+e(x.name)+'"><span>'+e(x.name)+'</span><small>'+e([x.brand,sourceNames[x.source]].filter(Boolean).join(' · '))+'</small></button>').join('');if(imeOpen)requestAnimationFrame(keepInputVisible)}catch(ex){if(run===productSuggestRun){el.hidden=true;input.setAttribute('aria-expanded','false')}}},130)}
async function chooseProductSuggestion(id,value){let input=$('#'+id);if(!input)return;input.value=value;hideProductSuggestions();input.blur();if(id==='catq'){catalogQuery=value;await fillCatalog()}else if(id==='searchq')await fillSearch();else if(id==='scanQuery')await scanLookup(false)}
function showTasteSuggestions(field){let input=$('#taste-'+field),el=$('#suggest-'+field);if(!input||!el)return;hideTasteSuggestions();let items=suggestItems(field,input.value);el.hidden=!items.length;input.setAttribute('aria-expanded',String(!!items.length));el.innerHTML=items.map(x=>'<button type="button" role="option" data-act="taste-suggestion" data-field="'+field+'" data-v="'+e(x.name)+'"><span>'+e(x.ru||x.name)+'</span>'+(x.ru?'<small>'+e(x.name)+'</small>':'')+'</button>').join('')}
function canonicalTaste(field,value){let q=suggestNorm(value),items=suggestItems(field,value);let match=items.find(x=>x.keys.includes(q));if(match)return match.name;if(field==='grape'&&items.length&&items[0].rank===4&&(items.length===1||items[1].rank>4))return items[0].name;return value}
function nearestNotes(x,f){let a=[],check=(label,actual,expected)=>{if(!expected)return;if(!actual)a.push(label+': нет данных');else if(actual!==expected)a.push(label+': '+actual+' вместо '+expected)};let bodies=['','Очень лёгкое','Лёгкое','Среднее','Плотное','Очень плотное'],bEn=['','Very light-bodied','Light-bodied','Medium-bodied','Full-bodied','Very full-bodied'],acids=['','Низкая','Средняя','Высокая'],aEn=['','Low','Medium','High'];check('Кислотность',acids[aEn.indexOf(x.acidity)]||'',acids[+f.acid]);check('Насыщенность',bodies[bEn.indexOf(x.body)]||'',bodies[+f.body]);check('Сладость',x.sweetness,f.sweetness);if(f.food&&!String(x.pairing||'').toLowerCase().includes(f.food.toLowerCase()))a.push('Сочетание с едой: '+(x.pairing?'не указано выбранное':'нет данных'));if(f.blend&&!String(x.elaborate||'').startsWith(f.blend))a.push('Состав: '+(x.elaborate||'нет данных'));return a.join(' · ')}
function renderTaste(){
 let html=headline('По вкусу','Выбирай только важные характеристики. Неуказанные поля не ограничивают поиск.');
 html+='<div class="marque">00 / Бюджет</div><div class="form-grid"><div><label for="taste-minPrice">Цена от, ₽</label><input id="taste-minPrice" inputmode="decimal" value="'+e(taste.minPrice)+'" placeholder="Без ограничения"></div><div><label for="taste-maxPrice">Цена до, ₽</label><input id="taste-maxPrice" inputmode="decimal" value="'+e(taste.maxPrice)+'" placeholder="Без ограничения"></div></div><label class="taste-check"><input id="taste-inStock" type="checkbox" '+(taste.inStock?'checked':'')+'><span>Только в наличии</span></label><p class="smalltext">Цены и наличие — из каталога выбранного магазина.</p><p class="smalltext">'+e(prefs.address)+'</p>';
 html+='<div class="marque">01 / Характеристики</div><div class="filters">'+['','Red','White','Rosé','Sparkling','Dessert'].map((v,i)=>btn(['Все','Красное','Белое','Розовое','Игристое','Десертное'][i],'taste-kind',v,'small '+(taste.kind===v?'active':''))).join('')+'</div>';
 html+='<label>Сладость</label><select id="taste-sweetness">'+optList([['','Любая'],['Сухое','Сухое'],['Полусухое','Полусухое'],['Полусладкое','Полусладкое'],['Сладкое','Сладкое'],['Брют','Брют'],['Экстра брют','Экстра брют']],taste.sweetness)+'</select>';
 html+='<label>Насыщенность</label><select id="taste-body">'+optList([['0','Любая'],['1','Очень лёгкое'],['2','Лёгкое'],['3','Среднее'],['4','Плотное'],['5','Очень плотное']],taste.body)+'</select>';
 html+='<label>Кислотность</label><select id="taste-acid">'+optList([['0','Любая'],['1','Низкая'],['2','Средняя'],['3','Высокая']],taste.acid)+'</select>';
 html+='<label>Сорт винограда</label>'+suggestionInput('grape','Рислинг / Riesling');
 html+='<div class="marque">02 / Происхождение</div><div class="form-grid"><div><label>Страна</label>'+suggestionInput('country','Например, Россия')+'</div><div><label>Регион</label>'+suggestionInput('region','Регион')+'</div><div><label>Производитель</label>'+suggestionInput('maker','Винодельня')+'</div><div><label>Год урожая</label><input inputmode="numeric" id="taste-year" value="'+e(taste.year)+'" placeholder="Любой год"></div></div>';
 html+='<details id="taste-advanced" class="quiet-details" '+(tasteAdvancedOpen?'open':'')+'><summary>03 / Дополнительно</summary><div class="form-grid"><div><label>Крепость, до %</label><input inputmode="decimal" id="taste-abv" value="'+e(taste.abv)+'" placeholder="Любая"></div><div><label>Состав</label><select id="taste-blend">'+optList([['','Любой'],['Varietal','Моносорт'],['Assemblage','Купаж']],taste.blend)+'</select></div></div>';
 html+='<label>Сочетание с едой</label><select id="taste-food">'+optList([['','Любое'],['Beef','Говядина'],['Pork','Свинина'],['Poultry','Птица'],['Fish','Рыба'],['Shellfish','Морепродукты'],['Lamb','Баранина'],['Cheese','Сыр'],['Vegetarian','Овощи'],['Pasta','Паста'],['Dessert','Десерт']],taste.food)+'</select></details>';
 html+='<p class="smalltext">Насыщенность, кислотность, крепость и сочетания берём из X-Wines. Сладость — только когда она явно указана в названии у Роскачества или Ленты. Неизвестные характеристики не подставляем.</p><div class="row wrap">'+btn('Показать совпадения','taste-search','','primary')+btn('Сбросить','taste-reset','','small')+'</div><div class="rule"></div><div id="taste-results"></div>';
 show(html);renderTasteResults();if(tasteScroll>0)requestAnimationFrame(()=>{if(tab==='taste')window.scrollTo(0,tasteScroll)})
}
function renderTasteResults(){if(tab!=='taste')return;let el=$('#taste-results'),state=tasteResultState;if(!el)return;if(!state){el.innerHTML='';return}if(state.shop!==String(prefs.store)){el.innerHTML='<div class="notice">Магазин изменился. Выполни подбор заново для актуальных цен.</div>';return}if(state.mode==='loading'){el.innerHTML='<p class="smalltext">'+e(state.changed||'')+'Сверяю справочники…</p>';return}if(state.mode==='error'){el.innerHTML='<div class="notice error">'+e(state.message)+'</div>';return}if(state.mode==='empty'){el.innerHTML='<div class="notice">Точных совпадений нет. Близкие варианты с сохранением основных условий не найдены.</div>';return}let market=state.items.filter(x=>x.source==='lenta'&&String(x.shop)===state.shop&&!!money(x.price)),marketKeys=new Set(market.map(x=>x.source+'|'+x.id)),refs=state.items.filter(x=>!marketKeys.has(x.source+'|'+x.id));records=[...market,...refs];let html=(state.changed?'<p class="smalltext">'+e(state.changed)+'</p>':'')+(state.mode==='closest'?'<div class="notice">Точных совпадений нет. Ниже ближайшие варианты. Отличия отмечены у каждого вина; бюджет и наличие не менялись.</div>':'');html+='<p class="smalltext">'+(state.items.length>=150?'Первые 150 совпадений':state.items.length+' совпадений')+'</p>';if(market.length)html+='<div class="taste-results-title">Вина из каталога Ленты <span>'+market.length+'</span></div>'+listHTML(market,'record',0,true);else html+='<p class="smalltext">В выбранной Ленте нет совпадений с подтверждённой ценой.</p>';if(refs.length)html+='<button type="button" class="refs-toggle" data-act="taste-refs-toggle" aria-expanded="'+tasteRefsOpen+'" aria-controls="taste-reference-list"><span>Вина не из каталога Ленты, без цены</span><strong>'+refs.length+'</strong><span class="refs-chevron">'+(tasteRefsOpen?'⌃':'⌄')+'</span></button><div id="taste-reference-list" '+(tasteRefsOpen?'':'hidden')+'>'+(tasteRefsOpen?listHTML(refs,'record',market.length,true):'')+'</div>';el.innerHTML=html}
async function tasteSearch(){readTaste();hideTasteSuggestions();const req=++tasteRequest;const options=Object.assign({},taste,{shop:String(prefs.store)});for(let k of ['grape','country','region','maker'])if(options[k])options[k]=canonicalTaste(k,options[k]);let changed=options.grape!==taste.grape?'Ищу сорт '+options.grape+'. ':'';tasteResultState={mode:'loading',changed,shop:options.shop};renderTasteResults();$('#taste-results')?.scrollIntoView({behavior:prefs.reduced?'auto':'smooth',block:'start'});try{let a=await call('tasteAdvanced',JSON.stringify(options));if(req!==tasteRequest)return;if(a.length){tasteResultState={mode:'exact',items:a,changed,shop:options.shop};renderTasteResults();return}let soft=options.acid||options.body||options.sweetness||options.food||options.blend;if(soft){let b=await call('tasteAdvanced',JSON.stringify({...options,closest:true}));if(req!==tasteRequest)return;b=b.map(x=>({...x,approxNotes:nearestNotes(x,options)})).filter(x=>x.approxNotes);if(b.length){tasteResultState={mode:'closest',items:b,changed,shop:options.shop};renderTasteResults();return}}tasteResultState={mode:'empty',shop:options.shop};renderTasteResults()}catch(ex){if(req===tasteRequest){tasteResultState={mode:'error',message:ex.message,shop:options.shop};renderTasteResults()}}}

let scanConflicts=[];
function codeChoiceHTML(codes=scanConflicts,action='choose-code'){if(!codes.length)return '';return '<div class="notice code-choices"><strong>'+e(guideCopy('choose'))+'</strong><p>'+e(guideCopy('verify'))+'</p>'+codes.map((c,i)=>'<button class="code-choice" data-act="'+e(action)+'" data-v="'+i+'"><strong>'+e(c.barcode)+'</strong><small>'+e(c.codeType||'')+'</small><small>'+e(c.label||guideCopy('checking'))+'</small></button>').join('')+'</div>'}

async function verifyCodes(codes,run){for(const c of codes){let label=await codeCatalogueLabel(c);if(run!==scanRun)return;c.label=label;if(tab==='scan'&&$('#scan-conflicts'))$('#scan-conflicts').innerHTML=codeChoiceHTML()}}

function captureCopy(n){
 const words={
 ru:['Это та же бутылка?','Оставить снимки и текст','Новая бутылка','Обрезать','Оригинал','Нет фото','Не удалось открыть снимок. Выбери оригинал или пересними.','Обновить не удалось. Попробуй ещё раз.','Использовать выбранную сторону','Начать заново'],
 en:['Same bottle?','Keep photos and text','New bottle','Crop','Original','No photo','Cannot open image. Choose the original or retake.','Update failed. Try again.','Keep selected side','Start over'],
 fr:['Même bouteille ?','Garder photos et texte','Nouvelle bouteille','Recadrer','Original','Sans photo','Image indisponible. Choisissez l’original ou reprenez la photo.','Échec. Réessayez.','Garder ce côté','Recommencer'],
 es:['¿La misma botella?','Conservar fotos y texto','Nueva botella','Recortar','Original','Sin foto','No se puede abrir. Elige el original o repite la foto.','Error al actualizar. Reintenta.','Mantener este lado','Reiniciar'],
 it:['Stessa bottiglia?','Conserva foto e testo','Nuova bottiglia','Ritaglia','Originale','Nessuna foto','Immagine non disponibile. Scegli l’originale o riprova.','Aggiornamento fallito. Riprova.','Mantieni questo lato','Ricomincia']};
 return (words[prefs.lang]||words.en)[n]
}
function logLabel(side,event,x){b.labelState(side,event,x.photoRole==='front'&&!!x.photo,!!x.backPhoto||x.photoRole==='back'&&!!x.photo)}
function codeKey(value){let v=b.normalizeCode(String(value||''));return v?v.padStart(14,'0'):''}
function scanSides(d){
 let out={};
 for(let side of ['front','back']){
   let active=d.photoRole===side||(!d.photoRole&&side==='front');
   let photo=d[side+'Photo']||(active?d.photo:'');
   if(photo)out[side]={photo,paper:d[side+'Paper']||'',original:d[side+'Original']||(active&&d.original)||photo,text:d[side+'Text']??(active?(d.ocrText??d.text):'')};
 }
 return out
}
function decideDraft(code,proceed,force=false){
 let before=scanData,prior=codeKey(before.photoCode??before.barcode);
 if(!force&&(!before.photo&&!before.backPhoto&&!before.frontPhoto||prior&&prior===codeKey(code)))return proceed();
 sheet('<h2>'+captureCopy(0)+'</h2>'+sideReview(before,true)+'<div class="row wrap">'+btn(captureCopy(1),'draft-same','','primary')+btn(captureCopy(2),'draft-new')+btn(guideCopy('cancel'),'close-sheet','','quiet')+'</div>');
 const run=scanRun;
 for(let choice of ['same','new'])$('#overlay [data-act=draft-'+choice+']').onclick=()=>{
    if(tab!=='scan'||scanData!==before||run!==scanRun)return;
    closeSheet(true);
    if(choice==='new'){scanData={};scanSnapshot=visualSnapshot=null;scanConflicts=[];renderScan()}
    else before.photoCode=code||'';
    Promise.resolve(proceed()).catch(ex=>toast(ex.message))
 }
}
async function commitScanCode(c){
 return decideDraft(c.barcode,async()=>{
    scanConflicts=[];scanSnapshot=visualSnapshot=null;
    scanData={...scanData,barcode:c.barcode||'',codeType:c.codeType||'',photoCode:c.barcode||''};
    renderScan();if(scanData.barcode)await scanLookup(true)
 })
}
async function scanLive(){
 const run=++scanRun;
 try{
    const r=await tracked('scanBarcode','scan',prefs.lang||'ru');
    if(run!==scanRun||tab!=='scan')return;
    if(r.fallback)return scannerFallback(r.fallback,false);
    const codes=normalizedScannedCodes(r);
    if(codes.length>1){scanConflicts=codes;renderScan();await verifyCodes(codes,run);return}
    await commitScanCode(codes[0]||r)
 }catch(ex){if(ex.message!=='Отменено')toast(ex.message)}
}
async function chooseScannedCode(i){const c=scanConflicts[i];if(c)await commitScanCode(c)}
function exciseNotice(){const msg={"ru":"\u0424\u0435\u0434\u0435\u0440\u0430\u043b\u044c\u043d\u0430\u044f \u043c\u0430\u0440\u043a\u0430 \u0415\u0413\u0410\u0418\u0421 \u043d\u0435 \u044f\u0432\u043b\u044f\u0435\u0442\u0441\u044f \u0442\u043e\u0432\u0430\u0440\u043d\u044b\u043c \u0448\u0442\u0440\u0438\u0445\u043a\u043e\u0434\u043e\u043c. \u041f\u0440\u043e\u0432\u0435\u0440\u044c\u0442\u0435 \u0435\u0451 \u0432 \u043e\u0444\u0438\u0446\u0438\u0430\u043b\u044c\u043d\u043e\u043c \u043f\u0440\u0438\u043b\u043e\u0436\u0435\u043d\u0438\u0438 \u0410\u0422\u041a \u0438\u043b\u0438 \u0441\u0444\u043e\u0442\u043e\u0433\u0440\u0430\u0444\u0438\u0440\u0443\u0439\u0442\u0435 \u043a\u043e\u043d\u0442\u0440\u044d\u0442\u0438\u043a\u0435\u0442\u043a\u0443 \u0434\u043b\u044f \u043f\u043e\u0438\u0441\u043a\u0430 \u0432\u0438\u043d\u0430.","en":"An EGAIS excise stamp is not a product barcode. Verify it in the official ATK app or photograph the back label to search for the wine.","fr":"Le timbre fiscal EGAIS n\u2019est pas un code produit. V\u00e9rifiez-le dans ATK ou photographiez la contre-\u00e9tiquette.","es":"El sello fiscal EGAIS no es un c\u00f3digo de producto. Verif\u00edcalo en ATK o fotograf\u00eda la contraetiqueta.","it":"Il contrassegno fiscale EGAIS non \u00e8 un codice prodotto. Verificalo in ATK o fotografa la retroetichetta."}; const label={ru:"\u0424\u043e\u0442\u043e \u044d\u0442\u0438\u043a\u0435\u0442\u043a\u0438",en:"Label photo",fr:"Photo de l'etiquette",es:"Foto de etiqueta",it:"Foto etichetta"};return '<div class="notice">'+e(msg[prefs.lang]||msg.ru)+'<div class="row wrap">'+btn('ATK','atk-help','','small')+btn(label[prefs.lang]||label.en,'excise-photo','','small')+'</div></div>'}
function renderScan(){show(headline('Сканер','Штрихкод и название')+'<div class="marque">01 / Штрихкод</div><button class="primary" style="width:100%" data-act="scan-live">Сканировать штрихкод</button><div id="progress-scan">'+progressHTML('scan')+'</div><div id="scan-conflicts">'+codeChoiceHTML()+'</div>'+(prefs.labelPhoto?'<div class="marque">Фото этикетки (экспериментально)</div><div class="row wrap">'+btn('Фото этикетки','scan-camera','','small')+btn('Из фото','scan-gallery','','small')+'</div>':'')+(scanData.photo?sideReview(scanData,true)+btn(captureCopy(9),'scan-reset','','quiet small'):'')+'<div class="label-row"><label>Штрихкод</label><button class="help-button" data-act="barcode-help" aria-label="Где найти штрихкод?"><span>?</span></button></div><div class="row"><input id="barcode" inputmode="numeric" autocomplete="off" placeholder="EAN / UPC / GTIN" value="'+e(scanData.barcode||'')+'">'+btn('Сверить','scan-code','','small')+'</div>'+'<div style="margin-top:8px">'+btn('Verified by GS1 ↗','gs1-check','','small')+'</div>'+(scanData.codeType==='EGAIS_FSM'&&!scanData.barcode?exciseNotice():'')+(scanData.codeType&&scanData.codeType!=='EGAIS_FSM'&&!scanData.barcode?'<div class="notice" id="scan-code-notice">Код прочитан, но GTIN товара не найден. Используй название с этикетки.</div>':'')+'<label>'+e(prefs.labelPhoto?'Название или текст этикетки':'Название вина')+'</label><textarea id="scanQuery" autocomplete="off" aria-autocomplete="list" aria-expanded="false" aria-controls="product-suggest-scanQuery" placeholder="Например, название винодельни">'+e(scanData.text||'')+'</textarea><div id="product-suggest-scanQuery" class="taste-suggest product-suggest" role="listbox" hidden></div><div class="row">'+btn('Найти в базах','scan-search','','primary')+btn('Вручную','scan-manual')+'</div><div id="scan-results"></div><p class="smalltext">Фото и распознавание остаются на устройстве. При запросе Open Food Facts отправляется только штрихкод.</p>');if(!scanSnapshot&&visualSnapshot)renderVisualCandidates();if(scanSnapshot){showCompletedScan(scanSnapshot);if(scanSnapshot.autofill){const draft=scanSnapshot.autofill;scanSnapshot.autofill=null;requestAnimationFrame(()=>{if(tab==='scan'&&scanData.barcode===draft.barcode)makeForm(draft)})}}}
const visualWords={
 ru:{cancel:'Отменить',indexBusy:'WineSensed: сервер подготавливает индекс. Повторите поиск позже.',missingDb:'Справочник не загружен.',busy:'Локальное сравнение этикетки…',title:'Возможные совпадения по фото',note:'Проверьте название, этикетку и год. Выбор не добавляет бутылку автоматически.',partial:'Сравнение выполнено по доступным изображениям. Для уточнения можно отсканировать код.',none:'Не удалось подтвердить совпадение среди доступных фотографий. Попробуйте код или название.',unavailable:'Сравнение фото недоступно. Поиск по названию и коду продолжает работать.',conflict:'Год отличается от каталога. Цена, рейтинг и связь с товаром не перенесены.'},
 en:{cancel:'Cancel',indexBusy:'WineSensed: index is loading. Try again later.',missingDb:'Catalogue is not loaded.',busy:'Comparing label locally…',title:'Possible photo matches',note:'Check the name, label and vintage. Choosing does not save a bottle automatically.',partial:'Compared available reference images. Scan a code to verify.',none:'No confirmed match among available photos. Try a code or name.',unavailable:'Image matching is unavailable. Name and code search still work.',conflict:'Vintage differs from the catalogue. Price, rating and catalogue link were not copied.'},
 fr:{cancel:'Annuler',indexBusy:'WineSensed : index en cours de chargement. Réessayez plus tard.',missingDb:'Catalogue non chargé.',busy:'Comparaison locale de l’étiquette…',title:'Correspondances possibles par photo',note:'Vérifiez le nom, l’étiquette et le millésime. Aucun enregistrement automatique.',partial:'Images disponibles comparées. Scannez un code pour vérifier.',none:'Aucune correspondance confirmée parmi les photos disponibles. Essayez un code ou un nom.',unavailable:'Comparaison photo indisponible. Recherche par nom ou code disponible.',conflict:'Millésime différent. Prix, note et lien catalogue non copiés.'},
 es:{cancel:'Cancelar',indexBusy:'WineSensed: índice en preparación. Inténtalo más tarde.',missingDb:'Catálogo no cargado.',busy:'Comparando la etiqueta localmente…',title:'Posibles coincidencias por foto',note:'Comprueba nombre, etiqueta y añada. No se guarda automáticamente.',partial:'Se compararon las imágenes disponibles. Escanea un código para verificar.',none:'Sin coincidencia confirmada entre fotos disponibles. Prueba un código o nombre.',unavailable:'Comparación no disponible. Busca por nombre o código.',conflict:'Añada distinta. No se copiaron precio, nota ni enlace de catálogo.'},
 it:{cancel:'Annulla',indexBusy:'WineSensed: indice in preparazione. Riprova più tardi.',missingDb:'Catalogo non caricato.',busy:'Confronto locale dell’etichetta…',title:'Possibili corrispondenze per foto',note:'Controlla nome, etichetta e annata. Nessun salvataggio automatico.',partial:'Confrontate le immagini disponibili. Scansiona un codice per verificare.',none:'Nessuna corrispondenza confermata nelle foto disponibili. Prova codice o nome.',unavailable:'Confronto foto non disponibile. Ricerca per nome o codice attiva.',conflict:'Annata diversa. Prezzo, valutazione e collegamento non copiati.'}
};
let visualSnapshot=null;
function visualText(k){return (visualWords[prefs.lang]||visualWords.en)[k]}
function renderVisualCandidates(){let el=$('#scan-results'),v=visualSnapshot;if(tab!=='scan'||!el||!v)return;
 if(v.busy){el.innerHTML='<div class="notice"><div class="progress indeterminate"><span></span></div><p>'+e(visualText('busy'))+'</p>'+btn(visualText('cancel'),'visual-cancel','','quiet small')+'</div>';return}
 let candidates=v.items||[];let coverage=v.indexed!=null?' <span class="smalltext">('+Number(v.indexed)+' / '+Number(v.considered||0)+')</span>':'';el.innerHTML='<div class="rule"></div><h3>'+e(visualText('title'))+'</h3><div class="notice">'+e(visualText(v.unavailable?'unavailable':candidates.length?(v.partial?'partial':'note'):'none'))+coverage+'</div>'+
 (candidates.length?'<p class="smalltext">'+e(visualText('note'))+'</p>'+listHTML(candidates,'visual-record'):'');
}
function visualYear(text){let years=[...new Set((String(text||'').match(/(?:vintage|mill[eé]sime|annata|a[ñn]ada|harvest year|год урожая винограда|год урожая|урожай винограда|урожай)\s*[:\-]?\s*(?:19|20)\d{2}/giu)||[]).map(x=>x.match(/(?:19|20)\d{2}/)?.[0]).filter(x=>x&&+x<=new Date().getFullYear()))];return years.length===1?years[0]:''}

const conflictFields=['name','year','volume','abv','barcode','brand'];
const conflictCopy={
 ru:{title:'Проверьте данные',question:'Вы точно ввели всё правильно?',manual:'Вы ввели',found:'Найдено',keep:'Да, оставить моё',review:'Нет, проверить',fields:['Название','Год','Объём','Крепость','Штрихкод','Производитель']},
 en:{title:'Check the details',question:'Are the entered details correct?',manual:'You entered',found:'Found',keep:'Yes, keep mine',review:'No, check',fields:['Name','Vintage','Volume','ABV','Barcode','Producer']},
 fr:{title:'Vérifiez les données',question:'Les données saisies sont-elles correctes ?',manual:'Vous avez saisi',found:'Trouvé',keep:'Oui, conserver',review:'Non, vérifier',fields:['Nom','Millésime','Volume','Alcool','Code-barres','Producteur']},
 es:{title:'Comprueba los datos',question:'¿Son correctos los datos introducidos?',manual:'Has introducido',found:'Encontrado',keep:'Sí, conservar',review:'No, comprobar',fields:['Nombre','Añada','Volumen','Alcohol','Código','Productor']},
 it:{title:'Controlla i dati',question:'I dati inseriti sono corretti?',manual:'Hai inserito',found:'Trovato',keep:'Sì, mantieni',review:'No, controlla',fields:['Nome','Annata','Volume','Alcol','Codice','Produttore']}
};
let pendingManualConflict=null;
function conflictText(k){return (conflictCopy[prefs.lang]||conflictCopy.en)[k]}
function conflictNorm(k,v){
 let a=String(v??'').trim();if(!a)return '';
 if(k==='volume'){let m=a.toLowerCase().replace(',','.').match(/(\d+(?:\.\d+)?)\s*(ml|cl|l|мл|сл|л)(?:\s|$)/i);return m?String(Math.round(Number(m[1])*(/^(l|л)$/i.test(m[2])?1000:/^(cl|сл)$/i.test(m[2])?10:1))):''}
 if(k==='abv'){let z=parseFloat(a.replace(',','.'));return Number.isFinite(z)?String(Math.round(z*10)/10):''}
 if(k==='barcode'){let z=String(b.normalizeCode(a)||'');return z?z.padStart(14,'0'):''}
 if(k==='year')return uniqueCatalogYear(a);
 if(k==='name'){let core=wineCore(a);return core.length>=2?core.sort().join(' '):compactName(a)}
 return compactName(a);
}
function recordEvidence(f,k,value,source){
 if(!conflictFields.includes(k)||!conflictNorm(k,value)||!source||source==='manual')return;
 let all={...(f.fieldEvidence||{})},arr=Array.isArray(all[k])?all[k].slice():[];
 if(!arr.some(x=>x.source===source&&conflictNorm(k,x.value)===conflictNorm(k,value)))arr.push({value:String(value),source:String(source)});
 all[k]=arr.slice(-3);f.fieldEvidence=all;
}
function substantialConflict(k,a,b){if(!a||!b||a===b)return false;if((k==='name'||k==='brand')&&(a.includes(b)||b.includes(a)))return false;return true}
function manualConflicts(f){
 let out=[],accepted=new Set(f.confirmedConflicts||[]);
 for(let k of conflictFields){
  if(f.fieldSources?.[k]!=='manual')continue;let current=conflictNorm(k,f[k]);if(!current)continue;
  for(let found of f.fieldEvidence?.[k]||[]){let value=conflictNorm(k,found.value);if(!substantialConflict(k,current,value))continue;
    const key=[k,current,value,found.source].join('|');if(!accepted.has(key))out.push({field:k,entered:String(f[k]),found:found.value,source:found.source,key});
  }
 }return out;
}
function showManualConflicts(f,items){
 pendingManualConflict={form:f,items};sheet('<div class="sheet-grip"></div><h2>'+e(conflictText('title'))+'</h2><p>'+e(conflictText('question'))+'</p>'+
 items.map(x=>'<div class="db"><strong>'+e(conflictText('fields')[conflictFields.indexOf(x.field)])+'</strong><p class="smalltext">'+e(conflictText('manual'))+': <strong>'+e(x.entered)+'</strong><br>'+e(conflictText('found'))+' ('+e(x.source==='label'?yearText('label'):sourceNames[x.source]||x.source)+'): '+e(x.found)+'</p></div>').join('')+
 '<div class="row wrap">'+btn(conflictText('keep'),'manual-conflict-keep','','primary')+btn(conflictText('review'),'manual-conflict-review','','small')+'</div>');
}
async function confirmManualConflict(keep){
 let c=pendingManualConflict;pendingManualConflict=null;closeSheet(true);
 if(!c||tab!=='form'||pendingForm!==c.form)return;
 if(!keep){let target=$('#f-'+c.items[0]?.field);if(target){const group=target.closest('details');if(group)group.open=true;target.scrollIntoView({block:'center',behavior:prefs.reduced?'auto':'smooth'});target.focus()}return;}
 readForm();let current=new Set(manualConflicts(c.form).map(x=>x.key));
 c.form.confirmedConflicts=[...new Set([...(c.form.confirmedConflicts||[]),...c.items.filter(x=>current.has(x.key)).map(x=>x.key)])].slice(-30);
 await saveBottle();
}

function catalogYears(raw){return [...new Set(String(raw||'').match(/\b(?:19|20)\d{2}\b/g)||[])].filter(x=>+x<=new Date().getFullYear())}
function uniqueCatalogYear(raw){let years=catalogYears(raw);return years.length===1&&String(raw||'').trim()===years[0]?years[0]:''}
// Keep capture evidence separate from the editable search query. The explicit EGAIS
// fallback photographs the reverse label, never the main bottle artwork.
function applyScanLabel(target,scan){
 const sides=scanSides(scan);
 if(sides.front){
   if(target.source==='lenta'&&target.photo&&!target.catalogPhoto)target.catalogPhoto=target.photo;
   Object.assign(target,{photo:sides.front.photo,photoRole:'front',frontText:sides.front.text,frontOriginal:sides.front.original,frontPaper:sides.front.paper});
 }
 if(sides.back){
   Object.assign(target,{backPhoto:sides.back.photo,backOriginal:sides.back.original,backText:sides.back.text,backRole:'back'});
   if(target.photo&&!target.photoRole)target.photoRole='catalog';
 }
 return target;
}
function manualScanName(raw,scan){let text=String(raw||'').trim();return scan?.photo&&typeof scan.ocrText==='string'&&text===scan.ocrText.trim()?titleFromOCR(text)||text.slice(0,130):text.replace(/\s+/g,' ')}
function visualDraft(row,scan){let f={...row},labelYear=/^(?:19|20)\d{2}$/.test(String(scan.labelYear||''))?String(scan.labelYear):visualYear(scan.ocrText??scan.text),catalogYear=uniqueCatalogYear(row.year);f._visualReference={...row};for(let k of conflictFields)recordEvidence(f,k,row[k],row.source);if(row.source==='lenta'&&row.photo)f.catalogPhoto=row.photo;
 f.photoRole=row.photo?'catalog':f.photoRole;applyScanLabel(f,scan);
 // Visual match is a product suggestion only. A year is not inferred from a packshot.
 if(catalogYear&&catalogYear!==labelYear){let suffix=new RegExp('\s*'+catalogYear+'\s*$');f.name=String(f.name||'').replace(suffix,'').trim();delete f.rating;delete f.ratingYear}
 delete f.barcode;f.visualYearUnconfirmed=!labelYear;f.year=labelYear||'';if(labelYear)f.fieldSources={...(f.fieldSources||{}),year:'label'};else if(f.fieldSources)delete f.fieldSources.year;
 const conflict=!!(labelYear&&catalogYear&&labelYear!==catalogYear);
 if(catalogYear&&catalogYear!==labelYear){for(const k of ['id','source','linked','catalogPhoto','price','regular','stock','shop','seen','purchasePrice','link','barcode','rating','ratingYear'])delete f[k]}
 return {draft:f,conflict};
}
async function localLabelCandidates(text,run,photo){
 const shop=String(prefs.store||'');visualSnapshot={busy:true,items:[]};if(tab==='scan')renderVisualCandidates();
 const stop=/^(champagne|wine|vino|vin|sparkling|france|italia|italy|product|produit|bottle|contains|imported|importateur|alcohol|brut|sec|dry|rose|white|red|volume|label)$/i;
 const probes=[];
 for(const line of String(text||'').split(/\r?\n/)){
   let words=(line.match(/[\p{L}]{4,}/gu)||[]).filter(w=>!stop.test(w));
   for(let j=0;j<words.length;j++){if(j+1<words.length)probes.push(words[j]+' '+words[j+1]);probes.push(words[j])}
 }
 const rows=[],seen=new Set(),add=x=>{if(!x||!x.id||!x.source||x.source==='lenta'&&shop&&String(x.shop)!==shop)return;let key=x.source+':'+x.id;if(!seen.has(key)){seen.add(key);rows.push(x)}};
 for(const q of [...new Set(probes)].slice(0,12)){
   if(run!==scanRun||shop!==String(prefs.store||''))return;
   try{const a=await call('search','lenta',q,30);if(a.length>0&&a.length<=12)for(const item of a)add(item)}catch(_){}
 }
 // Other installed indexes are considered by text only, not by sending the photograph externally.
 if(rows.length<5)for(const source of ['roskachestvo','openfoodfacts'])for(const q of [...new Set(probes)].slice(0,3)){
   if(run!==scanRun||shop!==String(prefs.store||''))return;
   try{const a=await call('search',source,q,20);if(a.length>0&&a.length<=8)for(const item of a)add(item)}catch(_){}
 }
 const textRows=rows.slice(0,20);
 let unavailable=false,partial=true,ranked=[],indexed=null,considered=0;
 try{
   if(photo&&typeof b.visualSearch==='function'){
     // Fresh image downloads are bounded to the OCR shortlist. The rest of the selected
     // catalogue can be compared only when that exact image is already indexed locally.
     let shortlist=textRows.filter(x=>x.photo).slice(0,8), candidates=[...shortlist], keys=new Set(candidates.map(x=>x.source+':'+x.id));
     try{const all=await call('search','lenta','',500);for(const x of all)if(candidates.length<500&&x.photo&&(!shop||String(x.shop)===shop)&&!keys.has(x.source+':'+x.id)){keys.add(x.source+':'+x.id);candidates.push(x)}}catch(_){}
     if(run!==scanRun||shop!==String(prefs.store||''))return;
     const js=candidates.map((x,i)=>({source:x.source,id:String(x.id),year:String(x.year||''),photo:x.photo,probe:i<shortlist.length}));
     considered=js.length;let result=await call('visualSearch',photo,JSON.stringify(js));
     unavailable=!result||!Array.isArray(result.items);indexed=Number(result?.indexed)||0;partial=true;
     if(!unavailable){
       let map=new Map(candidates.map(x=>[x.source+':'+x.id,x]));
       // No match is accepted autonomously, and vague visual hits do not become selected records.
       ranked=result.items.filter(x=>Number(x.score)>=.75).map(x=>map.get(x.source+':'+x.id)).filter(Boolean);
     }
   }else unavailable=true;
 }catch(_){unavailable=true}
 if(run!==scanRun||shop!==String(prefs.store||''))return;
 let shown=new Set(ranked.map(x=>x.source+':'+x.id));
 ranked.push(...textRows.filter(x=>!shown.has(x.source+':'+x.id)));
 visualSnapshot={items:ranked.slice(0,20),partial,unavailable,indexed,considered,busy:false};
 if(tab==='scan')renderVisualCandidates();
}
async function acceptScanPhoto(r,run,approved=false){
 if(!approved&&run===scanRun&&(scanData.photo||scanData.barcode)){
    let again=()=>acceptScanPhoto(r,run,true);
    return decideDraft(r.barcode,again,!scanData.photo&&!!scanData.barcode&&codeKey(scanData.barcode)!==codeKey(r.barcode))
 }
 if(run!==scanRun)return;
 let side=r.photoRole||'front',sides=scanSides(scanData);
 sides[side]={photo:r.photo,paper:r.paper||'',original:r.original||r.photo,text:String(r.text||'')};
 let barcode=r.barcode||scanData.barcode||'';
 scanData={...r,barcode,photoCode:barcode,ocrText:sides[side].text,photoRole:side};
 for(let [role,item] of Object.entries(sides)){
    scanData[role+'Paper']=item.paper;scanData[role+'Photo']=item.photo;scanData[role+'Original']=item.original;scanData[role+'Text']=item.text;
 }
 scanConflicts=[];logLabel(side,'captured',scanData);scanSnapshot=null;visualSnapshot=null;if(tab==='scan')renderScan();
 if(r.barcode&&!['OCR_GTIN','PHOTO_GTIN'].includes(r.codeType)&&/^\d{8,14}$/.test(r.barcode)){if(tab==='scan')await scanLookup(true);return}
 if(['OCR_GTIN','PHOTO_GTIN'].includes(r.codeType)){if(tab==='scan')toast('Проверьте код и выполните поиск.');return}
 if(r.photo||r.text)await localLabelCandidates(r.text,run,r.photo);
}
async function getLabel(side,key,cam,original=''){
 let pic=cam?await tracked('labelCapture',key,side,prefs.lang||'ru',original):{fallback:'gallery'};
 if(pic.fallback){
   const initial=await tracked('image',key,pic.fallback==='camera',false);
   if(!initial.photo)return initial;
   pic=await tracked('labelCapture',key,side,prefs.lang||'ru',initial.photo);
   if(pic.fallback)return initial;
 }
 return pic;
}
async function scanPhoto(cam,role='front'){
 const run=++scanRun;
 try{
   let pic=await getLabel(role,'scan',cam);
   if(run!==scanRun||!pic.photo)return;
   let info={};try{info=await tracked('scanLabel','scan',pic.photo)}catch(_){}
   if(run!==scanRun)return;
   if(labelRole(info.text,info.barcode)==='back')role='back';
   await acceptScanPhoto({...info,...pic,photoRole:role},run);
 }catch(ex){if(ex.message!=='Отменено')toast(ex.message)}
}
let scanRun=0,scanSnapshot=null,searchQuery='',searchResult=null,searchRun=0,catalogRun=0;
function showCompletedScan(result){if(!result||!$('#scan-results'))return;let steps=result.steps;if($('#scan-source-details'))scanDetailsOpen=$('#scan-source-details').open;$('#scan-results').innerHTML=scanProgressShell(steps);for(let [source] of steps){let state=result.states[source];if(!state)continue;scanStage(source,state.text,state.n,state.error);if(state.message)$('#scan-'+source)?.insertAdjacentHTML('beforeend','<small class="smalltext">'+e(state.message)+'</small>')}$('#scan-summary').innerHTML=result.summary;$('#scan-found').innerHTML=result.items.length?listHTML(result.items):result.running?'':'<p>Совпадений нет. Можно добавить бутылку вручную.</p>'}
function scanProgressShell(steps){return '<div class="rule"></div><h3>'+e(scanUi('heading'))+'</h3><div class="scan-overview" aria-live="polite"><div class="row between"><strong>'+e(scanUi('status'))+'</strong><span id="scan-total-count">0 / '+steps.length+'</span></div><div class="progress"><span id="scan-total-bar" style="width:0%"></span></div></div><details id="scan-source-details" class="quiet-details" '+(scanDetailsOpen?'open':'')+'><summary>'+e(scanUi('details'))+'</summary><div id="scan-steps">'+steps.map(x=>stRow(x[0],x[1])).join('')+'</div></details><div id="scan-summary" class="notice"></div><div id="scan-found"></div>'}
let scanDetailsOpen=false;
const scanUiWords={"ru":{"heading":"Поиск по базам","status":"Проверка источников","details":"Подробнее по источникам","checking":"Сверяю этикетку…"},"en":{"heading":"Catalogue lookup","status":"Checking sources","details":"Source details","checking":"Checking label…"},"fr":{"heading":"Recherche dans les bases","status":"Vérification des sources","details":"Détail des sources","checking":"Vérification de l'étiquette…"},"es":{"heading":"Búsqueda en catálogos","status":"Comprobando fuentes","details":"Detalles de las fuentes","checking":"Comprobando etiqueta…"},"it":{"heading":"Ricerca nei cataloghi","status":"Verifica delle fonti","details":"Dettagli delle fonti","checking":"Verifica etichetta…"}};
function scanUi(k){return (scanUiWords[prefs.lang]||scanUiWords.ru)[k]}
function scanTotal(){let current=scanSnapshot;if(!current)return;let n=Object.values(current.states||{}).filter(x=>x.n!==null).length, total=current.steps.length;let count=$('#scan-total-count'),bar=$('#scan-total-bar');if(count)count.textContent=n+' / '+total;if(bar)bar.style.width=(100*n/total)+'%'}
function stRow(key,title){return '<div class="db-scan" id="scan-'+key+'"><div class="row between"><strong>'+e(title)+'</strong><span class="smalltext" id="scan-status-'+key+'">Ожидает</span></div><div class="row"><div class="progress scanbar"><span id="scan-bar-'+key+'" style="width:0%"></span></div><small class="scanpct" id="scan-pct-'+key+'">—</small></div></div>'}
function scanStage(key,status,n,error=false){let el=$('#scan-status-'+key),bar=$('#scan-bar-'+key),pct=$('#scan-pct-'+key);scanTotal();if(!el||!bar||!pct)return;el.textContent=status;if(n===null){bar.parentElement.classList.add('indeterminate');pct.textContent='…'}else{bar.parentElement.classList.remove('indeterminate');bar.style.width=Math.max(0,n)+'%';pct.textContent=(error||n===-1)?'—':n+'%';if(error)el.classList.add('danger')}}
function titleFromOCR(t){return String(t||'').split(/\r?\n/).map(x=>x.trim()).filter(x=>x.length>=3&&!/^\d|^\s*(alc|vol|volume|крепость|объем|объём|ml|мл)|штрихкод|https?:|\d{2,}\s?%/i.test(x)).slice(0,2).join(' ').slice(0,130)}
// A GTIN is product evidence, not proof of a particular vintage or price.
function scanAutofill(records,gtin){
 const normCode=v=>{let c=String(v||'').trim();return /^\d{8,14}$/.test(c)?c.padStart(14,'0'):''};
 const norm=v=>String(v||'').normalize('NFKC').toLowerCase().replace(/[^\p{L}\p{N}]+/gu,' ').trim();
 const target=normCode(gtin);if(!target)return null;
 const rank={lenta:0,roskachestvo:1,openfoodfacts:2,xwines:3,lwin:4,winesensed:5};
 const exacts=records.filter(x=>normCode(x.barcode)===target&&String(x.name||'').trim()&&(x.source!=='lenta'||!prefs.store||String(x.shop)===String(prefs.store))).sort((a,b)=>(rank[a.source]??9)-(rank[b.source]??9));
 if(!exacts.length)return null;
 // Do not collapse different wines, years, or pack sizes on the same retail code.
 const generic=v=>/^(wine|vino|vin|вино|we[in]{2})$/i.test(String(v||'').trim());
 for(const field of ['year','volume','brand','name']){let values=new Set(exacts.map(x=>field==='name'&&generic(x.name)?'':norm(x[field])).filter(Boolean));if(values.size>1)return null;}
 const f={...exacts[0],barcode:gtin};
 for(let k of ['name','brand','grapes','country','region','year','volume','kind','sweetness','acidity','body','abv','photo','description','pairing']){
  const vals=exacts.map(x=>x[k]).filter(v=>v!=null&&String(v).trim()&&!(k==='name'&&generic(v)));
  if(k==='name'&&generic(f.name)&&vals.length)f.name=vals[0];else if(!String(f[k]??'').trim()&&vals.length&&new Set(vals.map(norm)).size===1)f[k]=vals[0];
 }
 if(generic(f.name)&&f.brand)f.name=f.brand+' — '+f.name;
 delete f.uid;delete f.myRating;delete f.purchasePrice;delete f.notes;return f;
}
async function scanLookup(code){
 let q=code?$('#barcode').value.trim():$('#scanQuery').value.trim();if(!q){toast('Укажи название или штрихкод');return}
 if(code){let gtin=b.normalizeCode(q);if(!gtin){toast('Не найден корректный GTIN в коде. Проверь цифры или используй название.');return}if(scanData.photo&&codeKey(scanData.photoCode??scanData.barcode)!==codeKey(gtin))return decideDraft(gtin,()=>commitScanCode({barcode:gtin}));q=gtin;$('#barcode').value=q;scanData.codeType='';$('#scan-code-notice')?.remove();}
 scanData.text=$('#scanQuery').value;scanData.barcode=$('#barcode').value;scanSnapshot=null;visualSnapshot=null;let title=code?titleFromOCR($('#scanQuery').value):q.slice(0,150);let run=++scanRun;
 let steps=[['lenta','Лента'],['roskachestvo','Винный гид России'],['xwines','X-Wines'],['lwin','LWIN'],['openfoodfacts','Open Food Facts'],['winesensed','WineSensed']];
 scanDetailsOpen=false;$('#scan-results').innerHTML=scanProgressShell(steps);$('#scan-summary').textContent=scanUi('checking');
 setTimeout(()=>{if(tab==="scan"&&run===scanRun)$("#scan-results").scrollIntoView({behavior:prefs.reduced?"auto":"smooth",block:"start"})},40);let all=[], found=0, failed=0, skipped=0;let counts={},states={};scanSnapshot={steps,states,summary:$('#scan-summary')?.innerHTML||'',items:[],running:true};
 for(let [source,label] of steps){
  if(run!==scanRun)return;
  states[source]={text:'Поиск…',n:null};scanStage(source,'Поиск…',null);
  try{
   let a=[];
   if(source==='winesensed'){
     if(!title||title.length<3){skipped++;states[source]={text:'Нужно название',n:-1};scanStage(source,'Нужно название',-1);continue}
     a=await call('wineSensed',title);
   }else if(source==='openfoodfacts'){
     a=await call('search',source,q,100);
     if(code){try{let r=await call('barcode',q);if(r.name&&!a.some(x=>x.id===r.id))a.push(r)}catch(ex){if(!a.length)throw ex;}}
   }else{
     a=await call('search',source,q,100);
     if(code&&a.length===0&&title)a=await call('search',source,title,100);
   }
   if(run!==scanRun)return;counts[source]=a.length;
   let cap=a.length>=100?'100+':String(a.length);states[source]={text:'Найдено: '+cap,n:100};scanStage(source,'Найдено: '+cap,100);if(a.length)found++;all.push(...a);scanSnapshot.items=all.slice();
  }catch(ex){if(run!==scanRun)return;failed++;if(source==='winesensed'&&String(ex.message).includes('HTTP 503'))ex=new Error(visualText('indexBusy'));states[source]={text:'Недоступна',n:0,error:true,message:ex.message};scanStage(source,'Недоступна',0,true);let row=$('#scan-'+source);if(row)row.insertAdjacentHTML('beforeend','<small class="smalltext">'+e(ex.message)+'</small>')}
  if(!prefs.reduced)await new Promise(r=>setTimeout(r,160));
 }
 if(run!==scanRun)return;
 let used=new Set();all=all.filter(x=>{let key=x.source+':'+x.id;if(used.has(key))return false;used.add(key);return true});
 let summary='<strong>Совпадений в источниках: '+(all.some(x=>counts[x.source]>=100)?'не менее ':'')+all.length+'</strong><br><span class="smalltext">Баз с результатом: '+found+' из '+steps.length+(failed?' · Недоступны: '+failed:'')+(skipped?' · Требуется название: '+skipped:'')+'. Проверь название, год и объём.</span>';
 scanSnapshot={steps,states,summary,items:all.slice(),running:false};if(code){const draft=scanAutofill(all,q);scanSnapshot.autofill=draft?applyScanLabel(draft,scanData):null;}if(tab==='scan'&&$('#scan-results')){showCompletedScan(scanSnapshot);if(scanSnapshot.autofill&&$('#barcode')?.value===q){let draft=scanSnapshot.autofill;scanSnapshot.autofill=null;makeForm(draft)}}
}

function renderSearch(){show(btn('← Назад','back','','quiet')+headline('Справочники')+'<input id="searchq" autocomplete="off" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="product-suggest-searchq" placeholder="Название или штрихкод" value="'+e(searchQuery)+'"><div id="product-suggest-searchq" class="taste-suggest product-suggest" role="listbox" hidden></div><div style="margin-top:8px">'+btn('Сверить','search-all','','primary')+'</div><div id="all-results"></div>');if(searchResult)$('#all-results').innerHTML=searchResult.items.length?listHTML(searchResult.items):'<p>Нет совпадений.</p>'}
async function fillSearch(){let q=$('#searchq').value.trim();searchQuery=q;const run=++searchRun;if(!q){searchResult=null;$('#all-results').innerHTML='<p class="smalltext">Введи производителя, сорт или штрихкод.</p>';return}try{let a=await call('search','',q,100);if(run!==searchRun)return;searchResult={query:q,items:a};if(tab==='search'&&$('#all-results')&&$('#searchq').value.trim()===q)$('#all-results').innerHTML=a.length?listHTML(a):'<p>Нет совпадений.</p>'}catch(ex){toast(ex.message)}}
function representativeArt(o){if(o.year||o.artSource!=='https://www.alma-valley.ru/S_Pinot_N.html')return '';const note={ru:'\u0424\u043e\u0442\u043e \u043f\u0440\u043e\u0438\u0437\u0432\u043e\u0434\u0438\u0442\u0435\u043b\u044f; \u0433\u043e\u0434 \u0432\u0430\u0448\u0435\u0439 \u0431\u0443\u0442\u044b\u043b\u043a\u0438 \u043d\u0435 \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0451\u043d.',en:'Producer photo; your bottle vintage is unconfirmed.',fr:'Photo du producteur; annee non confirmee.',es:'Foto del productor; cosecha sin confirmar.',it:'Foto del produttore; annata non confermata.'};return '<p class="smalltext">'+e(note[prefs.lang]||note.en)+'</p>'}
function renderDetail(){let o=current||{};let local=!!o.uid;let linked=o.linked;show(btn('← Назад','back','','quiet')+'<div class="hero">'+(local?shelfBottleHTML(o):pic(o))+'<div><div class="eyebrow">'+e(local?'МОЯ КОЛЛЕКЦИЯ':sourceNames[o.source]||'СПРАВОЧНИК')+'</div><h1 style="margin-top:10px">'+e(shownName(o))+'</h1>'+representativeArt(o)+'<p class="smalltext">'+e([o.brand,o.country,o.region].filter(Boolean).join(' · '))+'</p>'+(!local&&o.source==='lenta'?'<h2>'+e(money(o.price)||'Цена не указана')+'</h2><p class="smalltext">Цена поставщика · '+e(dt(o.seen))+'</p><p class="'+stockClass(o)+'">'+e(stockLabel(o))+'</p>':'')+'</div></div><div class="detail">'+[['Сорт',grapesText(o.grapes)],['Тип',o.kind],['Сладость',o.sweetness],['Крепость',String(o.abv??'').trim()?o.abv+'%':''],['Насыщенность',o.body],['Кислотность',o.acidity],['Состав',o.elaborate],['Сочетания с едой',o.pairing],['Урожай',o.year],['Объём',o.volume],['Штрихкод',o.barcode],['Моя оценка',local?o.myRating:''],['Мои заметки',local?o.notes:'']].filter(x=>x[1]).map(([a,v])=>'<div class="line"><span>'+a+'</span><span>'+e(v)+'</span></div>').join('')+'</div>'+(o.rating&&ratingCompatible(o)?'<div class="line detail-rating"><span>Оценка источника</span>'+ratingButton(o,0,true)+'</div>':'')+(local&&frontLabel(o)?'<div class="row wrap">'+btn(outlineText(),'paper-repair','','small')+'</div><details class="quiet-details"><summary>'+e(labelText('front'))+'</summary><img class="photoPreview" src="'+e(o.photo)+'" alt="'+e(labelText('front'))+'" onerror="this.replaceWith(captureCopy(6))"></details>':local&&o.backPhoto?'<div class="notice">'+e(labelText('front'))+' · '+captureCopy(5)+' '+btn(guideCopy('retake'),'edit','','small')+'</div>':'')+(o.backPhoto?'<div class="rule"></div><h3>'+e(labelText('back'))+'</h3><img class="photoPreview" src="'+e(o.backPhoto)+'" alt="'+e(labelText('back'))+'" onerror="this.replaceWith(captureCopy(6))">'+(o.backText?'<details><summary>\u0422\u0435\u043a\u0441\u0442 \u044d\u0442\u0438\u043a\u0435\u0442\u043a\u0438</summary><p class="noteBlock">'+e(o.backText)+'</p></details>':''):'')+(local?originalArchive(o):'')+(o.description&&!lentaPriceNote(o.description)?'<p class="noteBlock">'+e(o.description)+(o.fieldSources?.description&&sourceNames[o.fieldSources.description]?'<br><small>'+e(sourceNames[o.fieldSources.description])+'</small>':'')+'</p>':'')+(o.source==='roskachestvo'&&!o.description&&ratingCompatible(o)?btn('Загрузить карточку Роскачества','r-detail','','small'):'')+(o.link?'<p>'+btn('Источник данных','source-link','','small')+'</p>':'')+(local?'<div class="priceNote">'+(shelfPrice(o)?'В Ленте: '+e(money(linked.price))+' · '+e(dt(linked.seen))+'<br>'+e(prefs.address)+(linked.priceNote?'<br><small>'+e(linked.priceNote)+'</small>':lentaPriceNote(o.description)?'<br><small>'+e(o.description)+'</small>':'')+(shelfPriceOld(o)?'<br><small>'+e(catalogText('oldPrice'))+'</small>':''):'В Ленте: точного совпадения нет')+'</div><div class="row wrap">'+btn('Изменить','edit','','primary')+btn(syncText('button'),'compare')+btn('Удалить','delete-bottle','','small danger')+'</div>':'<div class="rule"></div><button class="primary" style="width:100%" data-act="add-record">Добавить на полку</button>')+'<div id="detail-extra"></div>');if(local)ensureCatalogueImage(o)}
function openRecord(i,approved=false,chosen=null){if(!approved&&tab==='scan'&&scanData.photo){const row=records[i];return decideDraft(row.barcode,()=>openRecord(i,true,row))}rememberScreen();history.push(snapshotScreen());current=Object.assign({},chosen||records[i]);navigationGeneration++;if(tab==='scan'&&scanData.photo)applyScanLabel(current,scanData);tab='detail';render()}
const enrichmentFields=['brand','grapes','country','region','year','volume','kind','abv','sweetness','body','acidity','pairing','elaborate','description','photo','barcode'];
function enrichKey(o){return [o.name,o.barcode,o.year,o.volume,o.kind].map(x=>String(x||'')).join('|')}
function priceDefault(o){if(o.source==='lenta'){if(!o.catalogPhoto&&/^https:\/\/cdn\.api\.lenta\.com\//.test(o.photo||''))o.catalogPhoto=o.photo;if(!String(o.purchasePrice??'').trim()&&Number(o.price)>0){o.purchasePrice=String(o.price);o.fieldSources={...(o.fieldSources||{}),purchasePrice:'catalog'}}if(!o.country&&/\brossiiskoe\b/.test(roman(o.name)))o.country='Russia';if(!o.brand){const m=String(o.name||'').match(/^\u0412\u0438\u043d\u043e\s+([A-Z][A-Z0-9&' .-]{2,45})(?=\s+[\u0410-\u042f\u0430-\u044f]|,|$)/);if(m)o.brand=m[1].trim()}}return o}
function wineCore(name){let q=roman(name).replace(/\b(?:estates?|esteits?)\b/g,'estate');return q.split(' ').filter(x=>x.length>1&&!/^\d/.test(x)&&!/^(vino|wine|vin|vins|ros(e|ovoe)|red|white|dry|suhoe|sukhoe|krasnoe|beloe|rossiiskoe|rossiiskogo|rossiya|rossiia|russia|sortovoe|sort|ordinarnoe|ordinar|zgu|znmp|kuban|l|ml|cl|vyd-erzh|obem)$/.test(x))}
function compatibleWine(a,b){for(const k of ['kind','sweetness','year','volume']){let x=String(a[k]??'').trim(),y=String(b[k]??'').trim();if(x&&y&&(k==='volume'?volumeML(x)&&volumeML(y)&&volumeML(x)!==volumeML(y):compactName(x)!==compactName(y)))return false}return true}
function confirmedEnrichment(base,rows){const code=String(base.barcode||'').replace(/^0+/,''),exactCode=rows.filter(x=>code&&String(x.barcode||'').replace(/^0+/,'')===code&&compatibleWine(base,x));let exact=exactCode.length>0,core=wineCore(base.name||''),matches=exact?exactCode:rows.filter(x=>{if(!compatibleWine(base,x)||!core.length)return false;if(!base.kind||!x.kind||compactName(base.kind)!==compactName(x.kind))return false;let other=wineCore(x.name);return core.length>=2&&core.every(k=>other.includes(k))});
 let out={},sources={};for(const k of enrichmentFields){if(String(base[k]??'').trim()||(base.visualYearUnconfirmed&&['year','rating'].includes(k))||(!exact&&['year','barcode','volume','photo','description'].includes(k)))continue;let vals=matches.filter(x=>String(x[k]??'').trim()&&(k!=='year'||uniqueCatalogYear(x.year)));let keys=new Set(vals.map(x=>compactName(x[k])));if(vals.length&&keys.size===1){out[k]=vals[0][k];sources[k]=vals[0].source||'';}}
 return {fields:out,sources}
}
async function lookupEnrichment(base){let partial=false,queries=new Set(),rows=[],code=String(base.barcode||'').trim();if(code&&b.normalizeCode(code))queries.add(code);let core=wineCore(base.name);let latin=core.slice(0,3).join(' ');if(latin)queries.add(latin);let raw=String(base.name||'').replace(/^\u0412\u0438\u043d\u043e\s+/i,'').trim().split(/[,.;]/)[0].split(/\s+/).slice(0,2).join(' ');if(raw)queries.add(raw);if(/abrau estate/.test(latin))queries.add('\u0430\u0431\u0440\u0430\u0443 \u044d\u0441\u0442\u0435\u0439\u0442\u0441');
 for(let q of queries){try{let candidates=await call('search','',q,100);rows.push(...candidates.filter(x=>x.source!==base.source||x.id!==base.id))}catch(_){partial=true}}
 let match=confirmedEnrichment(base,rows);if(!Object.keys(match.fields).length&&latin.length>=5&&base.year){try{let remote=await call('wineSensed',latin);rows.push(...remote);match=confirmedEnrichment(base,rows)}catch(_){partial=true} }match.partial=partial;return match;
}
function applyEnrichment(form,result){for(let [k,v] of Object.entries(result.fields||{})){recordEvidence(form,k,v,result.sources?.[k]);const input=$('#f-'+k);if(!String(form[k]??'').trim()&&(!input||!input.value.trim())){form[k]=v;if(input)input.value=v;form.fieldSources={...(form.fieldSources||{}),[k]:result.sources[k]??''}}}form.enrichmentKey=enrichKey(form);let el=$('#enrichment-status');if(el&&result.partial){el.textContent=yearText('partial');return}if(el)el.innerHTML=Object.keys(result.fields||{}).length?'\u0414\u043e\u043f\u043e\u043b\u043d\u0435\u043d\u043e \u0438\u0437 \u0431\u0430\u0437':'\u041f\u043e\u043b\u044f \u0441\u0432\u0435\u0440\u0435\u043d\u044b';}
function startEnrichment(form){if(!form?.source||!form.name||form.enrichmentKey===enrichKey(form))return;let el=$('#enrichment-status');if(el)el.textContent='\u0421\u0432\u0435\u0440\u044f\u044e \u0434\u0440\u0443\u0433\u0438\u0435 \u0431\u0430\u0437\u044b\u2026';let key=enrichKey(form);lookupEnrichment({...form}).then(result=>{if(tab==='form'&&pendingForm===form){readForm();if(enrichKey(form)===key)applyEnrichment(form,result)}else if(enrichKey(form)===key){for(let [k,v] of Object.entries(result.fields||{}))if(!String(form[k]??'').trim())form[k]=v;form.enrichmentKey=enrichKey(form)}}).catch(()=>{});}
function makeForm(o={}){rememberScreen();history.push(snapshotScreen());pendingForm=priceDefault(Object.assign({},o));if(pendingForm.rating&&pendingForm.year&&!pendingForm.ratingYear)pendingForm.ratingYear=String(pendingForm.name||'').match(/(?:19|20)\d{2}\s*$/)?.[0].trim()||pendingForm.year;tab='form';render();startEnrichment(pendingForm)}

const yearWords={
 ru:{button:'Сверить годы в базах',waiting:'Проверяю годы…',found:'Возможные годы — подтвердите вручную',none:'Подтверждённые годы не найдены.',partial:'Не все базы ответили; результат неполный.',label:'этикетка (проверьте)'},
 en:{button:'Check vintages in catalogues',waiting:'Checking vintages…',found:'Possible vintages — confirm manually',none:'No confirmed vintages found.',partial:'Not all sources responded. Partial results.',label:'label (verify)'},
 fr:{button:'Vérifier les millésimes',waiting:'Vérification…',found:'Millésimes possibles — confirmez',none:'Aucun millésime confirmé.',partial:'Certaines sources sont indisponibles.',label:'étiquette (vérifier)'},
 es:{button:'Consultar añadas',waiting:'Consultando añadas…',found:'Añadas posibles — confirma',none:'No hay añadas confirmadas.',partial:'Algunas fuentes no respondieron.',label:'etiqueta (verifica)'},
 it:{button:'Controlla le annate',waiting:'Verifica in corso…',found:'Annate possibili — conferma',none:'Nessuna annata confermata.',partial:'Alcune fonti non disponibili.',label:'etichetta (verifica)'}
};
function yearText(k){return (yearWords[prefs.lang]||yearWords.en)[k]}
function knownVintageOptions(f){
 const out=new Map(),add=(year,source)=>{if(!/^(?:19|20)\d{2}$/.test(String(year))||Number(year)>new Date().getFullYear())return;let names=out.get(String(year))||new Set();names.add(source);out.set(String(year),names)};
 let ref=f._visualReference;if(ref?.year)for(let y of catalogYears(ref.year))add(y,sourceNames[ref.source]||ref.source);
 // A bare year on a front label is a possible year, not an automatic vintage.
 let bare=frontYear(f.frontText);if(bare&&!/(?:since|established|founded|est\.|depuis|desde|dal|основан|осн\.|разлив|bottled)/iu.test(f.frontText||''))add(bare,yearText('label'));
 for(let r of f._vintageOptions||[])for(let source of r.sources)add(r.year,source);
 return [...out].sort((a,b)=>+b[0]-+a[0]).map(([year,sources])=>({year,sources:[...sources]}));
}
function vintageMarkup(f){
 let options=knownVintageOptions(f),status=f._vintageBusy?yearText('waiting'):f._vintageDone?(options.length?yearText('found'):yearText('none')):'';
 return '<div id="vintage-choices" class="row wrap" style="margin:3px 0 12px">'+btn(yearText('button'),'check-vintages','','quiet small')+(status?'<small role="status">'+e(status)+'</small>':'')+
 options.map(x=>'<button class="small" data-act="choose-vintage" data-v="'+e(x.year)+'">'+e(x.year)+' <small>'+e(x.sources.join(', '))+'</small></button>').join('')+
 (f._vintagePartial?'<small class="smalltext">'+e(yearText('partial'))+(f._vintageFailed?.length?' '+e(f._vintageFailed.join('; ')):'')+'</small>':'')+'</div>';
}
async function checkVintages(){
 let f=readForm();if(!f.name||f._vintageBusy)return;f._vintageBusy=true;$('#vintage-choices').outerHTML=vintageMarkup(f);
 const title=f.name,ref=f._visualReference||{},core=wineCore(ref.name||title),base={...f,year:''},opts=new Map();let partial=false,failedSources=[];
 const rawQuery=(String(ref.name||title).replace(/\b(?:19|20)\d{2}\b/g,'').trim()+' '+String(base.brand||'')).trim().slice(0,150),query=core.slice(0,4).join(' ');if(!query){f._vintageBusy=false;if(tab==='form'&&$('#vintage-choices'))$('#vintage-choices').outerHTML=vintageMarkup(f);return}
 const words=x=>[...new Set(wineCore(x))].sort().join('|');let identity=words(ref.name||title);
 const matches=x=>{
   if(!x.name||!compatibleWine(base,{...x,year:''}))return false;
   if(ref.id&&ref.source===x.source&&String(ref.id)===String(x.id))return true;
   if(base.brand&&x.brand&&roman(base.brand)!==roman(x.brand))return false;
   if(ref.barcode&&x.barcode&&String(ref.barcode).replace(/^0+/,'')===String(x.barcode).replace(/^0+/,''))return true;
   return core.length>=2&&words(x.name)===identity;
 };
 const include=x=>{if(!matches(x))return;let years=catalogYears(x.year);for(let y of years){if(+y>new Date().getFullYear())continue;let set=opts.get(y)||new Set();set.add(sourceNames[x.source]||x.source);opts.set(y,set)}};
 for(const source of ['lenta','roskachestvo','xwines','lwin','openfoodfacts']){
   if(!stats[source]?.count){partial=true;failedSources.push(sourceNames[source]||source);continue}
   try{let rows=await call('search',source,rawQuery,50);if(!rows.length&&rawQuery!==query)rows=await call('search',source,query,50);rows.filter(x=>x.source!=='lenta'||String(x.shop)===String(prefs.store)).forEach(include)}
   catch(_){partial=true;failedSources.push(sourceNames[source]||source)}
 }
 try{let rows=await call('wineSensed',rawQuery);rows.forEach(include)}catch(ex){partial=true;failedSources.push(String(ex.message).includes('HTTP 503')?visualText('indexBusy'):'WineSensed')}
 if(pendingForm!==f)return;if(tab==='form')readForm();f._vintageBusy=false;if(f.name!==title)return;
 f._vintageOptions=[...opts].map(([year,sources])=>({year,sources:[...sources]}));f._vintageDone=true;f._vintagePartial=partial;f._vintageFailed=failedSources;
 if(tab==='form'&&$('#vintage-choices'))$('#vintage-choices').outerHTML=vintageMarkup(f);
}
function chooseVintage(y){
 let f=readForm();if(!knownVintageOptions(f).some(x=>x.year===y))return;
 f.year=y;f.visualYearUnconfirmed=false;f.fieldSources={...(f.fieldSources||{}),year:'manual'};
 let ref=f._visualReference;
 if(ref?.year===y&&!f.uid){
   for(let k of ['id','source','shop','price','regular','stock','seen','link','rating'])if(ref[k]!=null)f[k]=ref[k];
   if(ref.rating)f.ratingYear=y;
   if(ref.photo&&ref.source==='lenta')f.catalogPhoto=ref.photo;
   priceDefault(f);
 }
 renderForm();
}

function renderForm(){
 const f=pendingForm||{},fields=[['name','Название'],['brand','Производитель'],['grapes','Сорт'],['country','Страна'],['region','Регион'],['year','Год урожая'],['volume','Объём'],['barcode','Штрихкод'],['kind','Тип вина'],['abv','Крепость, %'],['sweetness','Сладость'],['myRating','Моя оценка (1–5)'],['purchasePrice','Моя цена (₽)']];
 const field=([k,t])=>'<label for="f-'+k+'">'+t+'</label><input id="f-'+k+'" value="'+e(f[k]??'')+'" '+(['year','barcode','myRating','purchasePrice'].includes(k)?'inputmode="decimal"':'')+'>'+(k==='name'||k==='barcode'?'<div id="form-choices-'+k+'" class="taste-suggest" role="listbox" hidden></div>':'')+(k==='year'?vintageMarkup(f):'');
 const section=(key,title,html)=>'<details class="form-optional" data-section="'+key+'" '+(f._formSections?.[key]?'open':'')+'><summary>'+e(guideCopy(title))+'</summary><div class="form-optional-content">'+html+'</div></details>';
 const core=['name','year','volume','barcode','kind'];
 show('<div class="bottle-form">'+btn('← Назад','back','','quiet')+headline(f.uid?'Изменить бутылку':'Добавить бутылку')+labelGuide(f)+'<small id="enrichment-status" role="status"></small>'+core.map(k=>field(fields.find(x=>x[0]===k))).join('')+
 section('info','info',fields.filter(x=>['brand','grapes','country','region','abv','sweetness'].includes(x[0])).map(field).join(''))+
 section('personal','personal',fields.filter(x=>['myRating','purchasePrice'].includes(x[0])).map(field).join('')+'<label for="f-notes">Заметки</label><textarea id="f-notes">'+e(f.notes||'')+'</textarea>')+
 section('text','labelText','<label for="f-backText">Текст этикетки</label><textarea id="f-backText">'+e(f.backText||'')+'</textarea>')+
 sideReview(f)+'<div class="form-save"><button class="primary" data-act="save-bottle">Сохранить</button></div></div>');
 document.querySelectorAll('.form-optional').forEach(el=>el.addEventListener('toggle',()=>{if(tab==='form'&&pendingForm===f&&el.isConnected)f._formSections={...(f._formSections||{}),[el.dataset.section]:el.open}}));
}
function readForm(){if(pendingForm&&tab==='form')document.querySelectorAll('.form-optional').forEach(el=>{pendingForm._formSections={...(pendingForm._formSections||{}),[el.dataset.section]:el.open}});for(let k of ['name','brand','grapes','country','region','year','volume','barcode','kind','abv','sweetness','myRating','purchasePrice','backText','notes']){let x=$('#f-'+k);if(x){let v=x.value.trim(),old=String(pendingForm[k]??'');if(v!==old){
 if(conflictFields.includes(k)||k==='purchasePrice'){
   let prior=pendingForm.fieldSources?.[k]||pendingForm.source;if(prior&&prior!=='manual'&&old)recordEvidence(pendingForm,k,old,prior);
   pendingForm.fieldSources={...(pendingForm.fieldSources||{}),[k]:'manual'};
 }
 if(k==='year')pendingForm.visualYearUnconfirmed=!v;
 }pendingForm[k]=v}}return pendingForm}

function lentaPriceNote(v){let n=compactName(v);return n===compactName('Цена с картой Ленты.')||n===compactName('Цена каталога.')}
function linkLenta(f,x){f.linked={id:x.id,shop:x.shop,price:x.price,seen:x.seen,name:x.name,volume:x.volume,year:x.year,barcode:x.barcode||'',abv:x.abv??'',kind:x.kind||'',link:x.link||'',priceNote:lentaPriceNote(x.description)?x.description:(x.priceNote||'')};let image=exactLentaPhoto(x.catalogPhoto||x.photo,x.id);if(image)f.catalogPhoto=image}
// Persist first: a slow image or online catalog must never block adding a bottle.
let savingBottle=false;function commitShelfDraft(f,op,isNew){return b.commitBottle(JSON.stringify(f),op,isNew)}
// One operation ID and UID per save attempt; the durable transaction also records unfinished work.
async function saveBottle(){if(savingBottle||tab!=='form')return;let source=readForm(),f={...source};if(!f.name){actionFeedback('save-bottle','error');toast('\u041d\u0430\u0437\u0432\u0430\u043d\u0438\u0435 \u043e\u0431\u044f\u0437\u0430\u0442\u0435\u043b\u044c\u043d\u043e','error');return}if(f.myRating&&(!/^[1-5](?:[.,]\d)?$/.test(f.myRating)||+f.myRating.replace(',','.')>5)){const group=$('#f-myRating')?.closest('details');if(group)group.open=true;$('#f-myRating')?.focus();actionFeedback('save-bottle','error');toast('\u041e\u0446\u0435\u043d\u043a\u0430 \u0434\u043e\u043b\u0436\u043d\u0430 \u0431\u044b\u0442\u044c \u043e\u0442 1 \u0434\u043e 5','error');return}
 let mismatches=manualConflicts(source);if(mismatches.length){showManualConflicts(source,mismatches);return}
 savingBottle=true;actionFeedback('save-bottle','busy');try{const isNew=!source.uid;if(!source._saveUid)source._saveUid=source.uid||'w'+Date.now()+Math.random().toString(36).slice(2,10);if(!source._saveOp)source._saveOp='op'+Date.now()+Math.random().toString(36).slice(2,12);f.uid=source._saveUid;if(f.year&&!f.fieldSources?.year)f.fieldSources={...(f.fieldSources||{}),year:f.source?'catalog':'manual'};delete f._saveUid;delete f._saveOp;let vr=f._visualReference;let marketConflict=conflictFields.some(k=>f.fieldSources?.[k]==='manual'&&conflictNorm(k,f[k])&&(f.fieldEvidence?.[k]||[]).some(x=>x.source==='lenta'&&substantialConflict(k,conflictNorm(k,x.value),conflictNorm(k,f[k]))));if(isNew&&((vr?.year&&vr.year!==f.year)||marketConflict)){let oldPrice=f.price;for(let k of ['id','source','linked','catalogPhoto','price','regular','stock','shop','seen','link','barcode','rating','ratingYear'])delete f[k];if(f.fieldSources?.purchasePrice!=='manual'&&String(f.purchasePrice||'')===String(oldPrice||''))delete f.purchasePrice}for(let k of ['_visualReference','_vintageOptions','_vintageBusy','_vintageDone','_vintagePartial','_vintageFailed','_formSections','_lastBackOCR'])delete f[k];if(f.source==='lenta'&&isNew){linkLenta(f,f);priceDefault(f)}
 const raw=commitShelfDraft(f,source._saveOp,isNew);if(!raw)throw new Error('\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c \u043f\u043e\u043b\u043a\u0443');let outcome=JSON.parse(raw);if(!Array.isArray(outcome.shelf)||!outcome.shelf.some(row=>row.uid===(outcome.uid||f.uid)))throw new Error('\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c \u043f\u043e\u043b\u043a\u0443');shelf=outcome.shelf;
 if(outcome.duplicate){actionFeedback('save-bottle');toast('\u0422\u0430\u043a\u043e\u0435 \u0432\u0438\u043d\u043e \u0443\u0436\u0435 \u0435\u0441\u0442\u044c \u043d\u0430 \u043f\u043e\u043b\u043a\u0435');if(isNew)setTab('shelf',true);return}
 if(shelf.length>Number(prefs.capacity)&&prefs.capacity!=='all'){prefs.capacity=[10,20,30,50].find(v=>v>=shelf.length)||'all';savePrefs()}
 logLabel('unknown','saved',f);markSavedBottle(outcome.uid||f.uid);actionFeedback('save-bottle');setTab('shelf',true);toast('\u0421\u043e\u0445\u0440\u0430\u043d\u0435\u043d\u043e \u043d\u0430 \u043f\u043e\u043b\u043a\u0435','success');window.resumePendingShelf();
 }catch(ex){actionFeedback('save-bottle','error');toast(ex.message||'\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c \u043f\u043e\u043b\u043a\u0443','error')}finally{savingBottle=false;if(feedbackStates.get('save-bottle')==='busy')actionFeedback('save-bottle')}
}
let shelfJobsRunning=false,queuedNetworkRetry=false,queuedNewWork=false;window.shelfForeground=true;
function mergeShelfJobResult(raw){if(!raw)return false;shelf=JSON.parse(raw);if(current?.uid){let refreshed=shelf.find(x=>x.uid===current.uid);if(refreshed)current=refreshed;}if(tab==='shelf')renderShelf();else if(tab==='detail'&&current?.uid)renderDetail();return true}
window.resumePendingShelf=async function(force=false){if(!b.outstandingShelfJobs||document.hidden||!window.shelfForeground)return;let cap=prefs.capacity==='all'?shelf.length:+prefs.capacity;ensureShelfArt(shelf.slice(0,cap),force);if(shelfJobsRunning){if(force)queuedNetworkRetry=true;return}shelfJobsRunning=true;try{let jobs=JSON.parse(b.outstandingShelfJobs());if(force&&prefs.pendingCatalog===String(prefs.store)&&prefs.store&&!lentaPending)refreshLenta(!!prefs.pendingCatalogShelf,true);for(let j of jobs){
 if(document.hidden||!window.shelfForeground)break;const delay=Math.min(3600000,15000*Math.pow(2,Math.min(8,Number(j.attempts)||0)));if(!force&&j.lastAttempt&&Date.now()-j.lastAttempt<delay)continue;
 const row=shelf.find(x=>x.uid===j.uid);if(!row){for(let k of ['photo','link','enrich'])if(j[k+'State']==='pending')mergeShelfJobResult(b.completeShelfJob(j.op,k,'{}'));continue;}
 if(j.photoState==='pending'){try{if(row.photo!==j.photoUrl)mergeShelfJobResult(b.completeShelfJob(j.op,'photo','{}'));else{let p=await call('cachePic',j.photoUrl);if(!mergeShelfJobResult(b.completeShelfJob(j.op,'photo',JSON.stringify({photo:p.photo,art:p.art||''}))))b.failShelfJob(j.op,'Storage error')}}catch(ex){b.failShelfJob(j.op,String(ex.message||'Photo error'))}}
 if(j.enrichState==='pending'){try{let current=shelf.find(x=>x.uid===j.uid);if(!current||current.enrichmentKey===enrichKey(current)){mergeShelfJobResult(b.completeShelfJob(j.op,'enrich','{}'))}else{let enriched=await lookupEnrichment(current);let applied=mergeShelfJobResult(b.completeShelfJob(j.op,'enrich',JSON.stringify(enriched)));if(applied&&(enriched.fields?.photo||enriched.fields?.year||enriched.fields?.volume))queuedNewWork=true;}}catch(ex){b.failShelfJob(j.op,String(ex.message||'Lookup error'))}}
 if(j.linkState==='pending'&&stats.lenta&&prefs.store){try{let current=shelf.find(x=>x.uid===j.uid);if(!current||current.linked||current.name!==j.name||current.year!==j.year||current.volume!==j.volume){mergeShelfJobResult(b.completeShelfJob(j.op,'link','{}'));continue}let candidates=await call('search','lenta',current.name,50);let exacts=candidates.filter(x=>confirmedLenta(current,x));let patch={};if(exacts.length===1){const x=exacts[0];linkLenta(patch,x)}mergeShelfJobResult(b.completeShelfJob(j.op,'link',JSON.stringify(patch)))}catch(ex){b.failShelfJob(j.op,String(ex.message||'Catalog error'))}}
 }}catch(_){}finally{shelfJobsRunning=false;let cap=prefs.capacity==='all'?shelf.length:+prefs.capacity;ensureShelfArt(shelf.slice(0,cap),force);if(queuedNetworkRetry||queuedNewWork){const forceNext=queuedNetworkRetry;queuedNetworkRetry=false;queuedNewWork=false;queueMicrotask(()=>window.resumePendingShelf(forceNext))}}}
let manualTimer=0,manualRun=0,manualChoices=[];
function applyManualRecord(row,approved=false){
 if(!approved&&tab==='form'&&pendingForm)return formIdentity(readForm(),row.barcode,()=>applyManualRecord(row,true),()=>makeForm({...row}));
 let old={...readForm()};const f={...old};let possible=catalogYears(row.year);if(possible.length&&!uniqueCatalogYear(row.year)){f._vintageOptions=possible.map(year=>({year,sources:[sourceNames[row.source]||row.source]}));row={...row,year:''};}for(let k of conflictFields)recordEvidence(f,k,row[k],row.source);for(let k of ['id','source','name','brand','grapes','country','region','year','volume','barcode','kind','abv','sweetness','body','acidity','rating','description','link','shop','price','seen','stock','pairing','elaborate'])if(row[k]!=null&&String(row[k]).trim()&&!(old.fieldSources?.[k]==='manual'&&String(old[k]??'').trim())&&(['id','source','name','link','shop','price','seen','stock'].includes(k)||!String(old[k]??'').trim())&&!(k==='rating'&&old.year&&row.year&&old.year!==row.year))f[k]=row[k];if(!f.photo&&row.photo){f.photo=row.photo;f.photoRole='catalog';}if(row.rating&&row.year&&!old.rating)f.ratingYear=row.year;if(!old.year&&f.year)f.fieldSources={...(f.fieldSources||{}),year:'catalog'};if(row.source==='lenta'){linkLenta(f,row);priceDefault(f)}else delete f.linked;pendingForm=f;manualRun++;renderForm();startEnrichment(f)}
function showManualChoices(field,rows){const el=$('#form-choices-'+field);if(!el)return;manualChoices=rows;el.hidden=!rows.length;el.innerHTML=rows.map((x,i)=>'<button type="button" class="city-option" role="option" data-act="manual-match" data-v="'+i+'"><span>'+e(x.name)+'</span><small>'+e([x.brand,x.volume,x.year,sourceNames[x.source]].filter(Boolean).join(' · '))+'</small></button>').join('');if(imeOpen)requestAnimationFrame(keepInputVisible)}
function scheduleManualLookup(field){clearTimeout(manualTimer);let input=$('#f-'+field),el=$('#form-choices-'+field);if(!input||!el)return;for(let k of ['name','barcode']){let v=$('#form-choices-'+k);if(v){v.hidden=true;v.innerHTML=''}}let q=input.value.trim(),run=++manualRun;if(!q||q.length>150)return;manualTimer=setTimeout(async()=>{
 try{let code=field==='barcode'?b.normalizeCode(q):'';if(field==='barcode'&&!code)return;let rows=[];
 if(field==='barcode'){
  rows=(await call('search','lenta',code,40)).filter(x=>String(x.shop)===String(prefs.store));if(!rows.length)rows=(await call('search','',code,50)).filter(x=>x.source!=='lenta'||String(x.shop)===String(prefs.store));if(!rows.length)try{let v=await call('barcode',code);if(v.name)rows=[v]}catch(_){}
 }else{rows=await call('suggestProducts','lenta',String(prefs.store),q);if(!rows.length)rows=await call('suggestProducts','',String(prefs.store),q)}
 if(run!==manualRun||tab!=='form'||!document.body.contains(input)||input.value.trim()!==q)return;
 if(field==='barcode'){let draft=scanAutofill(rows,code);if(draft&&!pendingForm.uid){applyManualRecord(draft);return}}
 if(field==='name'&&!pendingForm.uid&&!pendingForm.source){let exacts=rows.filter(x=>compactName(x.name)===compactName(q));if(exacts.length===1){let record=await call('search',exacts[0].source,exacts[0].name,80);let matches=record.filter(x=>compactName(x.name)===compactName(q)&&(x.source!=='lenta'||String(x.shop)===String(prefs.store)));if(run!==manualRun||tab!=='form'||input.value.trim()!==q)return;if(matches.length===1){applyManualRecord(matches[0]);return}}}
 showManualChoices(field,rows);
 }catch(_){}
 },240)}
async function chooseManualMatch(i){let brief=manualChoices[i];if(!brief||tab!=='form')return;let run=++manualRun;if(brief.id){applyManualRecord(brief);return}let rows=await call('search',brief.source,brief.name,100);if(run!==manualRun||tab!=='form')return;rows=rows.filter(x=>compactName(x.name)===compactName(brief.name)&&(x.source!=='lenta'||String(x.shop)===String(prefs.store)));if(rows.length===1)applyManualRecord(rows[0]);else if(rows.length)showManualChoices('name',rows)}
function backLabelFields(text,barcode){const out={};let t=String(text||'');if(barcode)out.barcode=barcode;
 let v=[...t.matchAll(/(?:^|[^\d])([0-9]+(?:[.,][0-9]+)?)\s*(ml|cl|l|\u043c\u043b|\u043b)(?=\s|[.,;)]|$)/giu)];let vols=[...new Set(v.map(m=>Math.round(Number(m[1].replace(',','.'))*(/^(l|\u043b)$/i.test(m[2])?1000:/^cl$/i.test(m[2])?10:1))).filter(n=>n>=100&&n<=5000))];if(vols.length===1)out.volume=vols[0]+' ml';
 let a=[...t.matchAll(/([0-9]{1,2}(?:[.,][0-9]+)?)\s*%\s*(?:vol(?:\.|\b)|\u043e\u0431(?:\.|\b)|alc\b)/giu)];let abvs=[...new Set(a.map(m=>Number(m[1].replace(',','.'))).filter(n=>n>=0&&n<=25))];if(abvs.length===1)out.abv=String(abvs[0]);
 let y=[...t.matchAll(/(?:vintage|cosecha|vendemmia|vendange|mill[eé]sime|\u0443\u0440\u043e\u0436\u0430\u0439|\u0433\u043e\u0434 \u0443\u0440\u043e\u0436\u0430\u044f)\s*[:\-]?\s*((?:19|20)[0-9]{2})/giu)];let yrs=[...new Set(y.map(m=>m[1]).filter(x=>+x<=new Date().getFullYear()))];if(yrs.length===1)out.year=yrs[0];return out}
const guideStrings={
ru:['\u041f\u0435\u0440\u0435\u0434\u043d\u044f\u044f \u044d\u0442\u0438\u043a\u0435\u0442\u043a\u0430','\u041e\u0431\u043e\u0440\u043e\u0442\u043d\u0430\u044f \u044d\u0442\u0438\u043a\u0435\u0442\u043a\u0430','\u0428\u0442\u0440\u0438\u0445\u043a\u043e\u0434 / \u043c\u0430\u0440\u043a\u0430','\u0421\u043d\u044f\u0442\u044c','\u0413\u0430\u043b\u0435\u0440\u0435\u044f','\u041f\u0440\u043e\u043f\u0443\u0441\u0442\u0438\u0442\u044c','\u041f\u0435\u0440\u0435\u043d\u0435\u0441\u0442\u0438 \u043d\u0430 \u043b\u0438\u0446\u0435\u0432\u0443\u044e','\u0424\u043e\u0442\u043e \u043f\u043e\u0445\u043e\u0436\u0435 \u043d\u0430 \u0434\u0440\u0443\u0433\u0443\u044e \u0441\u0442\u043e\u0440\u043e\u043d\u0443. \u041f\u0435\u0440\u0435\u043d\u0435\u0441\u0442\u0438?','\u0424\u043e\u0442\u043e \u0432 \u043e\u0431\u043e\u0438\u0445 \u0440\u0430\u0437\u0434\u0435\u043b\u0430\u0445: \u043d\u0438\u0447\u0435\u0433\u043e \u043d\u0435 \u0437\u0430\u043c\u0435\u043d\u0435\u043d\u043e.','\u0413\u043e\u0442\u043e\u0432\u043e'],
en:['Front label','Back label','Barcode / stamp','Camera','Gallery','Skip','Move to front','This looks like the other side. Move it?','Both slots have photos; nothing was replaced.','Done'],
fr:['Etiquette avant','Contre-etiquette','Code / timbre','Appareil photo','Galerie','Passer','Deplacer vers avant','Cela ressemble a l’autre face. Deplacer ?','Les deux emplacements ont une photo.','Termine'],
es:['Etiqueta frontal','Contraetiqueta','Codigo / sello','Camara','Galeria','Omitir','Mover al frente','Parece la otra cara. Mover?','Ambos espacios tienen fotos.','Listo'],
it:['Etichetta frontale','Retroetichetta','Codice / contrassegno','Fotocamera','Galleria','Salta','Sposta davanti','Sembra il lato opposto. Spostare?','Entrambi gli spazi hanno foto.','Fatto']};
function labelText(k){return (guideStrings[prefs.lang]||guideStrings.ru)[{front:0,back:1,code:2,camera:3,gallery:4,skip:5,moveFront:6,wrong:7,occupied:8,done:9}[k]]}
const guideCopybook={
 ru:['Характеристики и происхождение','Моя оценка, цена и заметки','Текст оборотной этикетки','Переснять','Заменить из галереи','Далее','Сканировать код','Найдено несколько разных кодов','Выберите товарный код после сверки.','Сверяю базы…','В базах не найдено','Похоже, это другая сторона бутылки.','Сохранить как','Не сохранять / переснять','На другой стороне уже есть фото. Оно не будет заменено.','Отмена','Товарный код не найден. Добавьте фото оборотной этикетки или введите код вручную.','Прежний код сохранён. Расхождение будет показано перед сохранением.'],
 en:['Wine details and origin','My rating, price and notes','Back label text','Retake','Replace from gallery','Next','Scan code','Several distinct codes found','Choose the product code after checking.','Checking catalogues…','Not found in catalogues','This looks like the other side of the bottle.','Save as','Discard / retake','The other side already has a photo. It will not be replaced.','Cancel','No product code found. Photograph the back label or enter the code manually.','Existing code kept. The discrepancy will be shown before saving.'],
 fr:['Caractéristiques et origine','Ma note, mon prix et mes notes','Texte de la contre-étiquette','Reprendre','Remplacer depuis la galerie','Suivant','Scanner le code','Plusieurs codes différents détectés','Choisissez le code produit après vérification.','Vérification des catalogues…','Absent des catalogues','Cela ressemble à l’autre face de la bouteille.','Enregistrer comme','Ignorer / reprendre','L’autre face a déjà une photo. Elle ne sera pas remplacée.','Annuler','Aucun code produit. Photographiez la contre-étiquette ou saisissez le code.','Code existant conservé. La différence sera indiquée avant enregistrement.'],
 es:['Características y origen','Mi valoración, precio y notas','Texto de contraetiqueta','Repetir foto','Sustituir desde galería','Siguiente','Escanear código','Varios códigos distintos detectados','Elige el código del producto tras verificarlo.','Consultando catálogos…','No figura en los catálogos','Parece la otra cara de la botella.','Guardar como','Descartar / repetir','La otra cara ya tiene una foto. No se sustituirá.','Cancelar','No se detectó código de producto. Fotografía la contraetiqueta o escribe el código.','Se conserva el código anterior. Se mostrará la diferencia antes de guardar.'],
 it:['Caratteristiche e origine','La mia valutazione, prezzo e note','Testo retroetichetta','Ripeti foto','Sostituisci dalla galleria','Avanti','Scansiona codice','Trovati più codici diversi','Scegli il codice prodotto dopo la verifica.','Verifica dei cataloghi…','Non trovato nei cataloghi','Sembra l’altro lato della bottiglia.','Salva come','Scarta / ripeti','L’altro lato ha già una foto. Non verrà sostituita.','Annulla','Nessun codice prodotto. Fotografa la retroetichetta o inserisci il codice.','Codice esistente conservato. La differenza sarà mostrata prima del salvataggio.']
};
function guideCopy(key){return (guideCopybook[prefs.lang]||guideCopybook.ru)['info personal labelText retake replace next readCode choose verify checking notFound wrong move skipRetake occupied cancel noCode keepCode'.split(' ').indexOf(key)]}
function sideReview(f,scan=false){
 const sides=scan?scanSides(f):{front:f.photoRole==='front'&&f.photo?{photo:f.photo}:null,back:f.backPhoto?{photo:f.backPhoto}:null};
 return '<div class="side-review">'+['front','back'].map(side=>{
   const pic=sides[side]?.photo;
   return '<div><strong>'+e(labelText(side))+'</strong>'+(pic?'<img src="'+e(pic)+'" alt="'+e(labelText(side))+'" onerror="this.replaceWith(captureCopy(6))">'+(scan?'':btn(captureCopy(3),'guide-crop',side,'small')+btn(captureCopy(4),'guide-original',side,'quiet small')):'<small>'+captureCopy(5)+'</small>')+'</div>'
 }).join('')+'</div>'
}
function moveLegacyFront(){
 let f=readForm();if(!f.backPhoto||frontLabel(f)){toast(guideCopy('occupied'));return}
 if(f.photo&&!f.catalogPhoto)f.catalogPhoto=f.photo;
 delete f.frontPaper;f.photo=f.backPhoto;f.frontOriginal=f.backOriginal||f.photo;f.photoRole='front';f.frontText=f.backText||'';
 delete f.backOriginal;delete f.backPhoto;delete f.backRoleSuggestion;delete f.backRole;f.guideStep=0;renderForm()
}
function labelGuide(f){
 let n=Math.max(0,Math.min(3,Number(f.guideStep)||0)),steps=['front','back','code'],have=[!!f.photo,!!f.backPhoto,!!f.barcode],preview=n===0?f.photo:n===1?f.backPhoto:'';
 return '<div class="label-guide"><div class="guide-steps">'+steps.map((k,i)=>'<button type="button" class="small '+(n===i?'active':'')+'" data-act="guide-step" data-v="'+i+'" aria-pressed="'+(n===i)+'"><span class="guide-step-no">'+(have[i]?'✓':i+1)+'</span><span>'+e(labelText(k))+'</span></button>').join('')+'</div>'+
 (n<3?'<div class="guide-panel"><strong>'+e(labelText(steps[n]))+'</strong>'+
 (preview?'<img class="guide-preview photoPreview" src="'+e(preview)+'" alt="'+e(labelText(steps[n]))+'">':n===2&&f.barcode?'<p class="guide-code-value">'+e(f.barcode)+'</p>':'')+
 '<div class="row wrap">'+(n===2?btn(guideCopy('readCode'),'guide-code','','small'):btn(preview?guideCopy('retake'):labelText('camera'),'guide-photo','camera','small')+btn(preview?guideCopy('replace'):labelText('gallery'),'guide-photo','gallery','small'))+
 btn(have[n]?guideCopy('next'):labelText('skip'),'guide-next','','quiet small')+'</div>'+
 (n===0&&frontLabel(f)&&!paperReady(f)?btn(outlineText(),'guide-crop','front','small'):'')+
 (n===1&&f.backPhoto?btn(labelText('moveFront'),'label-move-front','','quiet small'):'')+'</div>':'<small>'+e(labelText('done'))+'</small>')+
 '<div id="progress-photo">'+(busy.photo?progressHTML('photo'):'')+'</div><div id="progress-back">'+(busy.back?progressHTML('back'):'')+'</div></div>';
}
let pendingLabelRole=null,formCodeChoice=null,formCaptureRun=0;
function installLabelPhoto(form,slot,target,pic,info){
 if(tab!=='form'||pendingForm!==form)return;
 readForm();let key=target==='front'?'photo':'backPhoto';
 form[key]=pic.photo;form[target+'Original']=pic.original||pic.photo;
 if(target==='front'){form.frontPaper=slot==='front'?pic.paper||'':'';delete form.labelArt;delete form.labelArtKey;delete form.artRetry}
 else form.backRole='back';
 if(target==='front'){
   form.photoRole='front';form.frontText=info.text||'';recordEvidence(form,'year',visualYear(form.frontText),'label');setYearFromLabel(form,visualYear(form.frontText));
 }else{
   if(!form.backText||form.backText===form._lastBackOCR)form.backText=info.text||'';
   form._lastBackOCR=info.text||'';
   let fields=backLabelFields(info.text||'',info.barcode);
   for(let [k,v] of Object.entries(fields))recordEvidence(form,k,v,'label');
   setYearFromLabel(form,fields.year);delete fields.year;
   for(let [k,v] of Object.entries(fields))if(!String(form[k]??"").trim())form[k]=v;
 }
 logLabel(target,'captured',form);
 const next=target==='front'?1:2;form.guideStep=target===slot?next:(slot==='front'?0:1);renderForm();
}
function renderRoleDecision(form,slot,target,pic,info){
 let key=target==='front'?'photo':'backPhoto',occupied=!!form[key];
 pendingLabelRole={form,slot,target,pic,info,run:formCaptureRun};
 sheet('<div class="sheet-grip"></div><h2>'+e(guideCopy('wrong'))+'</h2><p>'+e(labelText(slot))+' → '+e(labelText(target))+'</p>'+
 '<img class="guide-preview photoPreview" src="'+e(pic.photo)+'" alt="">'+
 (occupied?'<p class="smalltext">'+e(guideCopy('occupied'))+'</p>':'')+
 '<div class="row wrap">'+(occupied?'':btn(guideCopy('move')+': '+labelText(target),'label-role-move','','primary'))+btn(captureCopy(8),'label-role-keep','','small')+btn(guideCopy('skipRetake'),'label-role-skip','','small')+'</div>');
}
function resolveLabelRole(move){
 const c=pendingLabelRole;pendingLabelRole=null;closeSheet(true);
 if(!move||!c||tab!=='form'||pendingForm!==c.form||c.run!==formCaptureRun)return;
 if(c.form[c.target==='front'?'photo':'backPhoto']){toast(guideCopy('occupied'));return;}
 installLabelPhoto(c.form,c.slot,c.target,c.pic,c.info);
}
async function captureLabel(slot,cam,original=''){
 const form=readForm(),run=++formCaptureRun,key=slot==='front'?'photo':'back';pendingLabelRole=null;formCodeChoice=null;
 let pic=await getLabel(slot,key,cam,original);
 if(tab!=='form'||pendingForm!==form||run!==formCaptureRun||!pic.photo)return;
 let info={};if(!(original&&slot==='front'&&pic.original===original))try{info=await tracked('readBack',key,pic.photo)}catch(_){}
 if(tab!=='form'||pendingForm!==form||run!==formCaptureRun)return;
 let role=labelRole(info.text,info.barcode);
 if(original&&slot==='front'&&pic.original===original){
   form.frontOriginal=original;
   form.photo=pic.photo;form.frontPaper=pic.paper||'';form.guideStep=0;
   delete form.labelArt;delete form.labelArtKey;delete form.artRetry;
   renderForm();return
 }
 if(!original&&role!=='unknown'&&role!==slot){renderRoleDecision(form,slot,role,pic,info);return;}
 installLabelPhoto(form,slot,slot,pic,info);
}
function normalizedScannedCodes(r){
 const seen=new Set(),rows=Array.isArray(r?.codes)?r.codes.slice():[];
 if(r?.barcode)rows.push({barcode:r.barcode,codeType:r.codeType});
 return rows.flatMap(x=>{let code=String(b.normalizeCode(x.barcode)||''),key=code.padStart(14,'0');if(!code||seen.has(key))return [];seen.add(key);return [{...x,barcode:code}]});
}
async function codeCatalogueLabel(c){
 let rows=[];
 try{rows=await call('search','lenta',c.barcode,50);rows=rows.filter(x=>!prefs.store||String(x.shop)===String(prefs.store))}catch(_){}
 try{let other=await call('search','',c.barcode,50);rows.push(...other.filter(x=>x.source!=='lenta'||!prefs.store||String(x.shop)===String(prefs.store)))}catch(_){}
 if(!rows.length)try{let r=await call('barcode',c.barcode);if(r.name)rows=[r]}catch(_){}
 return [...new Set(rows.map(r=>r.name).filter(Boolean))].slice(0,3).join(' / ')||guideCopy('notFound');
}
function formIdentity(f,code,same,fresh){
 if(!frontLabel(f)&&!f.backPhoto||codeKey(code)&&codeKey(code)===codeKey(f.barcode))return same();
 const run=formCaptureRun;
 sheet('<h2>'+captureCopy(0)+'</h2><div class="row wrap">'+btn(captureCopy(1),'draft-same','','primary')+btn(captureCopy(2),'draft-new')+btn(guideCopy('cancel'),'close-sheet','','quiet')+'</div>');
 for(const choice of ['same','new'])$('#overlay [data-act=draft-'+choice+']').onclick=()=>{
    if(tab!=='form'||f!==pendingForm||run!==formCaptureRun)return;
    closeSheet(true);if(choice==='same')same();else{formCaptureRun++;fresh()}
 }
}
function installFormCode(f,c,approved=false){
 if(!approved&&c?.barcode&&pendingForm===f&&tab==='form'){
    readForm();return formIdentity(f,c.barcode,()=>installFormCode(f,c,true),()=>makeForm({barcode:c.barcode,codeType:c.codeType}))
 }
 if(tab!=='form'||pendingForm!==f)return;
 readForm();if(c?.barcode){recordEvidence(f,'barcode',c.barcode,'label');
 if(!f.barcode){f.barcode=c.barcode;f.fieldSources={...(f.fieldSources||{}),barcode:'label'}}
 else if(conflictNorm('barcode',f.barcode)!==conflictNorm('barcode',c.barcode)){f.fieldSources={...(f.fieldSources||{}),barcode:'manual'};toast(guideCopy('keepCode'))}
 f.codeType=c.codeType;f.guideStep=3;
 }else{toast(guideCopy('noCode'));f.guideStep=1;}
 renderForm();if(c?.barcode&&f.barcode&&!f.uid)scheduleManualLookup('barcode');
}
async function guideCode(){
 const f=readForm(),run=++formCaptureRun;pendingLabelRole=null;formCodeChoice=null;
 let r=await tracked('scanBarcode','photo',prefs.lang||'ru');
 if(tab!=='form'||pendingForm!==f||formCaptureRun!==run)return;
 if(r.fallback)return scannerFallback(r.fallback,true);
 let codes=normalizedScannedCodes(r);
 if(codes.length<2){installFormCode(f,codes[0]);return;}
 const c={form:f,run,codes};formCodeChoice=c;
 sheet('<div class="sheet-grip"></div><div id="form-code-choices">'+codeChoiceHTML(codes,'guide-choose-code')+'</div>'+btn(guideCopy('cancel'),'close-sheet','','quiet small'));
 for(let item of codes){
   let label=await codeCatalogueLabel(item);
   if(tab!=='form'||pendingForm!==f||formCodeChoice!==c||formCaptureRun!==run||!$('#form-code-choices'))return;
   item.label=label;$('#form-code-choices').innerHTML=codeChoiceHTML(codes,'guide-choose-code');
 }
}
function chooseFormCode(i){const c=formCodeChoice;formCodeChoice=null;closeSheet(true);if(c&&c.run===formCaptureRun&&c.codes[i])installFormCode(c.form,c.codes[i]);}

const databases=[
 ['roskachestvo','Винный гид России','Официальные оценки, названия, штрихкоды, фото и карточки.','Бесплатный официальный API; активная ссылка на Роскачество обязательна.','https://rskrf.ru/about/dev/','https://rskrf.ru/vgr/vino/','network'],
 ['xwines','X-Wines','100 646 вин: сорта винограда, регионы, кислотность, насыщенность.','CC0-1.0; ссылка на исследование авторов; справочник 2022 года.','https://github.com/rogerioxavier/X-Wines','https://doi.org/10.3390/bdcc7010020','network'],
 ['lwin','LWIN','184 842 идентификатора из открытой выгрузки Open Wine Atlas на основе LWIN; полный официальный XLSX можно импортировать.','CC BY 4.0: LWIN by Liv-ex, адаптация Open Wine Atlas от 21.10.2026. Сохранены названия и коды; исключены неразмещённые позиции, спиртные напитки и архивные коды.','https://www.liv-ex.com/lwin-creative-commons-licence/','https://github.com/doma17-wc/open-wine-atlas','network'],
 ['winesensed','WineSensed','Онлайн-поиск по распознанному названию; фотографии не отправляются. Доступность исследовательского сервиса не гарантируется.','CC BY-NC-ND 4.0: только личное некоммерческое использование; не передавать переработанный индекс.','https://creativecommons.org/licenses/by-nc-nd/4.0/','https://thoranna.github.io/learning_to_taste/','online'],
 ['openfoodfacts','Open Food Facts','Справочник штрихкодов; поиск онлайн по EAN и собственный импорт CSV.','ODbL для базы; изображения CC BY-SA. Локальный кэш хранится отдельно.','https://openfoodfacts.github.io/openfoodfacts-server/api/','https://world.openfoodfacts.org/data','manual']
];
function installedVersion(){try{return String(b.appVersion()||'').trim()||'\u2014'}catch(_){return '\u2014'}}
let checkingRelease=false,manualReleaseResult=null;
function manualReleaseURL(r){return r&&r.status==='available'&&/^\d{1,6}\.\d{1,6}\.\d{1,6}$/.test(r.version||'')&&r.releaseUrl==='https://github.com/sirdimitry/terroir/releases/tag/v'+r.version?r.releaseUrl:''}
function updateCheckHTML(){const r=manualReleaseResult;let notice=checkingRelease?'<p class="smalltext">\u041f\u0440\u043e\u0432\u0435\u0440\u044f\u044e GitHub\u2026</p>':r?.status==='current'?'<p class="smalltext update-current">\u0423\u0441\u0442\u0430\u043d\u043e\u0432\u043b\u0435\u043d\u0430 \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u044f\u044f \u0432\u0435\u0440\u0441\u0438\u044f.</p>':manualReleaseURL(r)?'<p class="smalltext update-current"><span>\u0414\u043e\u0441\u0442\u0443\u043f\u043d\u0430 \u0432\u0435\u0440\u0441\u0438\u044f</span> <strong>'+e(r.version)+'</strong></p>'+btn('\u0420\u0435\u043b\u0438\u0437\u044b GitHub \u2197','manual-release-open','','small update-open'):r?.status==='error'?'<p class="smalltext update-error">\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u0440\u043e\u0432\u0435\u0440\u0438\u0442\u044c \u043e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u044f. \u041f\u0440\u043e\u0432\u0435\u0440\u044c \u043f\u043e\u0434\u043a\u043b\u044e\u0447\u0435\u043d\u0438\u0435 \u043a \u0438\u043d\u0442\u0435\u0440\u043d\u0435\u0442\u0443.</p>':'';return '<button type="button" class="small update-check-button" data-act="check-update" '+(checkingRelease?'disabled aria-busy="true"':'')+'>\u041f\u0440\u043e\u0432\u0435\u0440\u0438\u0442\u044c \u043e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u044f</button><div id="update-check-status" role="status" aria-live="polite">'+notice+'</div>'}
function paintUpdateCheck(){const el=$('#manual-update');if(!el)return;el.innerHTML=updateCheckHTML();syncActionFeedback()}
async function checkUpdates(){if(checkingRelease)return;checkingRelease=true;manualReleaseResult=null;actionFeedback('check-update','busy');paintUpdateCheck();try{const r=await call('checkRelease');if(r?.status==='current'&&r.version===installedVersion())manualReleaseResult=r;else if(manualReleaseURL(r)){manualReleaseResult=r;window.nativeReleaseAvailable(r)}else manualReleaseResult={status:'error'}}catch(_){manualReleaseResult={status:'error'}}finally{checkingRelease=false;actionFeedback('check-update',manualReleaseResult?.status==='error'?'error':'success');paintUpdateCheck()}}
function scannerFallback(mode,form){
 if(mode==='photo')return form?captureLabel('back',true):scanPhoto(true,'back');
 let input=$(form?'#f-barcode':'#barcode');
 if(input){input.scrollIntoView({block:'center'});input.focus()}
}
function reportText(n){
 const copy={
 ru:['Сообщить об ошибке','Описание проблемы','Получатель письма (необязательно)','Время ошибки','ZIP содержит описание, версию, модель, Android и журнал действий за последние 24 ч без фото и кодов. Отправку подтверждаешь ты.','Просмотр журнала','Открыть письмо с ZIP','Сохранить ZIP','Удалить архивы приложения','Не удалось выполнить действие. Проверь адрес или сохрани ZIP.','Очистить журнал и архивы','Удалить?','Готово','Поделиться ZIP','Очистить описание'],
 en:['Report a bug','What happened?','Email recipient (optional)','Time of issue','ZIP includes your description, version, model, Android and up to 24 h of events without photos or codes. You confirm sending.','Preview log','Compose email with ZIP','Save ZIP','Delete app archives','Action failed. Check the address or save the ZIP.','Clear log and archives','Delete?','Done','Share ZIP','Clear description'],
 fr:['Signaler un bug','Description','Destinataire (facultatif)','Heure du problème','ZIP avec description, version, modèle, Android et journal des dernières 24 h sans photos ni codes. Vous confirmez l’envoi.','Voir le journal','Préparer le courriel avec ZIP','Enregistrer le ZIP','Supprimer les archives locales','Échec. Vérifiez l’adresse ou enregistrez le ZIP.','Effacer journal et archives','Supprimer ?','Terminé','Partager le ZIP','Effacer la description'],
 es:['Informar de un error','Descripción','Destinatario (opcional)','Hora del error','El ZIP incluye descripción, versión, modelo, Android y registro de las últimas 24 h sin fotos ni códigos. Tú confirmas el envío.','Ver registro','Preparar correo con ZIP','Guardar ZIP','Eliminar archivos locales','Error. Revisa la dirección o guarda el ZIP.','Borrar registro y archivos','¿Eliminar?','Listo','Compartir ZIP','Borrar descripción'],
 it:['Segnala un errore','Descrizione','Destinatario (facoltativo)','Ora dell’errore','Lo ZIP include descrizione, versione, modello, Android e registro delle ultime 24 ore senza foto o codici. Confermi tu l’invio.','Vedi registro','Prepara email con ZIP','Salva ZIP','Elimina archivi locali','Errore. Verifica l’indirizzo o salva lo ZIP.','Cancella registro e archivi','Eliminare?','Fatto','Condividi ZIP','Cancella descrizione']
 };
 return (copy[prefs.lang]||copy.en)[n]
}
function openReport(){
 const d=JSON.parse(b.reportDraft()),t=reportText;
 b.traceUi('report','');
 let dt=new Date(d.text?d.time:Date.now());
 sheet('<div class="sheet-grip"></div><h2>'+t(0)+'</h2><label for="bug-text">'+t(1)+'</label><textarea id="bug-text" maxlength="4000"></textarea><label for="bug-time">'+t(3)+'</label><input id="bug-time" type="datetime-local" required><label for="bug-email">'+t(2)+'</label><input type="email" id="bug-email" maxlength="254" autocomplete="off"><p class="smalltext">'+t(4)+'</p><div class="row wrap">'+btn(t(5),'report-preview','','small')+btn(t(13),'report-share','','primary small')+btn(t(7),'report-save','','small')+btn(t(6),'report-send','','small')+'</div><pre hidden id="bug-preview" style="white-space:pre-wrap;overflow-wrap:anywhere;max-height:30vh;overflow:auto;font-size:12px" tabindex="0"></pre><div class="row wrap">'+btn(t(14),'report-reset','','quiet small')+btn(t(8),'report-delete','','quiet small')+btn(t(10),'report-clear','','danger small')+btn(guideCopy('cancel'),'close-sheet','','quiet small')+'</div><div role="status" id="bug-state"></div>');
 $('#bug-text').value=d.text;$('#bug-email').value=d.email;
 $('#bug-time').value=new Date(dt-dt.getTimezoneOffset()*60000).toISOString().slice(0,16);
 for(let id of ['#bug-text','#bug-time','#bug-email'])$(id).oninput=saveReport;
}
function saveReport(){
 let time=new Date($('#bug-time').value).getTime();
 return b.draftReport($('#bug-email').value.trim(),$('#bug-text').value,time||Date.now())
}
async function reportAction(op){
 let state=$('#bug-state'),preview=$('#bug-preview'),time=$('#bug-time'),email=$('#bug-email');
 if(op==='reset'){$('#bug-text').value='';saveReport();openReport();return}
 if(!time.reportValidity()||!saveReport())return;
 if(op==='send'&&(!email.value.trim()||!email.checkValidity())){email.focus();state.textContent=reportText(9);return}
 if(['delete','clear'].includes(op)&&!window.confirm(reportText(11)))return;
 let result=await call('report',op,new Date(time.value).getTime());
 if(result==='error'){state.textContent=reportText(9);return}
 if(op==='preview'){preview.hidden=false;preview.textContent=result;preview.focus()}
 if(op==='clear'){preview.hidden=true;preview.textContent=''}
 state.textContent=reportText(12)
}

function renderSettings(animate=true){show(btn('← Назад','back','','quiet')+headline('Настройки')+'<div class="setRow"><strong>Язык интерфейса</strong><button class="small" data-act="language">'+(typeof langNames!=="undefined"?langNames[prefs.lang]||"Русский":"Русский")+'　⌄</button></div><div class="setRow"><strong>Анимации интерфейса</strong>'+btn(prefs.reduced?'Выключены':'Включены','motion','','small '+(!prefs.reduced?'active':''))+'</div><div class="setRow"><strong>Поиск по фото этикетки (экспериментально)</strong>'+btn(prefs.labelPhoto?'Включён':'Выключен','photo-mode','','small '+(prefs.labelPhoto?'active':''))+'</div><button class="github-profile" data-act="bug"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true"><rect x="6" y="6" width="12" height="15" rx="6"/><path d="M9 7 6 3M15 7l3-4M2 9l4 2h12l4-2M2 14h4m12 0h4M2 20l5-3m10 0 5 3M12 11v10"/></svg><strong>'+e(reportText(0))+'</strong></button><button class="github-profile"  data-act="github-profile" aria-label="GitHub sirdimitry"><img src="github-mark.svg" alt="GitHub"><span><strong>sirdimitry</strong><small>Профиль автора на GitHub</small></span><span class="github-arrow">↗</span></button><div id="app-version" class="app-version"><span>Версия приложения</span><strong>'+e(installedVersion())+'</strong></div><div id="manual-update" class="manual-update">'+updateCheckHTML()+'</div><div class="setRow"><strong>Базы данных</strong><span class="eyebrow">ЛОКАЛЬНО</span></div><p class="smalltext">Обновление и удаление справочников не затрагивает твою полку. Источники хранятся отдельно, без аккаунта.</p>'+databases.map(([s,n,desc,license,lurl,source,mode],i)=>{let a=stats[s];return '<div class="db" data-db="'+s+'"><div class="row between"><span class="eyebrow">0'+(i+1)+' / СПРАВОЧНИК</span><span class="tag">'+(mode==='online'?'Онлайн':a?'Загружен':'Не загружен')+'</span></div><h3 style="margin-top:8px">'+n+'</h3><div class="desc">'+desc+'</div><div class="license">'+license+'</div><div class="smalltext">'+(a?Number(a.count).toLocaleString('ru-RU')+' записей · '+size(a.bytes)+'<br>Обновлено: '+dt(a.updated):(mode==='online'?'Не занимает место на телефоне':'Локальных данных нет'))+'</div><div id="progress-'+s+'">'+progressHTML(s)+'</div><div class="rule"></div><div class="actions"><button class="small primary" data-act="db-load" data-v="'+s+'" data-dbaction '+(busy[s]?'disabled':'')+'>'+(mode==='online'?'Открыть источник':mode==='manual'?'Скачать с сайта':a?'Обновить':'Загрузить')+'</button><button class="small" data-act="db-import" data-v="'+s+'" data-dbaction '+(busy[s]?'disabled':'')+'>Импорт файла</button>'+(a?'<button class="small danger" data-act="db-delete" data-v="'+s+'" data-dbaction '+(busy[s]?'disabled':'')+'>Удалить</button>':'')+'</div><div class="row wrap">'+btn('Лицензия','db-license',i,'quiet small')+btn('Источник','db-source',i,'quiet small')+'</div></div>'}).join('')+'<div class="db"><h3>Лента</h3><p class="smalltext">Каталог выбранного магазина через общедоступный интерфейс. Не связан с Лентой; цены и остатки могут измениться.</p><div>'+e(prefs.address)+'</div><div class="rule"></div>'+btn('Выбрать магазин','stores','','small')+' '+btn('Очистить кэш','db-delete','lenta','small danger')+'</div>',animate)}
async function refreshStats(){stats=await call('status');if(tab==='settings')renderSettings(false)}
async function dbAction(s,act){try{if(act==='delete'){if(!confirm('Удалить только локальный справочник? Личная полка останется.'))return;stats=await call('deleteSource',s);}else if(act==='import'){if(s==='winesensed'){toast('WineSensed используется онлайн.');return}stats=await tracked('pickDb',s,s);}else{let entry=databases.find(x=>x[0]===s);if(entry[6]==='manual'||entry[6]==='online'){b.openLink(entry[5]);return}if(s==='winesensed'&&!confirm('Загрузить ~126 МБ метаданных для личного некоммерческого использования?'))return;stats=await tracked('download',s,s)}if(tab==='settings')renderSettings(false);toast('Справочники обновлены')}catch(ex){if(ex.message!=='Отменено'){dbProgress[s]={error:true,text:captureCopy(7)};toast(captureCopy(7))}if(tab==='settings')renderSettings(false)}}
function loadLenta(shop){if(lentaPending)return lentaPending;let op=tracked('lente','lenta',String(shop));lentaPending=op;op.then(()=>{if(lentaPending===op)lentaPending=null},()=>{if(lentaPending===op)lentaPending=null});return op}
async function switchStore(s){if(storeSwitching)return;storeSwitching=true;try{if(String(s.id)===String(prefs.store)){setTab('catalog');return}if(lentaPending)try{await lentaPending}catch(_){};stats=await loadLenta(s.id);prefs.store=String(s.id);prefs.address=s.cityName+' · '+s.address;storeQuery=s.cityName;selectedCity=s.cityName;catalogState=null;catalogRefreshError='';catalogRun++;scanRun++;scanSnapshot=null;visualSnapshot=null;searchResult=null;searchRun++;savePrefs();setTab('catalog');syncShelfPrices();toast('Каталог обновлён')}catch(ex){toast('Новый магазин не загружен. Текущий каталог сохранён.');if(tab==='stores')fillStores()}finally{storeSwitching=false}}
async function refreshLenta(forShelf=false,automatic=false){if(!/^\d+$/.test(String(prefs.store))){if(!automatic)toast('Сначала выбери магазин');return}if(storeSwitching||lentaPending)return;const action=forShelf?'refresh-shelf':'refresh-cat',shop=String(prefs.store);if(!automatic)actionFeedback(action,'busy');try{stats=await loadLenta(shop);if(shop!==String(prefs.store))return;catalogRefreshError='';refreshFreshness();if(shelfPriceWorking)await shelfPriceWorking;const matched=await syncShelfPrices();if(prefs.pendingCatalog===shop){delete prefs.pendingCatalog;delete prefs.pendingCatalogShelf;savePrefs()}if(tab==='shelf')renderShelf();if(catalogState||tab==='catalog')await fillCatalog(catalogState?.query??catalogQuery);if(!automatic){actionFeedback(action,matched?'success':'error');toast(matched?'Каталог обновлён':catalogText('oldPrice'),matched?'success':'error')}}catch(ex){catalogRefreshError=String(ex.message||catalogText('searchError'));prefs.pendingCatalog=shop;prefs.pendingCatalogShelf=!!forShelf;savePrefs();refreshFreshness();if(tab==='shelf')renderShelf();if(!automatic){actionFeedback(action,'error');toast(catalogRefreshError,'error')}}}
let detailRun=0,matchTarget=null;
function detailTarget(){return {record:current,uid:current?.uid||'',source:current?.source||'',id:current?.id||'',shop:String(prefs.store),generation:navigationGeneration,run:++detailRun}}
function detailStill(t){return !!(t&&tab==='detail'&&current===t.record&&String(current?.uid||'')===String(t.uid)&&String(current?.source||'')===String(t.source)&&String(current?.id||'')===String(t.id)&&String(prefs.store)===t.shop&&navigationGeneration===t.generation&&detailRun===t.run)}
const syncWords={
 ru:{button:'Сверить с каталогами',heading:'Сверка с каталогами',checking:'Проверяем справочники…',complete:'Проверка завершена',partial:'Некоторые источники недоступны',none:'Точного совпадения не найдено. Личные данные сохранены.',exact:'Точное совпадение',possible:'Проверь совпадение',conflict:'Другой вариант — не применяется',image:'Фото каталога',archive:'Мои оригиналы',front:'Передняя этикетка — оригинал',back:'Оборотная этикетка — оригинал',confirm:'Подтверди, что это та же бутылка, производитель, год и объём. Недостающие поля будут дополнены. Личные и отличающиеся данные сохранятся.',applied:'Данные сверены',unlink:'Снять связь с Лентой',diff:'Расхождения (не заменены)',price:'Цена Ленты'},
 en:{button:'Check catalogs',heading:'Catalog check',checking:'Checking catalogs…',complete:'Check complete',partial:'Some sources are unavailable',none:'No exact match. Your data was kept.',exact:'Exact match',possible:'Review match',conflict:'Different variant — not applied',image:'Catalog photo',archive:'My originals',front:'Front label — original',back:'Back label — original',confirm:'Confirm the same bottle, producer, vintage and size. Missing fields are filled; personal and differing data are kept.',applied:'Data checked',unlink:'Unlink Lenta',diff:'Differences (not replaced)',price:'Lenta price'},
 fr:{button:'Vérifier les catalogues',heading:'Vérification des catalogues',checking:'Vérification…',complete:'Vérification terminée',partial:'Certaines sources sont indisponibles',none:'Aucune correspondance exacte. Vos données sont conservées.',exact:'Correspondance exacte',possible:'Vérifier la correspondance',conflict:'Variante différente — non appliquée',image:'Photo du catalogue',archive:'Mes originaux',front:'Étiquette avant — original',back:'Contre-étiquette — original',confirm:'Confirmez la même bouteille, le producteur, le millésime et le volume. Les champs manquants seront complétés ; les autres données sont conservées.',applied:'Données vérifiées',unlink:'Dissocier Lenta',diff:'Différences (non remplacées)',price:'Prix Lenta'},
 es:{button:'Consultar catálogos',heading:'Consulta de catálogos',checking:'Consultando…',complete:'Consulta finalizada',partial:'Algunas fuentes no están disponibles',none:'Sin coincidencia exacta. Se conservan tus datos.',exact:'Coincidencia exacta',possible:'Revisar coincidencia',conflict:'Variante diferente — no aplicada',image:'Foto del catálogo',archive:'Mis originales',front:'Etiqueta frontal — original',back:'Contraetiqueta — original',confirm:'Confirma la misma botella, productor, cosecha y volumen. Se completarán los campos vacíos sin sustituir otros datos.',applied:'Datos revisados',unlink:'Desvincular Lenta',diff:'Diferencias (no sustituidas)',price:'Precio Lenta'},
 it:{button:'Verifica cataloghi',heading:'Verifica dei cataloghi',checking:'Verifica…',complete:'Verifica completata',partial:'Alcune fonti non sono disponibili',none:'Nessuna corrispondenza esatta. I tuoi dati sono conservati.',exact:'Corrispondenza esatta',possible:'Verifica corrispondenza',conflict:'Variante diversa — non applicata',image:'Foto del catalogo',archive:'I miei originali',front:'Etichetta anteriore — originale',back:'Retroetichetta — originale',confirm:'Conferma la stessa bottiglia, produttore, annata e volume. I campi mancanti saranno completati; gli altri dati restano.',applied:'Dati verificati',unlink:'Scollega Lenta',diff:'Differenze (non sostituite)',price:'Prezzo Lenta'}
};
function syncText(k){return (syncWords[prefs.lang]||syncWords.ru)[k]||syncWords.ru[k]||k}
function catalogGrade(base,row){
 if(!row||!row.name||!row.source||!Object.prototype.hasOwnProperty.call(catalogueRanks,row.source))return '';
 if(row.source==='lenta'&&String(row.shop)!==String(prefs.store))return '';
 const sameSku=row.source==='lenta'&&String(row.id||'')!==''&&String(base.linked?.id||(base.source==='lenta'?base.id:''))===String(row.id);
 const sameID=row.source===base.source&&String(base.id||'')!==''&&String(base.id)===String(row.id);
 const code=codeKey(base.barcode),other=codeKey(row.barcode),sameCode=!!code&&code===other;
 if(sameSku||sameID||sameCode)return catalogueCompatible(base,row)?'exact':'conflict';
 if(!catalogueCompatible(base,row))return '';
 const a=wineCore(shownName(base)),bcore=wineCore(shownName(row));
 if(a.length>=2&&bcore.length>=2&&(a.every(k=>bcore.includes(k))||bcore.every(k=>a.includes(k))))return 'possible';
 return '';
}
async function collectCatalogues(base,target){
 const rows=new Map(),status={};const code=codeKey(base.barcode)?String(base.barcode):'',name=String(base.name||'').trim().slice(0,160);
 const short=name.replace(/^\u0412\u0438\u043d\u043e\s+/i,'').split(/\s+/).slice(0,3).join(' ');
 for(const source of ['lenta','roskachestvo','xwines','lwin','openfoodfacts','winesensed']){
  if(!detailStill(target))return null;
  let partial=false,found=[];
  if(source==='lenta'&&!target.shop){status[source]={count:0,partial:true};continue}
  try{
   if(source==='lenta'&&base.linked?.id)try{found.push(...await call('lentaSku',target.shop,String(base.linked.id)))}catch(_){partial=true}
   if(source==='winesensed'){
     if(name.length>=3)found.push(...await call('wineSensed',name));else partial=true;
   }else{
     if(code){found.push(...await call('search',source,code,80));
      if(source==='openfoodfacts')try{const remote=await call('barcode',code);if(remote?.name)found.push(remote)}catch(_){partial=true}
     }
     if(!found.some(r=>catalogGrade(base,r)==='exact')&&name){
      found.push(...await call('search',source,name,80));
      if(short&&short!==name&&!found.some(r=>catalogGrade(base,r)))found.push(...await call('search',source,short,80));
     }
   }
  }catch(_){partial=true}
  if(!detailStill(target))return null;
  // Lenta's list description is normally a loyalty-price note, not a wine description.
  // Read only an exact product page; never use its unscoped price.
  const sourceExacts=[...new Map(found.filter(r=>catalogGrade(base,r)==='exact').map(r=>[String(r.id),r])).values()];
  if(source==='lenta'&&sourceExacts.length===1&&typeof b.lentaDetail==='function'){
   const row=sourceExacts[0];
   if(!row.description||lentaPriceNote(row.description))try{
    const detail=await call('lentaDetail',String(row.id),String(row.link||''));
    if(!detailStill(target))return null;
    if(detail?.id===String(row.id)&&catalogueCompatible(base,detail)){
     const note=lentaPriceNote(row.description)?row.description:'';
     if(note)row.priceNote=note;
     for(const k of ['description','brand','grapes','country','region','kind','abv','sweetness','pairing','photo'])if(String(detail[k]??'').trim())row[k]=detail[k];
    }
   }catch(_){partial=true}
  }
  if(source==='roskachestvo'&&sourceExacts.length===1&&!sourceExacts[0].description&&/^\d+$/.test(String(sourceExacts[0].id)))try{
   const row=sourceExacts[0],detail=await call('detail',String(row.id));if(!detailStill(target))return null;
   if(String(detail?.id)===String(row.id)&&catalogueCompatible(base,detail))for(const k of ['description','brand','grapes','country','region','photo'])if(String(detail[k]??'').trim())row[k]=detail[k];
  }catch(_){partial=true}
  for(const row of found){if(catalogGrade(base,row)&&row.id!=null)rows.set(row.source+':'+row.id,row)}
  const count=[...rows.values()].filter(r=>r.source===source).length;
  status[source]={count,partial:partial||(!count&&!stats[source]&&source!=='winesensed'&&source!=='openfoodfacts')};
 }
 return {rows:[...rows.values()].sort((a,b)=>(catalogueRanks[a.source]??9)-(catalogueRanks[b.source]??9)),status};
}
const catalogFields=enrichmentFields.filter(k=>k!=='photo');
function catalogValueKey(k,value){return conflictNorm(k,value)||compactName(value)}
function catalogDifferences(base,row){
 return catalogFields.concat('name').filter(k=>String(base[k]??'').trim()&&String(row[k]??'').trim()&&catalogValueKey(k,base[k])!==catalogValueKey(k,row[k]));
}
function applyCatalogueRows(base,rows,manualChoice=false){
 const accepted=rows.filter(row=>catalogGrade(base,row)==='exact'||(manualChoice&&catalogGrade(base,row)==='possible'));
 if(!accepted.length)return false;
 const before=JSON.stringify(base);
 const priority=accepted.slice().sort((a,b)=>(catalogueRanks[a.source]??9)-(catalogueRanks[b.source]??9));
 const storeRows=priority.filter(x=>x.source==='lenta'&&String(x.shop)===String(prefs.store));
 const store=storeRows.length===1?storeRows[0]:null;
 // Exact Lenta is preferred; other sources fill gaps only when agreeing.
 for(const k of catalogFields){
  const values=priority.filter(x=>String(x[k]??'').trim()&&!(k==='description'&&lentaPriceNote(x[k]))&&(k!=='year'||uniqueCatalogYear(x.year))&&(k!=='barcode'||codeKey(x.barcode)));
  for(const x of values)recordEvidence(base,k,x[k],x.source);
  const preferred=store&&values.includes(store)?store:null;
  const candidate=preferred||(k==='description'?values[0]:((new Set(values.map(x=>catalogValueKey(k,x[k]))).size===1)?values[0]:null));
  if(!candidate)continue;
  const prevSource=base.fieldSources?.[k];
  const mayUpdateDescription=k==='description'&&preferred&&Object.prototype.hasOwnProperty.call(catalogueRanks,prevSource||base.source||'')&&prevSource!=='manual'&&prevSource!=='label';
  if(((!String(base[k]??'').trim()||k==='description'&&lentaPriceNote(base[k]))&&prevSource!=='manual')||mayUpdateDescription){
   base[k]=candidate[k];base.fieldSources={...(base.fieldSources||{}),[k]:candidate.source};
  }
 }
 if(store){
  const old=base.linked;linkLenta(base,store);
  if(!money(base.linked.price)&&old&&String(old.shop)===String(base.linked.shop)&&String(old.id)===String(base.linked.id)&&money(old.price)){
   base.linked.price=old.price;base.linked.seen=old.seen;base.linked.unconfirmed=true;
  }
 }
 const images=priority.map(row=>({row,url:catalogueSafePhoto(row.source,row.id,row.catalogPhoto||row.photo)})).filter(x=>x.url&&(x.row.source!=='lenta'||store&&String(store.id)===String(x.row.id)));
 if(images.length){
  const best=images[0],sameRank=images.filter(x=>x.row.source===best.row.source);
  if(new Set(sameRank.map(x=>x.url)).size===1&&best.row.source!=='lenta')base.catalogMatch={source:best.row.source,id:String(best.row.id),url:best.url,identity:catalogueIdentity(base)};
 }
 return JSON.stringify(base)!==before
}
function syncFieldLabel(k){
 const labels={name:'Название',brand:'Производитель',grapes:'Сорт',country:'Страна',region:'Регион',year:'Урожай',volume:'Объём',kind:'Тип',abv:'Крепость',sweetness:'Сладость',body:'Насыщенность',acidity:'Кислотность',pairing:'Сочетания с едой',elaborate:'Состав',description:'Описание',barcode:'Штрихкод'};
 const value=labels[k]||k;return typeof T==='function'?T(value):value
}
function paintCatalogueMatches(target,result){
 if(!detailStill(target)||!$('#detail-extra'))return;
 const counts=Object.entries(result.status).map(([source,r])=>e(sourceNames[source]||source)+': '+(r.partial?'—':r.count)).join(' · ');
 const partial=Object.values(result.status).some(r=>r.partial);
 const base=target.record;matchTarget=target;matchRecords=result.rows;
 $('#detail-extra').innerHTML='<div class="rule"></div><h3>'+e(syncText('heading'))+'</h3><p class="smalltext">'+e(syncText(partial?'partial':'complete'))+'<br>'+counts+'</p>'+
 (result.rows.length?result.rows.map((row,i)=>{
  const grade=catalogGrade(base,row);if(!grade)return '';
  const diffs=catalogDifferences(base,row),action=grade==='conflict'?' disabled':' data-act="confirm-match" data-v="'+i+'"';
  const difference=diffs.length?'<small>'+e(syncText('diff'))+': '+diffs.map(k=>e(syncFieldLabel(k))+': '+e(String(base[k]).slice(0,100))+' → '+e(String(row[k]).slice(0,100))).join('; ')+'</small>':'';
  return '<button class="item catalog-match"'+action+'>'+pic(row)+'<div class="text"><strong>'+e(row.name)+'</strong><small>'+e([sourceNames[row.source]||row.source,row.year,row.volume,syncText(grade)].filter(Boolean).join(' · '))+'</small>'+difference+'</div>'+(row.source==='lenta'&&money(row.price)?'<div class="cost">'+e(money(row.price))+'</div>':'')+'</button>';
 }).join(''):'<p>'+e(syncText('none'))+'</p>')+(base.linked?btn(syncText('unlink'),'unlink','','small danger'):'');
}
async function compare(){
 if(tab!=='detail'||!current?.uid)return;
 const t=detailTarget(),base=t.record,identity=catalogueIdentity(base);matchTarget=null;matchRecords=[];
 const extra=$('#detail-extra');if(extra)extra.innerHTML='<div class="notice" role="status">'+e(syncText('checking'))+'</div>';
 try{
  let stale=false;
  if(t.shop&&(!stats.lenta?.updated||Date.now()-Number(stats.lenta.updated)>30*60000||catalogRefreshError)){
   try{const updated=await loadLenta(t.shop);if(!detailStill(t))return;stats=updated;catalogRefreshError=''}
   catch(_){if(!detailStill(t))return;stale=true;catalogRefreshError=syncText('partial')}
  }
  const result=await collectCatalogues(base,t);
  if(!result||!detailStill(t)||catalogueIdentity(base)!==identity)return;
  let changed=applyCatalogueRows(base,result.rows);
  if(stale){result.status.lenta.partial=true;if(sameStore(base)&&base.linked.price&&!base.linked.unconfirmed){base.linked.unconfirmed=true;changed=true}}
  if(changed){save();renderDetail()}
  paintCatalogueMatches(t,result);ensureCatalogueImage(base,true);
 }catch(_){if(detailStill(t)&&$('#detail-extra'))$('#detail-extra').innerHTML='<div class="notice">'+e(syncText('partial'))+'</div>'}
}
function originalArchive(o){
 const refs=[['front',o.frontOriginal],['back',o.backOriginal]].filter(([side,url])=>localCataloguePhoto(url)&&url!==(side==='front'?o.photo:o.backPhoto));
 if(!refs.length)return '';
 return '<details class="quiet-details"><summary>'+e(syncText('archive'))+'</summary>'+refs.map(([side,url])=>'<p class="smalltext">'+e(syncText(side))+'</p><img class="photoPreview" loading="lazy" src="'+e(url)+'" alt="'+e(syncText(side))+'">').join('')+'</details>'
}
function addMenu(){show(btn('← Назад','back','','quiet')+headline('Добавить бутылку')+'<div class="rule"></div>'+[['Сканер штрихкода','add-scan'],['Из каталога Ленты','add-catalog'],['Из справочников','add-search'],['Вручную','add-manual']].map(([n,a])=>'<p>'+btn(n,a,'','primary')+'</p>').join(''))}
function render(){switch(tab){case'shelf':return renderShelf();case'catalog':return renderCatalog();case'taste':return renderTaste();case'scan':return renderScan();case'settings':renderSettings();refreshStats().catch(()=>{});break;case'stores':return renderStores();case'search':return renderSearch();case'detail':return renderDetail();case'form':return renderForm();case'add':addMenu();break}}
document.addEventListener('input',ev=>{if(tab==='form'&&['f-name','f-barcode'].includes(ev.target.id))scheduleManualLookup(ev.target.id.slice(2));if(ev.target.id==='scanQuery')scanData.text=ev.target.value;if(ev.target.id==='barcode'){if(scanData.photo&&scanData.photoCode==null)scanData.photoCode=scanData.barcode||'';scanData.barcode=ev.target.value};if(ev.target.id==='searchq')searchQuery=ev.target.value;if(ev.target.id==='storeq'&&tab==='stores'){selectedCity='';storeQuery=ev.target.value;fillStores();}if(Object.prototype.hasOwnProperty.call(productSearchFields,ev.target.id))scheduleProductSuggestions(ev.target.id);let k=ev.target.id.replace(/^taste-/,'');if(tab==='taste'&&['grape','country','region','maker'].includes(k))showTasteSuggestions(k)});

document.addEventListener('focusin',ev=>{if(Object.prototype.hasOwnProperty.call(productSearchFields,ev.target.id)&&ev.target.value)scheduleProductSuggestions(ev.target.id);if(tab==='taste'&&['taste-grape','taste-country','taste-region','taste-maker'].includes(ev.target.id)&&ev.target.value)showTasteSuggestions(ev.target.id.slice(6))});
document.addEventListener('pointerdown',ev=>{if(!ev.target.closest('.product-suggest')&&!Object.prototype.hasOwnProperty.call(productSearchFields,ev.target.id))hideProductSuggestions();if(tab==='taste'&&!ev.target.closest('.taste-suggest')&&!['taste-grape','taste-country','taste-region','taste-maker'].includes(ev.target.id))hideTasteSuggestions()});
document.addEventListener('keydown',ev=>{if(tab==='taste'&&ev.key==='Escape')hideTasteSuggestions();if(tab==='taste'&&ev.key==='Enter'&&['taste-grape','taste-country','taste-region','taste-maker'].includes(ev.target.id)){let btn=$('#suggest-'+ev.target.id.slice(6)+':not([hidden]) button');if(btn){ev.preventDefault();btn.click();return}}if(ev.target.id==='storeq'&&ev.key==='Enter'){let first=$('#citySuggestions:not([hidden]) .city-option');if(first){ev.preventDefault();first.click();}}if(ev.key==='Enter'&&Object.prototype.hasOwnProperty.call(productSearchFields,ev.target.id)){let id=ev.target.id,first=$('#product-suggest-'+id+':not([hidden]) button');if(first){ev.preventDefault();first.click();return}if(id!=='scanQuery'){ev.preventDefault();hideProductSuggestions();if(id==='catq'){catalogQuery=ev.target.value;fillCatalog()}else fillSearch()}}});
document.addEventListener('click',async ev=>{let a=ev.target.closest('[data-act]');if(!a){if(ev.target.id==='overlay')closeSheet();return}let v=a.dataset.v,act=a.dataset.act;b.traceUi(act.startsWith('report-')?'report':tab,act);if(feedbackStates.get(act)==='busy'&&['save-bottle','refresh-cat','refresh-shelf'].includes(act))return;try{switch(act){
case'bug':openReport();break;
case'report-share':case'report-reset':case'report-preview':case'report-save':case'report-send':case'report-delete':case'report-clear':await reportAction(act.slice(7));break;

case'check-update':await checkUpdates();break;case'manual-release-open':{const url=manualReleaseURL(manualReleaseResult);if(url)b.openLink(url);break}case'atk-help':b.openLink('https://www.rustore.ru/catalog/app/ru.fsrar.anti_counterfeit_b2b');break;case'gs1-check':{const gtin=b.normalizeCode(($('#barcode')?.value||'').trim());if(!gtin){toast('Укажи название или штрихкод');break}b.openLink('https://www.gs1.org/services/verified-by-gs1?gtin='+encodeURIComponent(gtin));break}case'github-profile':b.openLink('https://github.com/sirdimitry');break;case'language':openLanguages();break;case'choose-language':prefs.lang=v;savePrefs();closeSheet();render();if(typeof applyLanguage==='function')applyLanguage();break;case'close-sheet':closeSheet();break;case'barcode-help':barcodeHelp();break;case'rating-help':showRatingHelp(records[+v]);break;case'rating-detail':showRatingHelp(current);break;case'rating-method':b.openLink('https://rskrf.ru/tips/eksperty-obyasnyayut/chto-takoe-vinnyy-gid-rossii/');break;case'tab':switchRoot(v);break;case'back':handleBack();break;case'settings':push('settings');break;case'motion':prefs.reduced=!prefs.reduced;savePrefs();renderSettings(false);break;case'photo-mode':prefs.labelPhoto=!prefs.labelPhoto;savePrefs();renderSettings(false);break;
case'capacity':prefs.capacity=v==='all'?'all':+v;savePrefs();renderShelf();break;case'add-menu':push('add');break;case'add-manual':makeForm({});break;case'add-scan':setTab('scan');break;case'add-catalog':setTab('catalog');break;case'add-search':push('search');break;
case'shelf-detail':{rememberScreen();history.push(snapshotScreen());current=shelf[+v];navigationGeneration++;tab='detail';render();break}case'visual-cancel':scanRun++;if(typeof b.cancelVisual==='function')b.cancelVisual();visualSnapshot=null;if(tab==='scan')renderScan();break;case'manual-conflict-keep':await confirmManualConflict(true);break;case'manual-conflict-review':await confirmManualConflict(false);break;case'check-vintages':await checkVintages();break;case'choose-vintage':chooseVintage(v);break;case'visual-record':{let row=visualSnapshot?.items?.[+v];if(row)decideDraft(row.barcode,()=>{let selected=visualDraft(row,scanData);makeForm(selected.draft);if(selected.conflict)toast(visualText('conflict'))});break;}case'record':openRecord(+v);break;case'edit':makeForm(current);break;case'add-record':makeForm(current);break;case'save-bottle':await saveBottle();break;case'delete-bottle':if(confirm('Убрать эту бутылку из своей полки?')){shelf=shelf.filter(x=>x.uid!==current.uid);save();setTab('shelf')}break;
case'label-role-keep':{const c=pendingLabelRole;closeSheet(true);pendingLabelRole=null;if(c&&c.run===formCaptureRun)installLabelPhoto(c.form,c.slot,c.slot,c.pic,c.info);break}
case'paper-repair':{const item=current;makeForm({...item,guideStep:0});await captureLabel('front',true,item.frontOriginal||item.photo);break}
case'guide-crop':{const f=readForm();await captureLabel(v,true,f[v+'Original']||(v==='front'?f.photo:f.backPhoto));break}
case'guide-original':{const f=readForm();sheet('<img class="original-label" src="'+e(f[v+'Original']||(v==='front'?f.photo:f.backPhoto))+'" alt="'+labelText(v)+'" onerror="this.replaceWith(captureCopy(6))">'+btn(guideCopy('cancel'),'close-sheet'));break}
case'scan-reset':if(confirm(captureCopy(9)+'?')){scanRun++;scanConflicts=[];scanData={};scanSnapshot=visualSnapshot=null;renderScan()}break;
case'guide-step':readForm().guideStep=+v;renderForm();break;case'guide-next':if(pendingForm.guideStep===1?!pendingForm.backPhoto:!pendingForm.guideStep&&!frontLabel(pendingForm))logLabel(pendingForm.guideStep?'back':'front','skipped',pendingForm);readForm().guideStep=Math.min(3,(Number(pendingForm.guideStep)||0)+1);renderForm();break;case'guide-photo':await captureLabel(Number(pendingForm.guideStep)===1?'back':'front',v==='camera');break;case'guide-code':await guideCode();break;case'guide-choose-code':chooseFormCode(+v);break;case'label-role-move':resolveLabelRole(true);break;case'label-role-skip':resolveLabelRole(false);break;case'label-move-front':moveLegacyFront();break;case'manual-match':await chooseManualMatch(+v);break;case'back-camera':case'back-gallery':await captureBack(act==='back-camera');break;case'form-camera':case'form-gallery':{await captureLabel('front',act==='form-camera');break}
case'scan-live':await scanLive();break;case'choose-code':await chooseScannedCode(+v);break;case'excise-photo':await scanPhoto(true,'back');break;case'scan-camera':case'scan-gallery':if(prefs.labelPhoto)await scanPhoto(act==='scan-camera');break;case'scan-code':await scanLookup(true);break;case'scan-search':hideProductSuggestions();await scanLookup(false);break;case'scan-manual':{const code=$('#barcode').value;if(scanData.photo&&codeKey(scanData.photoCode??scanData.barcode)!==codeKey(code))return decideDraft(code,()=>{scanData.barcode=code;renderScan();$('[data-act=scan-manual]').click()});const name=manualScanName($('#scanQuery')?.value,scanData);makeForm(applyScanLabel({barcode:$('#barcode').value,name,fieldSources:name?{name:'manual'}:{}},scanData));break}
case'search-all':hideProductSuggestions();await fillSearch();break;
case'stores':push('stores');break;case'store-clear':selectedCity='';storeQuery='';$('#storeq').value='';fillStores();$('#storeq').focus();break;case'choose-city':selectedCity=v;storeQuery=v;$('#storeq').value=v;$('#storeq').blur();fillStores();break;case'store-refresh':try{currentStoreList=await call("storesLive");fillStores();toast("Список обновлён")}catch(ex){toast(ex.message)}break;case'choose-store':{let s=currentStoreList.find(x=>String(x.id)===v);if(s)await switchStore(s);break}case'refresh-cat':await refreshLenta();break;case'catalog-more':if(catalogState&&!catalogInFlight)await fillCatalog(catalogState.query,true);break;case'search-cat':hideProductSuggestions();catalogQuery=$('#catq').value;await fillCatalog();break;case'refresh-shelf':toast('Обновляю цены выбранного магазина…');await refreshLenta(true);break;
case'product-suggestion':await chooseProductSuggestion(a.dataset.field,v);break;case'taste-suggestion':{let field=a.dataset.field;if(['grape','country','region','maker'].includes(field)){$('#taste-'+field).value=v;taste[field]=v;hideTasteSuggestions();$('#taste-'+field).blur()}break}case'taste-refs-toggle':{tasteRefsOpen=!tasteRefsOpen;let y=window.scrollY;renderTasteResults();window.scrollTo(0,y);break}case'taste-kind':rememberTaste();taste.kind=v;renderTaste();break;case'taste-reset':taste=emptyTaste();tasteRequest++;tasteResultState=null;tasteScroll=0;renderTaste();break;case'taste-search':await tasteSearch();break;
case'source-link':if(current.link)b.openLink(current.link);break;case'r-detail':{const t=detailTarget();let d;try{d=await call('detail',t.id)}catch(ex){if(detailStill(t))toast(ex.message);break}if(!detailStill(t))break;if(t.uid){for(const [k,value] of Object.entries(d)){if(k==='id'||!value||t.record[k]||t.record.fieldSources?.[k]==='manual'||k==='rating'&&t.record.year&&d.year&&String(t.record.year)!==String(d.year))continue;t.record[k]=value;}if(d.rating&&t.record.rating===d.rating&&d.year)t.record.ratingYear=d.year;save();}else for(const [k,value] of Object.entries(d))if(value)t.record[k]=value;renderDetail();break}
case'compare':await compare();break;case'confirm-match':{const t=matchTarget,m=matchRecords[+v];if(m&&detailStill(t)&&['exact','possible'].includes(catalogGrade(t.record,m))&&confirm(syncText('confirm'))&&detailStill(t)){applyCatalogueRows(t.record,[m],true);matchTarget=null;save();renderDetail();ensureCatalogueImage(t.record,true);toast(syncText('applied'))}break}
case'unlink':detailRun++;matchTarget=null;delete current.linked;save();renderDetail();break;
case'db-load':await dbAction(v,'load');break;case'db-import':await dbAction(v,'import');break;case'db-delete':await dbAction(v,'delete');break;case'db-license':b.openLink(databases[+v][4]);break;case'db-source':b.openLink(databases[+v][5]);break;
}}catch(ex){toast(ex.message||'Ошибка')}});
// A non-modal in-app update hint. Only the user's release page is opened; no silent download.
let releaseDismissed='';
window.nativeReleaseAvailable=function(release){
 const prior=document.querySelector('#update-banner');if(!release||!/^\d{1,6}\.\d{1,6}\.\d{1,6}$/.test(release.version||'')||release.releaseUrl!=='https://github.com/sirdimitry/terroir/releases/tag/v'+release.version||releaseDismissed===release.version){if(prior)prior.remove();return}
 if(prior?.dataset.version===release.version)return;if(prior)prior.remove();
 let el=document.createElement('aside');el.id='update-banner';el.className='update-banner';el.dataset.version=release.version;el.setAttribute('role','region');el.setAttribute('aria-label','\u041d\u043e\u0432\u0430\u044f \u0432\u0435\u0440\u0441\u0438\u044f');
 el.innerHTML='<div class="update-banner-title"><span class="update-dot" aria-hidden="true"></span><strong>\u0412\u044b\u0448\u043b\u0430 \u043d\u043e\u0432\u0430\u044f \u0432\u0435\u0440\u0441\u0438\u044f</strong><span class="update-version">'+e(release.version)+'</span></div><p>\u041e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u0435 \u0443\u0436\u0435 \u0434\u043e\u0441\u0442\u0443\u043f\u043d\u043e \u043d\u0430 GitHub.</p><div class="row update-actions"><button type="button" class="update-open">\u0420\u0435\u043b\u0438\u0437\u044b GitHub \u2197</button><button type="button" class="update-later">\u041f\u043e\u0437\u0436\u0435</button></div>';
 el.querySelector('.update-open').addEventListener('click',()=>{releaseDismissed=release.version;b.dismissRelease(release.version);el.remove();b.openLink(release.releaseUrl)});
 el.querySelector('.update-later').addEventListener('click',()=>{releaseDismissed=release.version;b.dismissRelease(release.version);el.remove()});document.body.appendChild(el);
};
try{window.nativeReleaseAvailable(JSON.parse(b.currentRelease()||'{}'))}catch(_){}

// Save only local UI context, not database results or image bytes. Native images remain in their original private files.
var uiDraftTimer=0,uiDraftReady=false;
function draftSafe(x){return JSON.parse(JSON.stringify(x,(k,v)=>{
 if(typeof v==='string'&&(/^(?:data:|blob:)/i.test(v)||v.length>16384))return undefined;
 if(['_vintageBusy','_vintageFailed','_vintagePartial','_vintageDone','_vintageOptions'].includes(k))return undefined;
 return v;
}))}
function draftScreen(s){
 let valid=['shelf','catalog','taste','scan','form','detail','search','stores','settings'];
 if(!s||!valid.includes(s.tab))return null;
 let result={tab:s.tab,scroll:Math.max(0,Number(s.scroll)||0)};
 if(s.tab==='form'&&s.pendingForm){result.pendingForm=draftSafe(s.pendingForm);}
 else if(s.tab==='form')return null;
 if(s.tab==='detail'&&s.current){result.current=s.current.uid?{uid:s.current.uid}:draftSafe(s.current)}
 else if(s.tab==='detail')return null;
 return result;
}
function draftPage(p){return {screen:draftScreen(p.screen),history:(p.history||[]).map(draftScreen).filter(Boolean).slice(-12)}}
function collectUiDraft(){
 rememberScreen();
 let pages={};for(let root of roots){let page=rootPages[root];if(page)pages[root]=draftPage(page)}
 pages[activeRoot]=draftPage({screen:snapshotScreen(),history});
 return draftSafe({v:1,activeRoot,pages,store:String(prefs.store),catalogQuery,scanData,taste,tasteAdvancedOpen,tasteRefsOpen,tasteScroll,searchQuery,storeQuery,selectedCity});
}
function persistUiDraft(){clearTimeout(uiDraftTimer);if(!uiDraftReady)return;try{b.saveUiDraft(JSON.stringify(collectUiDraft()))}catch(_){}}
function queueUiDraft(){if(!uiDraftReady)return;clearTimeout(uiDraftTimer);uiDraftTimer=setTimeout(persistUiDraft,350)}
function restoredScreen(s){if(!s)return null;if(s.tab==='detail'&&s.current?.uid){let row=shelf.find(x=>x.uid===s.current.uid);if(!row)return null;s.current=row}
 if(s.tab==='form'&&s.pendingForm?.uid&&!shelf.some(x=>x.uid===s.pendingForm.uid))return null;
 return s}
function restoreUiDraft(){
 try{let d=JSON.parse(b.getUiDraft());if(d.v!==1||!roots.includes(d.activeRoot))return;
  Object.assign(taste,d.taste||{});tasteAdvancedOpen=!!d.tasteAdvancedOpen;tasteRefsOpen=!!d.tasteRefsOpen;tasteScroll=Number(d.tasteScroll)||0;
  if(String(prefs.store)===d.store)catalogQuery=String(d.catalogQuery||'');
  scanData=d.scanData||{};searchQuery=String(d.searchQuery||'');storeQuery=d.storeQuery??null;selectedCity=String(d.selectedCity||'');
  activeRoot=d.activeRoot;for(let root of roots){let page=d.pages?.[root];if(!page)continue;let screen=restoredScreen(page.screen);if(screen)rootPages[root]={screen,history:(page.history||[]).map(restoredScreen).filter(Boolean)}}
  let page=rootPages[activeRoot];if(page){tab=page.screen.tab;current=page.screen.current||null;pendingForm=page.screen.pendingForm||null;history=page.history;let y=page.screen.scroll;requestAnimationFrame(()=>{if(tab===page.screen.tab)window.scrollTo(0,y)})}else tab=activeRoot;
 }catch(_){}finally{uiDraftReady=true}
}
window.persistUiDraft=persistUiDraft;
document.addEventListener('input',queueUiDraft);
document.addEventListener('change',queueUiDraft);
document.addEventListener('toggle',event=>{if(event.target.id==='taste-advanced'){tasteAdvancedOpen=event.target.open;queueUiDraft()}else if(event.target.id==='scan-source-details')scanDetailsOpen=event.target.open},true);
document.addEventListener('visibilitychange',()=>{if(document.hidden)persistUiDraft()});

window.addEventListener('online',()=>window.resumePendingShelf());restoreUiDraft();render();tracked('init','init').then(s=>{stats=s;if(tab==='settings')renderSettings(false);else if(tab==='shelf'){renderShelf();toast('Локальные справочники готовы')}else if(tab==='catalog')refreshFreshness();refreshLenta(false,true);window.resumePendingShelf()}).catch(ex=>toast('Ошибка базы: '+ex.message));









