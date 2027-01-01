const fixtureWine={id:'qa1',source:'lenta',shop:'9988',name:'Domaine de la Vallée Château Cabernet Sauvignon Очень длинное название вина — специальная проверочная карточка',brand:'Maison de la Grande Vallée Internationale',country:'France',region:'Vallée très longue de la Loire',grapes:'Cabernet Sauvignon, Carmenère',year:'2021',volume:'0.75 l',kind:'Red',sweetness:'Сухое',abv:'14.5',body:'Full-bodied',acidity:'High',rating:'4.52',stock:'999',price:'123456.78',seen:Date.now(),description:'Пример длинного описания. '.repeat(5)};
const fixtureRef={...fixtureWine,id:'qa2',source:'roskachestvo',price:'',rating:'4.99',stock:'',name:'Château SansPrix — ChâteauTestExtremelyLongUnbrokenWineName0123456789'};
const fixtureLocal={...fixtureWine,uid:'audit-only',notes:'LongNoteWithUnbrokenText01234567890123456789012345678901234567890',linked:{shop:'9988',price:'123456.78',seen:Date.now()}};
const fixtureStores=[{id:'9988',cityName:'Санкт-Петербург',address:'проспект Испытателей, дом 123, корпус 45, торговый центр «Очень длинное название»',type:'hypermarket'},{id:'9989',cityName:'Санкт-Петербург',address:'наб. Реки Фонтанки, 999',type:'supermarket'}];
function auditSetup(lang,view){
  document.querySelectorAll('#overlay').forEach(x=>x.remove()); document.body.classList.remove('ime-open','sheet-open');document.body.classList.add('reduced');
  rootPages={};activeRoot=roots.includes(view)?view:'shelf';lastShown='';catalogState=null;catalogInFlight=null;storeQuery=null;scanConflicts=[];prefs.lang=lang;prefs.reduced=true;prefs.store='9988';prefs.address=fixtureStores[0].cityName+' · '+fixtureStores[0].address;
  shelf=[fixtureLocal,fixtureRef];current=fixtureRef;pendingForm=fixtureLocal;history=[];tasteResultState=null;tasteAdvancedOpen=false;scanDetailsOpen=false;scanSnapshot=null;visualSnapshot=null;searchResult=null;
  stats={lenta:{count:345,updated:Date.now(),note:'магазин 9988'}};
  for(let [key] of databases) stats[key]={count:123456,updated:Date.now(),bytes:123456789};
  call=(method,...args)=>Promise.resolve(method==='status'?stats:method==='storesLive'?fixtureStores:method==='lentaPage'?{items:[fixtureWine],total:1,offset:0,revision:stats.lenta.updated}:method==='lentaSku'?[fixtureWine]:[fixtureWine,fixtureRef]);
  switch(view){
    case 'taste-results':tab='taste';tasteResultState={mode:'closest',shop:'9988',items:[fixtureWine,fixtureRef]};tasteRefsOpen=true;renderTaste();break;
    case 'taste-advanced':tab='taste';tasteAdvancedOpen=true;renderTaste();break;
    case 'scan-results':case 'scan-source-details':tab='scan';scanDetailsOpen=view==='scan-source-details';scanSnapshot={steps:[['lenta','Lenta'],...databases.map(([k,n])=>[k,n])],states:Object.fromEntries([['lenta'],...databases].map(([k])=>[k,{text:'100+',n:100}])),summary:'123456',items:[fixtureWine,fixtureRef],running:false};renderScan();break;
    case 'visual-results':tab='scan';visualSnapshot={items:[fixtureWine,fixtureRef],indexed:12,considered:345,partial:true,busy:false};renderScan();break;
    case 'manual-conflict':tab='form';pendingForm={...fixtureLocal,year:'2013',fieldSources:{year:'manual'}};recordEvidence(pendingForm,'year','2020','lenta');renderForm();showManualConflicts(pendingForm,manualConflicts(pendingForm));break;
    case 'vintage-choices':tab='form';pendingForm={...fixtureLocal,_vintageOptions:[{year:'2013',sources:['LWIN','X-Wines']},{year:'2020',sources:['WineSensed','Open Food Facts']}],_vintageDone:true,_vintagePartial:true};renderForm();break;
    case 'local-detail':tab='detail';current=fixtureLocal;renderDetail();break;
    case 'language':tab='settings';renderSettings();openLanguages();break;
    case 'barcode-help':tab='scan';renderScan();barcodeHelp();break;
    case 'rating-help':tab='detail';renderDetail();showRatingHelp(fixtureRef);break;
    case 'suggestions':tab='taste';renderTaste();document.querySelector('#taste-grape').value='К';showTasteSuggestions('grape');break;
    case 'stores':tab='stores';renderStores();selectedCity='';currentStoreList=fixtureStores;document.querySelector('#storeq').value='С';fillStores();break;
    default:tab=view;render();if(view==='search')document.querySelector('#all-results').innerHTML=listHTML([fixtureRef]);break;
  }
  applyLanguage();
  window.scrollTo(0,0);return true;
}
function auditMeasure(){
 const issues=[],eps=3;
 const viewport=document.documentElement.clientWidth;
 const seen=new Set(), visible=x=>!!(x.getClientRects().length&&getComputedStyle(x).visibility!=='hidden'&&x.getBoundingClientRect().width>0);
 function flag(el,issue,more=''){let key=issue+' '+(el.className?.baseVal||el.className||el.tagName)+' '+(el.innerText||el.value||'').trim().slice(0,55);if(!seen.has(key)){seen.add(key);issues.push(key+' '+more)}}
 if(document.documentElement.scrollWidth>viewport+eps)issues.push('horizontal page '+document.documentElement.scrollWidth+'/'+viewport);
 for(let el of document.querySelectorAll('button, input, select, textarea, h1, h2, h3, label, .name, .price, .tag, .item strong, .item small, .notice, .smalltext, .db .desc, .db .license, .detail .line span, .sheet, .language-choice, .city-option, .scanpct')){
    if(!visible(el))continue;let r=el.getBoundingClientRect(),c=getComputedStyle(el);
    if(r.left<-eps||r.right>viewport+eps)flag(el,'outside viewport',Math.round(r.left)+'..'+Math.round(r.right));
    if(el.scrollWidth>el.clientWidth+eps && !['INPUT','TEXTAREA'].includes(el.tagName)&&c.overflowX!=='auto')flag(el,'horizontal text overflow',el.scrollWidth+'/'+el.clientWidth);
    if(el.scrollHeight>el.clientHeight+eps&&c.overflowY==='hidden'&&!el.classList.contains('sheet'))flag(el,'vertical clipping',el.scrollHeight+'/'+el.clientHeight);
    if(el.tagName==='BUTTON'&&!el.classList.contains('bottle')&&r.height<44-eps)flag(el,'small button',String(Math.round(r.height)));
 }
 return {viewport,height:innerHeight,issues};
}
true;

