import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
const require=createRequire(import.meta.url);
const {chromium}=require('C:/Users/Jingy/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright');
const browser=await chromium.launch({channel:'msedge',headless:true});
const errors=[];
async function login(path,username){const c=await browser.newContext({viewport:{width:1440,height:1000}});const p=await c.newPage();p.on('pageerror',e=>errors.push(e.message));await p.goto('http://127.0.0.1:8080'+path+'#login');await p.getByLabel(/^账号/).fill(username);await p.getByLabel(/^密码/).fill('Dental@2026');await p.getByRole('button',{name:'登录',exact:true}).click();await p.locator('.user-button').waitFor();return p;}
async function modal(p){const m=p.locator('.modal');await m.getByRole('button',{name:'确认',exact:true}).click();await m.waitFor({state:'hidden'});}
async function get(p,path){const r=await p.request.get('http://127.0.0.1:8080/api'+path);assert.equal(r.status(),200);return r.json();}
try{
const p=await login('/user/index.html','patient'),a=await login('/admin/index.html','admin');
await p.getByRole('button',{name:'我的账单',exact:true}).click();await p.locator('td .status.PAID').first().waitFor();
await p.getByRole('button',{name:'反馈评价',exact:true}).click();await p.getByRole('button',{name:/提交反馈/}).click();const message='浏览器界面演示反馈 '+Date.now();await p.getByLabel(/^反馈内容/).fill(message);await modal(p);
await a.getByRole('button',{name:/反馈处理$/}).click();const card=a.locator('article').filter({hasText:message});await card.getByRole('button',{name:/处理/}).click();await a.getByLabel(/^处理回复/).fill('已核实，谢谢你的意见。');await modal(a);await p.reload();await p.getByText('已核实，谢谢你的意见。',{exact:false}).first().waitFor();
const created=await a.request.post('http://127.0.0.1:8080/api/admin/banners',{data:{title:'图片上传演示',subtitle:'用于课程功能验证',sortOrder:99,published:false}});assert.equal(created.status(),200);const banner=await created.json();
const {readFileSync}=require('node:fs');const image=readFileSync('.build-cache/screens/patient-home.png');const upload=await a.request.post('http://127.0.0.1:8080/api/banners/'+banner.id+'/image',{multipart:{file:{name:'demo.png',mimeType:'image/png',buffer:image}}});assert.equal(upload.status(),200);assert.equal((await p.request.get('http://127.0.0.1:8080/api/public/banners/'+banner.id+'/image')).status(),404);
assert.equal((await a.request.put('http://127.0.0.1:8080/api/admin/banners/'+banner.id,{data:{title:'图片上传演示',subtitle:'用于课程功能验证',sortOrder:99,published:true}})).status(),200);assert.equal((await p.request.get('http://127.0.0.1:8080/api/public/banners/'+banner.id+'/image')).status(),200);
assert.equal((await p.request.post('http://127.0.0.1:8080/api/banners/'+banner.id+'/image',{multipart:{file:{name:'demo.png',mimeType:'image/png',buffer:image}}})).status(),403);
await a.request.put('http://127.0.0.1:8080/api/admin/banners/'+banner.id,{data:{title:'图片上传演示',subtitle:'用于课程功能验证',sortOrder:99,published:false}});
assert.deepEqual(errors,[]);console.log('PASS: 收款状态展示、反馈提交/回复/查询、轮播图片上传和发布权限。');
}catch(e){console.error(e);process.exitCode=1;}finally{await browser.close();}