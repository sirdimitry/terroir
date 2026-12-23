const fixtureWine={id:'qa1',source:'lenta',shop:'9988',name:'Domaine de la Vallée Château Cabernet Sauvignon Очень длинное название вина — специальная проверочная карточка',brand:'Maison de la Grande Vallée Internationale',country:'France',region:'Vallée très longue de la Loire',grapes:'Cabernet Sauvignon, Carmenère',year:'2021',volume:'0.75 l',kind:'Red',sweetness:'Сухое',abv:'14.5',body:'Full-bodied',acidity:'High',rating:'4.52',stock:'999',price:'123456.78',seen:Date.now(),description:'Пример длинного описания. '.repeat(5)};
const fixtureRef={...fixtureWine,id:'qa2',source:'roskachestvo',price:'',rating:'4.99',stock:'',name:'Château SansPrix — ChâteauTestExtremelyLongUnbrokenWineName0123456789'};
const fixtureLocal={...fixtureWine,uid:'audit-only',notes:'LongNoteWithUnbrokenText01234567890123456789012345678901234567890',linked:{shop:'9988',price:'123456.78',seen:Date.now()}};
const fixtureStores=[{id:'9988',cityName:'Санкт-Петербург',address:'проспект Испытателей, дом 123, корпус 45, торговый центр «Очень длинное название»',type:'hypermarket'},{id:'9989',cityName:'Санкт-Петербург',address:'наб. Реки Фонтанки, 999',type:'supermarket'}];
function auditSetup(lang,view){
  document.querySelectorAll('#overlay').forEach(x=>x.remove()); document.body.classList.remove('ime-open','sheet-open');document.body.classList.add('reduced');
  rootPages={};activeRoot=roots.includes(view)?view:'shelf';lastShown='';catalogState=null;catalogInFlight=null;storeQuery=null;scanConflicts=[];prefs.lang=lang;prefs.reduced=true;prefs.store='9988';prefs.address=fixtureStores[0].cityName+' · '+fixtureStores[0].address;
  shelf=[fixtureLocal,fixtureRef];current=fixtureRef;pendingForm=fixtureLocal;history=[];tasteResultState=null;scanSnapshot=null;visualSnapshot=null;searchResult=null;
  stats={lenta:{count:345,updated:Date.now(),note:'магазин 9988'}};
  for(let [key] of databases) stats[key]={count:123456,updated:Date.now(),bytes:123456789};
  call=(method,...args)=>Promise.resolve(method==='status'?stats:method==='storesLive'?fixtureStores:method==='suggestProducts'?[fixtureWine,fixtureRef]:[fixtureWine,fixtureRef]);
  switch(view){
    case 'taste-results':tab='taste';tasteResultState={mode:'closest',shop:'9988',items:[fixtureWine,fixtureRef]};tasteRefsOpen=true;renderTaste();break;
    case 'scan-results':tab='scan';renderScan();document.querySelector('#scan-results').innerHTML='<div class="rule"></div><h3>Поиск по базам</h3>'+databases.map(([k,n])=>stRow(k,n)).join('')+'<div class="notice">Совпадений в источниках: 123456</div>'+listHTML([fixtureWine,fixtureRef]);for(let [k] of databases)scanStage(k,'Найдено: 100+',100);break;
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
