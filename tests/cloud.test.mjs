import assert from 'node:assert/strict';
import test from 'node:test';
import * as cloud from '../src/cloud.js';
test('PKCE login, owner lookup, conditional update and conflict',async()=>{
 globalThis.location={search:'?code=test',pathname:'/Budget_book/'};
 globalThis.history={replaceState(){}};
 globalThis.sessionStorage={getItem:()=> 'verifier', removeItem(){}};
 const results=[{access_token:'test'},[{entries:[],revision:2}],[{revision:3}],[],null];
 const calls=[];
 globalThis.fetch=async(url,options)=>{
   calls.push([url,options]);
   return Response.json(results.shift());
 };
 assert.deepEqual(await cloud.callback(),[]);
 assert.equal(cloud.connected(),true);
 await cloud.saveBook([]);
 assert.match(calls[2][0],/revision=eq.2$/);
 assert.equal(new URL(calls[2][0]).searchParams.get('select'),'revision');
 assert.equal(calls[2][1].headers.Authorization,'Bearer test');
 await assert.rejects(cloud.saveBook([]),/다른 기기/);
 assert.match(calls[3][0],/revision=eq.3$/);
 await cloud.logout();
 assert.equal(cloud.connected(),false);
});