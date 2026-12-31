import {safeParseBackup} from './ledger.js';

const origin = 'https://ptoqbpkbmnbazhwnrctw.supabase.co';
const apikey = 'sb_publishable_y_egeP9tFY_TiV8GnOFUIQ_aI6GKAjY';
const redirect = 'https://fastkim.github.io/Budget_book/';
const key = 'chagok.pkce';
const base64 = bytes => btoa(String.fromCharCode(...bytes)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'');
let token, revision, expiryTimer, expiresAt;
let onExpired = () => {};
export function onExpiry(handler) { onExpired = handler; }
function reset() {
  clearTimeout(expiryTimer);
  token = revision = expiresAt = undefined;
}
function expire() {
  if (!token) return;
  reset();
  onExpired();
}
function checkExpiry() {
  if (expiresAt && Date.now() >= expiresAt) expire();
}
if (typeof document !== 'undefined') document.addEventListener('visibilitychange', checkExpiry);
export const connected = () => Boolean(token);

export async function signIn() {
  const verifier = base64(crypto.getRandomValues(new Uint8Array(48)));
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  sessionStorage.setItem(key,verifier);
  const params = new URLSearchParams({provider:'google',redirect_to:redirect,code_challenge:base64(new Uint8Array(digest)),code_challenge_method:'s256'});
  location.assign(origin+'/auth/v1/authorize?'+params);
}

async function request(path, method, body, access) {
  const headers = {apikey,'Content-Type':'application/json'};
  if (access) headers.Authorization = 'Bearer '+access;
  if (method==='PATCH') headers.Prefer='return=representation';
  const response = await fetch(origin+path,{method,headers,body:JSON.stringify(body),cache:'no-store',signal:AbortSignal.timeout(15000)});
  if (response.status===401 && access && access===token) expire();
  if (!response.ok) throw Error(response.status===401?'인증이 만료됐어요. 다시 로그인하세요.':'클라우드 요청에 실패했어요. 연결과 로그인 설정을 확인하세요.');
  return response.status===204 ? null : response.json();
}
const path = '/rest/v1/chagok_books?select=entries,revision';
export async function readBook(access=token) {
  const [book] = await request(path,'GET',undefined,access);
  if (!book) throw Error('접근 권한이 없어요. 관리자에게 소유자 등록을 요청하세요.');
  const records = safeParseBackup(JSON.stringify({version:1,entries:book.entries})).entries;
  revision=book.revision;
  return records;
}
export async function callback() {
  const code = new URLSearchParams(location.search).get('code');
  const verifier = sessionStorage.getItem(key);
  sessionStorage.removeItem(key);
  history.replaceState(null,'',location.pathname);
  if (!code || !verifier) return null;
  const auth = await request('/auth/v1/token?grant_type=pkce','POST',{auth_code:code,code_verifier:verifier});
  if (!auth.access_token) throw Error('로그인에 실패했어요.');
  const deadline = auth.expires_at ? auth.expires_at*1000 : Date.now()+(auth.expires_in ?? 3600)*1000;
  const rows = await readBook(auth.access_token);
  if (!Number.isFinite(deadline) || deadline <= Date.now()) throw Error('다시 로그인해 주세요.');
  token=auth.access_token;
  expiresAt=deadline;
  expiryTimer=setTimeout(expire,deadline-Date.now());
  return rows;
}
export async function saveBook(entries) {
  if (!token) throw Error('로그인이 필요해요.');
  const rows = await request('/rest/v1/chagok_books?select=revision&revision=eq.'+revision,'PATCH',{entries},token);
  if (!rows.length) throw Error('다른 기기에서 변경됐어요. 데이터 관리에서 새로 불러온 뒤 다시 시도하세요.');
  revision=rows[0].revision;
}
export async function logout() {
  const access=token;
  reset();
  await request('/auth/v1/logout?scope=local','POST',undefined,access);
}

export async function pair(enable) {
  if (!token) throw Error('로그인이 필요해요.');
  const secret=enable ? base64(crypto.getRandomValues(new Uint8Array(32))) : '';
  await request('/rest/v1/rpc/chagok_pair','POST',{secret},token);
  return secret;
}