function auditInteractions(){
 const checks={};
 auditSetup('ru','scan');
 $('#scanQuery').value='Carmenere';$('#barcode').value='1234567890123';
 $('#scanQuery').dispatchEvent(new Event('input',{bubbles:true}));$('#barcode').dispatchEvent(new Event('input',{bubbles:true}));
 scanSnapshot={steps:[['roskachestvo','Винный гид России']],states:{roskachestvo:{text:'Найдено: 1',n:100}},summary:'<strong>Совпадений в источниках: 1</strong>',items:[fixtureRef]};
 renderScan();setTab('catalog');setTab('scan');
 checks.scannerText=$('#scanQuery').value==='Carmenere'&&$('#barcode').value==='1234567890123';
 checks.scannerResults=!!$('#scan-found .wine-item');
 openRecord(0);window.handleBack();checks.scannerBack=!!$('#scan-found .wine-item')&&$('#barcode').value==='1234567890123';
 auditSetup('fr','taste-results');setTab('shelf');setTab('taste');
 checks.referenceResults=tasteRefsOpen&&!!$('#taste-reference-list .wine-item');
 auditSetup('it','search');searchQuery='Cab';searchResult={query:'Cab',items:[fixtureRef]};renderSearch();openRecord(0);window.handleBack();
 checks.searchBack=$('#searchq').value==='Cab'&&!!$('#all-results .wine-item');
 auditSetup('es','language');openLanguages();checks.singleModal=document.querySelectorAll('#overlay').length===1;closeSheet(true);checks.modalCloses=!document.querySelector('#overlay')&&!document.body.classList.contains('sheet-open');
 return {ok:Object.values(checks).every(Boolean),checks};
}
function auditKeyboard(){let field=$('#f-notes'),r=field.getBoundingClientRect(),v=editableViewport(),h=$('header').getBoundingClientRect();return {ok:document.body.classList.contains('ime-open')&&r.top>=h.bottom-3&&r.bottom<=v.top+v.height+3&&getComputedStyle($('#nav')).display==='none',rect:{top:r.top,bottom:r.bottom},header:h.bottom,viewport:v.height,nav:getComputedStyle($('#nav')).display}}

