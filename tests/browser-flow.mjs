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
const username='ui_'+Date.now();const registration=await fetch('http://127.0.0.1:8080/api/auth/register',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username,password:'Dental@2026',name:'页面流程演示患者',phone:'13800138000'})});assert.equal(registration.status,200);
const p=await login('/user/index.html',username),a=await login('/admin/index.html','admin'),d=await login('/admin/index.html','doctor');
if(!(await get(p,'/appointments')).some(x=>x.status==='BOOKED'&&x.doctor_id===1)){await p.getByRole('button',{name:'预约挂号',exact:true}).click();await p.locator('.filterbar select').nth(1).selectOption('1');await p.getByRole('button',{name:'预约',exact:true}).first().click();await modal(p);}
const aps=await get(p,'/appointments');const ap=aps.filter(x=>x.status==='BOOKED'&&x.doctor_id===1).sort((x,y)=>y.id-x.id)[0];assert.ok(ap);console.log('预约成功',ap.id);
await a.getByRole('button',{name:/预约与到诊$/}).click();const ar=a.getByRole('row').filter({has:a.getByRole('cell',{name:String(ap.id),exact:true})});await ar.getByRole('button',{name:'登记到诊',exact:true}).click();await modal(a);console.log('到诊登记成功');
await d.getByRole('button',{name:/候诊与接诊$/}).click();const dr=d.getByRole('row').filter({has:d.getByRole('cell',{name:String(ap.id),exact:true})});await dr.getByRole('button',{name:'开始接诊',exact:true}).click();await d.getByRole('heading',{name:'本次病历',exact:true}).waitFor();
await d.getByLabel(/^主诉/).fill('浏览器界面流程演示');await d.getByLabel(/^检查结果/).fill('课程演示检查结果');await d.getByLabel(/^诊断/).fill('课程演示诊断');await d.getByRole('button',{name:'保存病历',exact:true}).click();await d.locator('.toast').filter({hasText:'病历已保存'}).waitFor();console.log('病历保存成功');
const vid=Number(new URL(d.url()).hash.split('/')[1]);
await d.locator('.upload-button input').setInputFiles('.build-cache/screens/patient-home.png');await d.locator('.attachments a').first().waitFor();const details=await get(p,'/visits/'+vid);assert.equal(details.attachments.length,1);const aid=details.attachments[0].id;assert.equal((await p.request.get('http://127.0.0.1:8080/api/attachments/'+aid)).status(),200);assert.equal((await a.request.get('http://127.0.0.1:8080/api/attachments/'+aid)).status(),403);console.log('附件上传与权限验证通过');
await d.getByRole('button',{name:'诊疗费用',exact:true}).last().click();await d.locator('.charge-line select').selectOption('1');await d.getByRole('button',{name:'确认费用并完成就诊',exact:true}).click();await modal(d);await d.getByText('应收 ¥30.00',{exact:true}).waitFor();
const bill=(await get(p,'/bills')).find(x=>x.visit_id===vid);assert.ok(bill);await a.getByRole('button',{name:/账单与收款$/}).click();const br=a.getByRole('row').filter({has:a.getByRole('cell',{name:String(bill.id),exact:true})});await br.getByRole('button',{name:'登记收款',exact:true}).click();assert.equal(Number(await a.getByLabel(/^实收金额/).inputValue()),30);await modal(a);console.log('诊疗与收款成功',vid,bill.id);
await p.getByRole('button',{name:'我的账单',exact:true}).click();await p.locator('td .status.PAID').first().waitFor();
await p.getByRole('button',{name:'反馈评价',exact:true}).click();await p.getByRole('button',{name:/提交反馈/}).click();const message='浏览器界面演示反馈 '+Date.now();await p.getByLabel(/^反馈内容/).fill(message);await modal(p);
await a.getByRole('button',{name:/反馈处理$/}).click();const card=a.locator('article').filter({hasText:message});await card.getByRole('button',{name:/处理/}).click();await a.getByLabel(/^处理回复/).fill('已核实，谢谢你的意见。');await modal(a);await p.reload();await p.getByText('已核实，谢谢你的意见。',{exact:false}).first().waitFor();
assert.deepEqual(errors,[]);console.log('PASS: 浏览器完整流程、附件权限、反馈回复；无页面运行错误。');
}catch(e){console.error(e);process.exitCode=1;}finally{await browser.close();}