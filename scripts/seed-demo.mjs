import fs from 'node:fs';
import assert from 'node:assert/strict';
const base='http://127.0.0.1:8080/api';
const password='Dental@2026';
const today=new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'});
const time=new Date().toLocaleTimeString('en-GB',{timeZone:'Asia/Shanghai',hour12:false});
const datePlus=n=>{const d=new Date(today+'T12:00:00+08:00');d.setUTCDate(d.getUTCDate()+n);return d.toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'});};
const paidAt=()=>new Date().toLocaleString('sv-SE',{timeZone:'Asia/Shanghai'}).replace(' ','T');
function session(){let cookie='';return async(path,method='GET',body)=>{const r=await fetch(base+path,{method,headers:{...(body?{'Content-Type':'application/json'}:{}),...(cookie?{Cookie:cookie}:{})},body:body?JSON.stringify(body):undefined});const set=r.headers.get('set-cookie');if(set)cookie=set.split(';')[0];const data=await r.json();if(!r.ok)throw new Error(method+' '+path+' '+r.status+' '+(data.message||''));return data;};}
const admin=session();await admin('/auth/login','POST',{username:'admin',password});
const doctorRows=await admin('/admin/doctors');const doctors=[];
for(const name of ['doctor','doctor2']){const row=doctorRows.find(x=>x.username===name);assert.ok(row,'需要已有演示医生 '+name);const api=session();await api('/auth/login','POST',{username:name,password});doctors.push({...row,api});}
const names=['林悦','周宁','陈曦','李辰','王晴','赵宇','刘欣','孙泽','吴桐','郑琳','冯瑞','许诺','何安','高远','宋雅','唐亦','邹语','陆鸣','沈星','顾言'];
const patients=[];const initial=await admin('/admin/patients');
for(let i=0;i<20;i++){
 const username='demo_patient'+String(i+1).padStart(2,'0'),api=session();
 if(!initial.some(x=>x.username===username))await admin('/auth/register','POST',{username,password,name:names[i],phone:'1390000'+String(i+1).padStart(4,'0')});
 await api('/auth/login','POST',{username,password});
 const me=await api('/auth/me');
 await api('/auth/me','PUT',{name:me.name,phone:me.phone,gender:i%2?'男':'女',birthday:(1990+i%12)+'-06-15',allergy:'无已知药物及食物过敏史'});
 patients.push({username,api});
}
const services=(await admin('/admin/services')).filter(x=>x.enabled);const drugs=(await admin('/admin/drugs')).filter(x=>x.enabled);assert.ok(services.length&&drugs.length);
let schedules=await admin('/schedules');
async function ensureSchedule(doc,date,start,end){let s=schedules.find(x=>x.doctor_id===doc.id&&x.work_date===date&&x.start_time===start&&x.end_time===end&&x.status==='PUBLISHED');if(!s){const conflict=schedules.some(x=>x.doctor_id===doc.id&&x.work_date===date&&x.start_time<end&&x.end_time>start);if(conflict)return null;const made=await admin('/schedules','POST',{doctorId:doc.id,workDate:date,startTime:start,endTime:end,capacity:20,status:'PUBLISHED'});schedules=await admin('/schedules');s=schedules.find(x=>x.id===made.id);}return s;}
const todaySchedules=[];
for(const doc of doctors){
 let s=schedules.find(x=>x.doctor_id===doc.id&&x.work_date===today&&x.end_time>time&&x.remaining>=12&&x.status==='PUBLISHED');
 if(!s){for(const [start,end] of [['09:00:00','12:00:00'],['14:00:00','18:00:00'],['18:01:00','23:59:59']]){if(end<=time)continue;const candidate=await ensureSchedule(doc,today,start,end);if(candidate&&candidate.remaining>=12){s=candidate;break;}}}
 if(!s){s=schedules.find(x=>x.doctor_id===doc.id&&x.work_date===today&&x.end_time>time&&x.status==='PUBLISHED');if(s){const used=s.capacity-s.remaining;if(s.capacity<used+12){await admin('/schedules/'+s.id,'PUT',{doctorId:doc.id,workDate:today,startTime:s.start_time,endTime:s.end_time,capacity:used+12,status:'PUBLISHED'});}}}
 assert.ok(s,'今天没有足够可用时段，请在后台为演示医生发布排班');todaySchedules.push(s);
 for(let day=1;day<=7;day++){await ensureSchedule(doc,datePlus(day),'09:00:00','12:00:00');await ensureSchedule(doc,datePlus(day),'14:00:00','18:00:00');}
}
async function ensureAppointment(p,s){const old=(await p.api('/appointments')).find(x=>x.schedule_id===s.id);if(old)return old;const made=await p.api('/appointments','POST',{scheduleId:s.id,phone:(await p.api('/auth/me')).phone});return(await p.api('/appointments')).find(x=>x.id===made.id);}
const scenarios=[
 {chiefComplaint:'定期口腔检查。',presentIllness:'距上次口腔检查半年，目前无牙痛、牙龈出血及咀嚼不适。',examination:'牙列完整，牙齿无明显龋损及松动，牙龈颜色正常，后牙区可见少量菌斑。',diagnosis:'口腔常规检查；局部菌斑堆积。',treatment:'完成全口检查、牙周基础评估与口腔卫生指导。',advice:'坚持早晚刷牙并清洁牙间隙，每半年复查。'},
 {chiefComplaint:'刷牙时牙龈出血2周。',presentIllness:'近2周刷牙时局部出血，伴口腔异味，无牙齿松动及自发牙痛。',examination:'下前牙舌侧及后牙区牙石沉积，牙龈边缘轻度红肿，探诊出血阳性。',diagnosis:'菌斑性牙龈炎。',treatment:'完成全口牙周基础检查、超声洁治与牙面抛光。',advice:'注意口腔清洁，2周后复查牙龈和菌斑控制情况。'},
 {chiefComplaint:'右下后牙遇冷不适1月。',presentIllness:'近1月右下后牙食物嵌塞，遇冷出现短暂酸痛，无夜间自发痛。',examination:'右下第一磨牙邻面龋损，探诊敏感，叩诊阴性，无松动。',diagnosis:'右下第一磨牙中龋。',treatment:'去除腐质后行树脂充填，调整咬合并抛光。',advice:'保持牙间隙清洁，避免咬硬物，1周后复查修复体。'}
];
async function saveRecord(doc,vid,i){await doc.api('/visits/'+vid+'/record','PUT',{...scenarios[i%scenarios.length],allergy:'无已知药物及食物过敏史'});}

const completed=[],live=[];
for(let i=0;i<16;i++){
 const p=patients[i],doc=doctors[i%2],s=todaySchedules[i%2];let ap=await ensureAppointment(p,s);
 if(ap.status==='BOOKED')await admin('/appointments/'+ap.id+'/arrive','POST');
 if(['BOOKED','ARRIVED'].includes(ap.status))await doc.api('/appointments/'+ap.id+'/start','POST');
 ap=(await p.api('/appointments')).find(x=>x.id===ap.id);const vid=ap.visit_id;assert.ok(vid);
 let detail=await doc.api('/visits/'+vid);
 if(detail.visit.status==='IN_PROGRESS'){
  await saveRecord(doc,vid,i);
  if(!detail.prescriptions.length){const rx=await doc.api('/visits/'+vid+'/prescriptions','POST',{items:[{drugId:drugs[i%drugs.length].id,dose:drugs[i%drugs.length].name.includes('含漱')?'每次10ml，含漱后吐出':'每次0.5g',frequency:drugs[i%drugs.length].name.includes('含漱')?'每日2次':'每日3次',duration:drugs[i%drugs.length].name.includes('含漱')?'5天':'3天',quantity:1}]});if(i%5===0)await doc.api('/prescriptions/'+rx.id+'/void','POST',{reason:'核对后调整治疗方案，原处方作废'});}
  const selected=[services[i%services.length]];if(i%3===0&&services.length>1)selected.push(services[(i+1)%services.length]);
  await doc.api('/visits/'+vid+'/bill','POST',{items:selected.map(x=>({serviceItemId:x.id,quantity:1}))});
 }
 detail=await doc.api('/visits/'+vid);if(detail.visit.status==='IN_PROGRESS'){await doc.api('/visits/'+vid+'/finish','POST');detail=await doc.api('/visits/'+vid);}const bill=detail.bills[0];assert.ok(bill);
 if(i<12&&bill.status==='UNPAID')await admin('/bills/'+bill.id+'/payments','POST',{amount:bill.amount,method:['现金','微信','支付宝','银行卡'][i%4],paidAt:paidAt()});
 let feedback=(await p.api('/feedback')).find(x=>x.visit_id===vid);
 if(!feedback){const f=await p.api('/feedback','POST',{type:'REVIEW',visitId:vid,rating:i%3+3,content:''+['预约安排清楚，能够提前查看就诊时间。','就诊后可以查询收费明细，信息清晰。','希望候诊提示更加及时，便于安排时间。','电子病历与处方查询方便。'][i%4]});feedback={id:f.id,status:'PENDING'};}
 if(feedback.status==='PENDING'&&i%3!==0)await admin('/feedback/'+feedback.id,'PUT',{status:i%3===1?'PROCESSING':'RESOLVED',reply:i%3===1?'已收到，正在核实相关安排。':'已核实并回复，感谢你的意见。'});
 completed.push({username:p.username,appointmentId:ap.id,visitId:vid,billId:bill.id});
 console.log('已准备完整就诊示例 '+(i+1)+'/16');
}
for(let i=16;i<20;i++){
 const p=patients[i],doc=doctors[i%2];let ap=await ensureAppointment(p,todaySchedules[i%2]);
 if(ap.status==='BOOKED')await admin('/appointments/'+ap.id+'/arrive','POST');
 if(i>=18){ap=(await p.api('/appointments')).find(x=>x.id===ap.id);if(ap.status==='ARRIVED')await doc.api('/appointments/'+ap.id+'/start','POST');ap=(await p.api('/appointments')).find(x=>x.id===ap.id);if(ap.status==='IN_PROGRESS')await saveRecord(doc,ap.visit_id,i);}
 live.push(ap.id);
}
for(let i=0;i<10;i++){const p=patients[i],doc=doctors[i%2];const s=schedules.find(x=>x.doctor_id===doc.id&&x.work_date===datePlus(1)&&x.start_time==='09:00:00'&&x.status==='PUBLISHED');assert.ok(s);const ap=await ensureAppointment(p,s);if(i>=8&&ap.status==='BOOKED')await p.api('/appointments/'+ap.id+'/cancel','POST');}
const allAppointments=await admin('/appointments'),allBills=await admin('/bills'),allFeedback=await admin('/feedback');
const patientNames=new Set((await admin('/admin/patients')).filter(x=>/^demo_patient\d\d$/.test(x.username)).map(x=>x.id));
const aps=allAppointments.filter(x=>patientNames.has(x.patient_id)),bills=allBills.filter(x=>patientNames.has(x.patient_id)),feedback=allFeedback.filter(x=>patientNames.has(x.patient_id));
const byStatus=rows=>Object.fromEntries([...new Set(rows.map(x=>x.status))].map(status=>[status,rows.filter(x=>x.status===status).length]));
assert.ok(patientNames.size>=20);assert.ok(aps.length>=30);assert.ok(bills.length>=16);assert.ok(feedback.length>=16);
for(const p of patients.slice(0,16)){const v=(await p.api('/visits')).filter(x=>x.status==='COMPLETED');assert.ok(v.length);const detail=await p.api('/visits/'+v[0].id);assert.ok(detail.record&&detail.prescriptions.length&&detail.bills.length);const bill=detail.bills[0];assert.equal(bill.amount,bill.items.reduce((sum,x)=>sum+x.quantity*x.unit_price,0));assert.equal(bill.status==='PAID',bill.payments.length===1);if(bill.payments.length)assert.equal(bill.payments[0].amount,bill.amount);}
const report={date:today,patients:patientNames.size,appointments:aps.length,appointmentStatuses:byStatus(aps),completedVisits:completed.length,bills:bills.length,billStatuses:byStatus(bills),feedback:feedback.length,feedbackStatuses:byStatus(feedback),completed,live};
fs.mkdirSync('.build-cache',{recursive:true});fs.writeFileSync('.build-cache/demo-data-result.json',JSON.stringify(report,null,2));console.log('PASS '+JSON.stringify({...report,completed:undefined,live:undefined}));
await admin('/admin/demo-reports','POST');