// Regression fixtures are confined to the QA WebView; no live catalogue or phone is used.
async function auditCatalogueRegression(){
 const savedCall=call,savedSave=save,savedShelf=shelf,savedStats=stats,savedStore=prefs.store,savedTab=tab,savedCurrent=current,savedCatalogState=catalogState;
 try{
  if(shelfPriceWorking)await shelfPriceWorking;
  prefs.store='9988';stats={...stats,lenta:{updated:123456,count:603,note:'магазин 9988'}};catalogQuery='test';catalogState=null;tab='catalog';renderCatalog();
  if(catalogInFlight)await catalogInFlight.promise;
  const data=Array.from({length:603},(_,i)=>({...fixtureWine,id:String(997000000+i),shop:'9988'}));
  call=async(method,...args)=>{if(method==='lentaPage'){const offset=args[2],limit=args[3];return {items:data.slice(offset,offset+limit),total:data.length,offset,revision:123456}}throw Error('Unexpected '+method)};
  await fillCatalog('test');if(catalogState.items.length!==100||catalogState.total!==603||!$('[data-act=catalog-more]'))throw Error('first page');
  for(let i=0;i<6;i++)await fillCatalog('test',true);
  if(catalogState.items.length!==603||new Set(catalogState.items.map(x=>x.id)).size!==603||$('[data-act=catalog-more]'))throw Error('all pages');
  call=async()=>{throw Error('simulated outage')};await fillCatalog('new query');if(catalogState.items.length!==603||!catalogState.error||!$('#catalog-results .notice.error'))throw Error('old results lost');
  // Price beyond first 500 via exact SKU; transient interruption preserves last confirmed amount.
  tab='settings';shelf=[{...data[602],uid:'catalog-audit',linked:{shop:'9988',id:data[602].id,price:'1200',seen:123000,year:'2021'}}];save=()=>true;shelfPriceAttempt.clear();
  let exactCalls=0;call=async(method,shop,sku)=>{if(method==='lentaSku'&&sku===data[602].id){exactCalls++;return [{...data[602],price:'1299'}]}throw Error('Unexpected '+method)};
  await syncShelfPrices();if(exactCalls!==1||shelf[0].linked.price!=='1299')throw Error('SKU price');
  stats.lenta.updated++;call=async()=>{throw Error('offline')};await syncShelfPrices();if(shelf[0].linked.price!=='1299'||!shelf[0].linked.unconfirmed)throw Error('lost confirmed price');
  tab='detail';current=shelf[0];const target=detailTarget();navigationGeneration++;if(detailStill(target))throw Error('navigation guard');
  current=shelf[0];const target2=detailTarget();current={...shelf[0],uid:'other'};if(detailStill(target2))throw Error('identity guard');
  return true;
 }catch(ex){return String(ex)}finally{call=savedCall;save=savedSave;shelf=savedShelf;stats=savedStats;prefs.store=savedStore;tab=savedTab;current=savedCurrent;catalogState=savedCatalogState;shelfPriceAttempt.clear()}
}

