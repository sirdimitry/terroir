/* Exercises actual catalogue reconciliation functions from the WebView script. No real data/network. */
'use strict';
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
const src=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/app.js'),'utf8');
const sandbox={console,URL,performance, setTimeout,clearTimeout,queueMicrotask,requestAnimationFrame:()=>0,document:{body:{classList:{toggle(){}}},addEventListener(){},querySelector(){return null},hidden:false},window:{Terroir:{getShelf:()=> '[]',prefs:()=> '{"store":"42","lang":"en","visualSearchIntroduced":true}',savePrefs(){},normalizeCode:v=>/^\d{8,14}$/.test(v)?v:''},addEventListener(){}}};
vm.createContext(sandbox);
vm.runInContext(src.replace(/window\.addEventListener\('online',[\s\S]*$/,'') ,sandbox);
const check=(code)=>vm.runInContext(code,sandbox);
const result=check(String.raw`
(() => {
 const notes=[];
 const must=(v,t)=>{if(!v)throw Error(t);notes.push(t)};
 const url='https://cdn.api.lenta.com/resample/900x900/photo/123456/fixture.png', off='https://images.openfoodfacts.org/images/products/123/fixture.jpg';
 const base={uid:'test1',name:'Example Reserve',brand:'Example',barcode:'12345670',year:'2022',volume:'187 ml',abv:'7.5',kind:'Sparkling',photo:'https://terroir.local/photo/aaa.jpg',photoRole:'front',frontOriginal:'https://terroir.local/photo/aab.jpg',frontPaper:'oval',backPhoto:'https://terroir.local/photo/bba.jpg',backOriginal:'https://terroir.local/photo/bbb.jpg',myRating:'4.5',notes:'private note',purchasePrice:'100',fieldSources:{brand:'manual',notes:'manual'}};
 const lenta={source:'lenta',id:'123456',shop:'42',price:'499.99',seen:Date.now(),name:'Example Reserve',brand:'Example',year:'2022',volume:'0.187 l',abv:'7.5',kind:'Sparkling',barcode:'12345670',photo:url,description:'Lenta description'};
 const offRow={source:'openfoodfacts',id:'fixture',name:'Example Reserve',brand:'Example',year:'2022',volume:'187 ml',abv:'7.5',barcode:'12345670',kind:'Sparkling',photo:off,description:'OFF description',country:'Italy',price:'999'};
 prefs.store='42';
 must(catalogGrade(base,lenta)==='exact','exact EAN and equivalent volume');
 for(const [k,v] of [['year','2023'],['volume','750 ml'],['abv','0.0'],['brand','Harmful wrong'],['name','Different Wine']])must(catalogGrade(base,{...lenta,[k]:v})==='conflict','reject conflicting '+k);
 must(!catalogGrade(base,{...lenta,barcode:'98765432'}),'different barcode not a candidate');
 must(!catalogGrade(base,{...lenta,shop:'43'}),'other shop not selected');
 const o=JSON.parse(JSON.stringify(base));must(applyCatalogueRows(o,[offRow,lenta]),'applied verified records');
 must(o.description==='Lenta description'&&o.fieldSources.description==='lenta','Lenta description priority');
 must(o.country==='Italy'&&o.fieldSources.country==='openfoodfacts','other source fills missing field');
 must(o.linked.price==='499.99'&&o.purchasePrice==='100','only Lenta price; purchase price unchanged');
 must(o.photo===base.photo&&o.frontOriginal===base.frontOriginal&&o.backPhoto===base.backPhoto&&o.backOriginal===base.backOriginal&&o.myRating===base.myRating&&o.notes===base.notes,'immutable photos and user fields');
 must(catalogueRef(o).url===url&&shelfBottleHTML(o).includes('catalog-fallback')&&shelfBottleHTML(o).includes('personal-glass'),'catalogue overlay with personal fallback');
 must(originalArchive(o).includes('aab.jpg')&&originalArchive(o).includes('bbb.jpg'),'raw front and rear available');
 must(!catalogueRef({...o,volume:'750 ml'}),'changed volume invalidates Lenta image');
 must(!catalogueRef({...o,catalogPhoto:'https://evil.example/photo/123456/a.png'}),'reject untrusted image host');
 must(!catalogueRef({...o,catalogPhoto:'https://cdn.api.lenta.com/photo/999999/a.png'}),'reject mismatched SKU');
 const no=JSON.parse(JSON.stringify(base));applyCatalogueRows(no,[offRow]);must(!no.linked&&no.catalogMatch.source==='openfoodfacts'&&catalogueRef(no).url===off,'other trusted image when Lenta missing without other price');
 must(!catalogueRef({...no,year:'2021'}),'changed identity invalidates other catalogue image');
 applyCatalogueRows(no,[lenta]);must(catalogueRef(no).url===url,'Lenta photo priority after recheck');
 const manual={...base,description:'My description',fieldSources:{description:'manual'}};applyCatalogueRows(manual,[lenta]);must(manual.description==='My description','explicit manual description preserved');
 const old={...base,source:'openfoodfacts',description:'Old description',fieldSources:{description:'openfoodfacts'}};applyCatalogueRows(old,[lenta]);must(old.description==='Lenta description','Lenta supersedes catalog description');
 const priceNote={...base,description:'Цена с картой Ленты.',source:'lenta'};applyCatalogueRows(priceNote,[{...lenta,description:'Цена с картой Ленты.'},offRow]);must(priceNote.description==='OFF description'&&priceNote.linked.priceNote==='Цена с картой Ленты.','price note not misclassified as wine description');
 const different={...base};applyCatalogueRows(different,[offRow,{...offRow,source:'roskachestvo',id:'11',description:'Roskachestvo description'}]);must(different.description==='Roskachestvo description','alternate exact descriptions follow source priority without merging prose');
 const priceOld={...o,linked:{...o.linked,seen:Date.now()-1900000}};must(shelfPriceOld(priceOld)&&priceHTML(priceOld).includes('Lenta *'),'stale price marker preserved');
 const offline={...o,linked:{...o.linked}};applyCatalogueRows(offline,[{...lenta,price:'',seen:Date.now()}]);must(offline.linked.price==='499.99'&&offline.linked.unconfirmed,'missing price preserves prior as unconfirmed');
 const ambiguous={...base};applyCatalogueRows(ambiguous,[lenta,{...lenta,id:'222222',price:'100'}]);must(!ambiguous.linked,'multiple exact shop SKUs require decision');
 const possible={...base,barcode:''};must(catalogGrade(possible,lenta)==='possible','name-only matching requires confirmation');
 must(!applyCatalogueRows(possible,[lenta]),'no automatic name-only update');
 must(applyCatalogueRows(possible,[lenta],true)&&possible.linked.id==='123456','explicit confirmed candidate can link');
 const existing={...base,photoRole:'catalog',source:'lenta',id:'123456',catalogPhoto:url,photo:'https://terroir.local/photo/deadbeef.jpg'};
 must(shelfBottleHTML(existing).includes('src="https://terroir.local/photo/deadbeef.jpg"'),'existing offline catalog photo remains first');
 for(const locale of ['ru','en','fr','es','it']){prefs.lang=locale;must(!!syncText('button')&&!!syncText('image')&&!!syncText('confirm'),'translation '+locale)}
 return notes;
})()
`);
console.log(result.length+' assertions PASS');for(const line of result)console.log('PASS '+line);
