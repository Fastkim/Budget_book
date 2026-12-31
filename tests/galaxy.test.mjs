import assert from 'node:assert/strict';
const app={innerHTML:''}, events={}, data=new Map();
globalThis.document={querySelector:()=>app,addEventListener:(e,fn)=>events[e]=fn};
globalThis.window={addEventListener(){},scrollTo(){}};
globalThis.localStorage={getItem:()=>null};
globalThis.sessionStorage={getItem:k=>data.get(k),setItem:(k,v)=>data.set(k,v),removeItem:k=>data.delete(k)};
globalThis.history={replaceState:(_a,_b,u)=>globalThis.location=new URL(u,location.origin)};
for(const page of ['dashboard','statistics','transactions','data']){
 globalThis.location=new URL('https://fastkim.github.io/Budget_book/?galaxy='+page);

 await import('../src/app.js?start='+page);
 location.assign=()=>{};
 assert.match(app.innerHTML,/Google로 로그인/);
 await events.click({target:{closest:()=>({dataset:{action:'login'}})}});
 assert.equal(data.get('chagok.galaxy.target'),page);
 globalThis.location=new URL('https://fastkim.github.io/Budget_book/?code=test');
 globalThis.fetch=async url=>Response.json(url.includes('/token')?{access_token:'test'}:[{entries:[],revision:0}]);
 await import('../src/app.js?callback='+page);
 assert.equal(location.hash,'#'+page);
 assert.match(app.innerHTML,/클라우드에 저장/);
 console.log(page,document.title);
 await (await import('../src/cloud.js?v=login1')).logout();
}
