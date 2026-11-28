import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {mkdirSync} from 'node:fs';
const require=createRequire(import.meta.url);
const {chromium}=require('C:/Users/Jingy/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright');
const browser=await chromium.launch({channel:'msedge',headless:true});
mkdirSync('.build-cache/screens',{recursive:true});
const errors=[];
async function login(page,path,username){page.on('pageerror',e=>errors.push(e.message));await page.goto('http://127.0.0.1:8080'+path);await page.getByLabel(/^账号/).fill(username);await page.getByLabel(/^密码/).fill('Dental@2026');await page.getByRole('button',{name:'登录',exact:true}).click();await page.locator('.user-button').waitFor();}
const patient=await browser.newPage({viewport:{width:1440,height:1000}});
await patient.goto('http://127.0.0.1:8080/user/index.html');await patient.getByRole('heading',{name:'让每次就诊更从容'}).waitFor();await patient.screenshot({path:'.build-cache/screens/patient-home.png',fullPage:true});
await login(patient,'/user/index.html#login','patient');await patient.getByRole('button',{name:'预约挂号',exact:true}).click();await patient.getByRole('heading',{name:'选择适合你的就诊安排'}).waitFor();await patient.getByRole('button',{name:'预约',exact:true}).first().click();await patient.getByRole('heading',{name:'确认预约',exact:true}).waitFor();await patient.screenshot({path:'.build-cache/screens/patient-booking.png',fullPage:true});await patient.getByRole('button',{name:'返回',exact:true}).click();
const staffContext=await browser.newContext({viewport:{width:1440,height:1000}});const staff=await staffContext.newPage();await login(staff,'/admin/index.html#login','admin');await staff.getByRole('heading',{name:'诊所管理员，工作顺利'}).waitFor();await staff.screenshot({path:'.build-cache/screens/admin-dashboard.png',fullPage:true});
await staff.getByRole('button',{name:/账单与收款$/}).click();await staff.getByRole('button',{name:'明细',exact:true}).first().waitFor();await staff.screenshot({path:'.build-cache/screens/admin-bills.png',fullPage:true});
await staff.getByRole('button',{name:/医生管理$/}).click();await staff.getByRole('button',{name:'新增',exact:false}).click();await staff.getByRole('heading',{name:'新增医生管理'}).waitFor();await staff.getByRole('button',{name:'返回',exact:true}).click();
const doctorContext=await browser.newContext({viewport:{width:1440,height:1000}});const doc=await doctorContext.newPage();await login(doc,'/admin/index.html#login','doctor');await doc.getByRole('button',{name:/病历与处方$/}).click();await doc.goto('http://127.0.0.1:8080/admin/index.html#visit/2');await doc.getByRole('heading',{name:'本次病历',exact:true}).waitFor();await doc.screenshot({path:'.build-cache/screens/doctor-record.png',fullPage:true});
await doc.getByRole('button',{name:'处方',exact:true}).click();await doc.getByText(/处方 #/).first().waitFor();await doc.getByRole('button',{name:'诊疗费用',exact:true}).last().click();await doc.getByText('应收 ¥210.00',{exact:true}).waitFor();
await patient.setViewportSize({width:390,height:844});await patient.goto('http://127.0.0.1:8080/user/index.html');await patient.getByRole('heading',{name:'让每次就诊更从容'}).waitFor();await patient.screenshot({path:'.build-cache/screens/patient-mobile.png',fullPage:true});
assert.deepEqual(errors,[]);console.log('PASS: 患者首页/预约确认、管理员总览/账单/医生表单、医生病历/处方/费用与手机布局；无浏览器运行错误。');await browser.close();