// Exercise the real saved-card click handler with synthetic responses from all six sources.
async function auditCombinedCatalogues(){
 const keep={call,save,shelf,stats,store:prefs.store,tab,current,foreground:window.shelfForeground,error:catalogRefreshError};
 try{
  if(shelfPriceWorking)await shelfPriceWorking;
  prefs.store='9988';window.shelfForeground=false;catalogRefreshError='';stats={...stats,lenta:{updated:Date.now(),count:2,note:'shop 9988'}};
  const image='https://cdn.api.lenta.com/resample/900x900/photo/123456/synthetic.png';
  const base={uid:'catalog-combine-qa',name:'Example Reserve',brand:'Example',barcode:'12345670',year:'2022',volume:'187 ml',abv:'7.5',kind:'Sparkling',photo:'https://terroir.local/photo/aabb11.jpg',photoRole:'front',frontOriginal:'https://terroir.local/photo/aabb12.jpg',backPhoto:'https://terroir.local/photo/aabb13.jpg',myRating:'4.5',notes:'keep',purchasePrice:'123',fieldSources:{brand:'manual'}};
  const market={source:'lenta',id:'123456',shop:'9988',name:base.name,brand:base.brand,barcode:base.barcode,volume:'0.187 l',year:base.year,abv:base.abv,kind:base.kind,photo:image,description:'Lenta description',price:'499.99',seen:Date.now()};
  const other={...market,source:'openfoodfacts',id:'synthetic',shop:'',photo:'https://images.openfoodfacts.org/images/products/123/fixture.jpg',description:'Secondary',country:'Italy',price:'9999'};
  let visited=new Set();shelf=[base];current=base;tab='detail';save=()=>true;
  call=async(method,...args)=>{
   if(method==='search'){const source=args[0];visited.add(source);if(source==='lenta')return [market];if(source==='openfoodfacts')return [other];if(source==='lwin')throw Error('offline');return []}
   if(method==='barcode')return other;
   if(method==='wineSensed'){visited.add('winesensed');return []}
   throw Error('Unexpected '+method);
  };
  renderDetail();const button=$('[data-act=compare]');if(!button||button.textContent!==syncText('button'))throw Error('combined button');
  button.click();for(let i=0;i<80&&matchTarget?.uid!==base.uid;i++)await new Promise(r=>setTimeout(r,25));
  if(matchTarget?.uid!==base.uid||visited.size!==6||!$('#detail-extra .catalog-match'))throw Error('six source UI');
  if(base.description!=='Lenta description'||base.country!=='Italy'||base.linked.price!=='499.99'||base.purchasePrice!=='123')throw Error('priority / price');
  if(base.photo!=='https://terroir.local/photo/aabb11.jpg'||base.frontOriginal!=='https://terroir.local/photo/aabb12.jpg'||base.backPhoto!=='https://terroir.local/photo/aabb13.jpg'||base.notes!=='keep'||base.myRating!=='4.5')throw Error('personal evidence lost');
  if(!$('.hero .personal-glass .catalog-fallback')||!$('.hero .catalog-origin')||!$('#detail-extra').textContent.includes(syncText('partial')))throw Error('catalogue photo and partial result');
  if(document.documentElement.scrollWidth>innerWidth+3)throw Error('combined screen overflow');
  return true;
 }catch(ex){return String(ex)}finally{call=keep.call;save=keep.save;shelf=keep.shelf;stats=keep.stats;prefs.store=keep.store;tab=keep.tab;current=keep.current;window.shelfForeground=keep.foreground;catalogRefreshError=keep.error;matchTarget=null;matchRecords=[];}
}
