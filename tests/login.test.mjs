import assert from 'node:assert/strict';
import test from 'node:test';
import { setTimeout as delay } from 'node:timers/promises';

const base='https://fastkim.github.io/Budget_book/';
const storage=new Map(), events={}, listeners={};
const app={innerHTML:'',focus(){}}, modal={innerHTML:''}, toast={};
globalThis.document={
  querySelector: selector => ({'#modal-root':modal,'#toast':toast}[selector] || app),
  addEventListener:(name,fn)=>events[name]=fn,
  body:{classList:{remove(){}}}
};
globalThis.window={addEventListener:(name,fn)=>listeners[name]=fn,scrollTo(){}};
globalThis.sessionStorage={getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v),removeItem:k=>storage.delete(k)};
globalThis.history={replaceState:(_a,_b,u)=>globalThis.location=new URL(u,base)};
let localAccess=0, seq=0;
globalThis.localStorage={getItem(){localAccess++},setItem(){localAccess++}};
async function launch(suffix='') {
  globalThis.location=new URL(base+suffix);
  await import('../src/app.js?test='+seq++);
}
const click=action=>events.click({target:{closest:()=>({dataset:{action}})}});
function locked(){
  assert.match(app.innerHTML,/Google로 로그인/);
  assert.doesNotMatch(app.innerHTML,/workspace|sidebar|device-secret|내역 추가|저장된 나의 기록/);
  assert.equal(localAccess,0);
  assert.equal(modal.innerHTML,'');
}
async function login(suffix=''){
  await launch(suffix);
  locked();
  let redirect;
  location.assign=url=>redirect=new URL(url);
  await click('login');
  assert.equal(redirect.searchParams.get('provider'),'google');
  assert.equal(redirect.searchParams.get('code_challenge_method'),'s256');
}
function mock(mode) {
  globalThis.fetch=async (url,options)=>{
    if (url.includes('/token')) return Response.json({access_token:'mock',expires_in:mode==='expire'?0.15:3600});
    assert.equal(options.headers.Authorization,'Bearer mock');
    if (url.includes('/logout')) return new Response(null,{status:204});
    return Response.json(mode==='denied'?[]:[{entries:[],revision:1}]);
  };
}
test('PC direct links, hash changes and logout always require sign-in',async()=>{
  for(const [suffix,page] of [['','dashboard'],['#transactions','transactions'],['#data','data'],['#statistics','statistics'],['#unknown','dashboard']]){
    mock('ok');
    await login(suffix);
    await launch('?code=test');
    assert.equal(location.hash,'#'+page);
    assert.match(app.innerHTML,/클라우드에 저장/);
    assert.doesNotMatch(app.innerHTML,/Google로 로그인/);
    assert.equal(storage.size,0);
    await click('logout');
    locked();
    location.hash='#transactions';
    listeners.hashchange();
    locked();
  }
});
test('cancelled login, missing verifier and non-owner remain locked',async()=>{
  await login('#data');
  await launch('?error=access_denied');
  locked();
  await launch('?code=orphan');
  locked();
  mock('denied');
  await login();
  await launch('?code=test');
  locked();
  assert.match(app.innerHTML,/다른 Google 계정/);
});
test('expiry and 401 clear the ledger, even with an open dialog',async()=>{
  for (const mode of ['expire','401']){
    mock(mode);
    await login('#data');
    await launch('?code=test');
    assert.match(app.innerHTML,/device-secret/);
    modal.innerHTML='private dialog';
    if (mode==='expire') await delay(220);
    else {
      globalThis.fetch=async()=>new Response(null,{status:401});
      await click('reload-cloud');
    }
    locked();
    assert.match(app.innerHTML,/만료/);
  }
});
