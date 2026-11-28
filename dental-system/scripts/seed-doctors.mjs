import assert from 'node:assert/strict';import fs from 'node:fs';
const base=process.argv.includes('--cloud')?'http://47.104.225.222/api':'http://127.0.0.1:8080/api';let cookie='';
async function api(path,method='GET',body){const r=await fetch(base+path,{method,headers:{...(cookie?{Cookie:cookie}:{}),...(body?{'Content-Type':'application/json'}:{})},body:body?JSON.stringify(body):undefined});const set=r.headers.get('set-cookie');if(set)cookie=set.split(';')[0];const data=await r.json();assert.equal(r.status,200,path+' '+JSON.stringify(data));return data;}
await api('/auth/login','POST',{username:'admin',password:'Dental@2026'});
const deps=await api('/admin/departments');const comprehensive=deps.find(d=>d.name==='综合口腔科'),endo=deps.find(d=>d.name==='牙体牙髓科');assert.ok(comprehensive&&endo);
let doctors=await api('/admin/doctors');const definitions=[
 {username:'doctor3',name:'王医生',departmentId:comprehensive.id,title:'副主任医师',specialty:'牙周基础诊疗、口腔检查与预防保健'},
 {username:'doctor4',name:'周医生',departmentId:comprehensive.id,title:'主治医师',specialty:'日常口腔诊疗、洁治及口腔健康维护'},
 {username:'doctor5',name:'赵医生',departmentId:endo.id,title:'副主任医师',specialty:'牙髓疾病诊治、根管治疗及牙体修复'},
 {username:'doctor6',name:'孙医生',departmentId:endo.id,title:'主治医师',specialty:'龋病治疗、树脂充填及牙体缺损修复'}];
for(let i=0;i<definitions.length;i++){const d=definitions[i];if(!doctors.some(x=>x.username===d.username))await api('/admin/doctors','POST',{...d,password:'Dental@2026',phone:'1390001000'+(i+3),enabled:true});}
doctors=(await api('/admin/doctors')).filter(d=>['doctor','doctor2','doctor3','doctor4','doctor5','doctor6'].includes(d.username));assert.equal(doctors.length,6);
const today=new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'});function day(n){const t=new Date(today+'T12:00:00+08:00');t.setUTCDate(t.getUTCDate()+n);return t.toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'});}
const anchor='2026-11-23',elapsed=Math.round((Date.parse(today+'T00:00:00Z')-Date.parse(anchor+'T00:00:00Z'))/86400000),offsets={doctor:0,doctor2:1,doctor3:2,doctor4:3,doctor5:0,doctor6:1};
const isRest=(d,i)=>((elapsed+i+offsets[d.username])%4+4)%4===3;
let schedules=await api('/schedules'),added=0,closed=0,reopened=0;const exceptions=[];
async function status(s,value){await api('/schedules/'+s.id,'PUT',{doctorId:s.doctor_id,workDate:s.work_date,startTime:s.start_time,endTime:s.end_time,capacity:s.capacity,status:value});}
for(const doctor of doctors){for(let i=0;i<7;i++){const date=day(i),existing=schedules.filter(s=>s.doctor_id===doctor.id&&s.work_date===date);
 if(isRest(doctor,i)){
  for(const slot of existing.filter(s=>s.status==='PUBLISHED')){if(slot.capacity-slot.remaining>0){exceptions.push({doctor:doctor.name,date,scheduleId:slot.id,reason:'已有有效预约，保留原时段待人工协调'});continue;}await status(slot,'CLOSED');closed++;}
  continue;
 }
 for(const [start,end] of [['09:00:00','12:00:00'],['14:00:00','18:00:00']]){const match=existing.find(s=>s.start_time===start&&s.end_time===end);if(match){if(match.status==='CLOSED'){await status(match,'PUBLISHED');reopened++;}continue;}if(existing.some(s=>s.start_time<end&&s.end_time>start))continue;await api('/schedules','POST',{doctorId:doctor.id,workDate:date,startTime:start,endTime:end,capacity:8,status:'PUBLISHED'});added++;}
}}
schedules=await api('/schedules');const catalog=await api('/public/catalog');
const report={base,date:today,cycle:'连续出诊3天、休息1天',anchor,added,closed,reopened,exceptions,doctors:doctors.map(d=>({id:d.id,username:d.username,name:d.name,department:d.department_name,workDates:Array.from({length:7},(_,i)=>i).filter(i=>!isRest(d,i)).map(day),restDates:Array.from({length:7},(_,i)=>i).filter(i=>isRest(d,i)).map(day),publishedSlots:schedules.filter(s=>s.doctor_id===d.id&&s.work_date>=today&&s.work_date<=day(6)&&s.status==='PUBLISHED').length}))};
for(const d of doctors){for(let i=0;i<7;i++){const slots=schedules.filter(s=>s.doctor_id===d.id&&s.work_date===day(i)&&s.status==='PUBLISHED');if(isRest(d,i))assert.ok(slots.every(s=>exceptions.some(e=>e.scheduleId===s.id)));else assert.ok(slots.length>=2);if(isRest(d,i)&&!exceptions.some(e=>e.doctor===d.name&&e.date===day(i)))assert.ok(!catalog.schedules.some(s=>s.doctor_id===d.id&&s.work_date===day(i)));}}
for(const dep of [comprehensive,endo])for(let i=0;i<7;i++)assert.ok(schedules.some(s=>doctors.some(d=>d.id===s.doctor_id&&d.department_id===dep.id)&&s.work_date===day(i)&&s.status==='PUBLISHED'),'每个科室每天至少有一名医生出诊');
await api('/auth/logout','POST');await api('/auth/login','POST',{username:'doctor3',password:'Dental@2026'});const mine=await api('/schedules');const own=doctors.find(d=>d.username==='doctor3');assert.ok(mine.every(s=>s.doctor_id===own.id));
fs.mkdirSync('.build-cache',{recursive:true});fs.writeFileSync('.build-cache/doctors-'+(process.argv.includes('--cloud')?'cloud':'local')+'.json',JSON.stringify(report,null,2));console.log(JSON.stringify({status:'PASS',...report}));