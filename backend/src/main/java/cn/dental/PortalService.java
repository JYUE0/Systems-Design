package cn.dental;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.dao.DuplicateKeyException;
import static cn.dental.Db.id;
import static cn.dental.Input.*;
import static cn.dental.ApiError.require;
@Service @Transactional(isolation=Isolation.READ_COMMITTED)
public class PortalService {
 final Db db;final Auth auth;final ClinicService clinic;
 PortalService(Db db,Auth auth,ClinicService clinic){this.db=db;this.auth=auth;this.clinic=clinic;}
 public List<Map<String,Object>> slots(){
  String[][] services={{"ORAL_IMAGING","口腔影像检查"},{"PERIODONTAL_EXAM","牙周检查"}};
  for(var service:services)for(int i=0;i<7;i++)for(String start:new String[]{"09:00:00","14:00:00"}){
   var date=LocalDate.now().plusDays(i);String end=start.startsWith("09")?"12:00:00":"18:00:00";
   if(db.count("SELECT COUNT(*) FROM technical_slot WHERE service_code=? AND work_date=? AND start_time=?",service[0],date,start)==0)try{db.insert("INSERT INTO technical_slot(service_code,service_name,work_date,start_time,end_time) VALUES(?,?,?,?,?)",service[0],service[1],date,start,end);}catch(DuplicateKeyException ignored){}
  }
  return db.list("SELECT s.*,(s.capacity-(SELECT COUNT(*) FROM technical_appointment a WHERE a.slot_id=s.id AND a.status<>'CANCELLED')) remaining FROM technical_slot s WHERE s.status='PUBLISHED' AND s.work_date>=? ORDER BY s.work_date,s.start_time,s.id",LocalDate.now()).stream().filter(s->LocalDate.parse(s.get("work_date").toString()).atTime(LocalTime.parse(s.get("end_time").toString())).isAfter(LocalDateTime.now())).toList();
 }
 public List<Map<String,Object>> technical(Map<String,Object>u){
  String sql="SELECT ap.*,s.service_name,s.service_code,s.work_date,s.start_time,s.end_time,a.name patient_name,a.phone FROM technical_appointment ap JOIN technical_slot s ON s.id=ap.slot_id JOIN patient p ON p.id=ap.patient_id JOIN account a ON a.id=p.account_id";
  return "PATIENT".equals(u.get("role"))?db.list(sql+" WHERE ap.patient_id=? ORDER BY s.work_date DESC,ap.id DESC",auth.patient(u)):db.list(sql+" ORDER BY s.work_date DESC,ap.id DESC");
 }
 public long bookTechnical(Map<String,Object>u,Map<String,Object>b){
  long patient=auth.patient(u),slot=number(b,"slotId");db.one("SELECT id FROM patient WHERE id=? FOR UPDATE",patient);var s=db.one("SELECT * FROM technical_slot WHERE id=? FOR UPDATE",slot);
  require("PUBLISHED".equals(s.get("status"))&&LocalDate.parse(s.get("work_date").toString()).atTime(LocalTime.parse(s.get("end_time").toString())).isAfter(LocalDateTime.now()),"该医技时段不可预约");
  require(db.count("SELECT COUNT(*) FROM technical_appointment WHERE patient_id=? AND slot_id=? AND status<>'CANCELLED'",patient,slot)==0,"已存在该医技时段的预约");
  require(db.count("SELECT COUNT(*) FROM technical_appointment WHERE slot_id=? AND status<>'CANCELLED'",slot)<id(s,"capacity"),"该医技时段号源已满");
  return db.insert("INSERT INTO technical_appointment(patient_id,slot_id) VALUES(?,?)",patient,slot);
 }
 public void changeTechnical(Map<String,Object>u,long aid,String operation){
  var ap=db.one("SELECT ap.*,s.work_date FROM technical_appointment ap JOIN technical_slot s ON s.id=ap.slot_id WHERE ap.id=? FOR UPDATE",aid);
  if("PATIENT".equals(u.get("role"))&&id(ap,"patient_id")!=auth.patient(u))throw new ApiError(403,"只能操作本人医技预约");
  if(operation.equals("cancel")){require("BOOKED".equals(ap.get("status")),"仅可取消尚未报到的医技预约");db.one("SELECT id FROM technical_slot WHERE id=? FOR UPDATE",ap.get("slot_id"));db.update("UPDATE technical_appointment SET status='CANCELLED' WHERE id=?",aid);}
  else if(operation.equals("arrive")){require("BOOKED".equals(ap.get("status")),"该预约已报到或不可报到");require(ap.get("work_date").toString().equals(LocalDate.now().toString()),"请在预约当日报到");db.update("UPDATE technical_appointment SET status='ARRIVED' WHERE id=?",aid);}
  else {require("ADMIN".equals(u.get("role")),"无此操作权限");require("ARRIVED".equals(ap.get("status")),"请先登记医技到诊");db.update("UPDATE technical_appointment SET status='COMPLETED' WHERE id=?",aid);}
 }
 public void checkIn(Map<String,Object>u,long aid){var ap=db.one("SELECT patient_id FROM appointment WHERE id=? FOR UPDATE",aid);if(id(ap,"patient_id")!=auth.patient(u))throw new ApiError(403,"只能报到本人的预约");clinic.arrive(aid);}
 public List<Map<String,Object>> reports(Map<String,Object>u){return db.list("SELECT r.*,a.name issuer_name,p.name patient_name FROM patient_report r JOIN account a ON a.id=r.issued_by JOIN patient pat ON pat.id=r.patient_id JOIN account p ON p.id=pat.account_id WHERE r.patient_id=? ORDER BY r.issued_at DESC,r.id DESC",auth.patient(u));}
 public Object report(Map<String,Object>u,long rid){var row=db.one("SELECT r.*,a.name issuer_name FROM patient_report r JOIN account a ON a.id=r.issued_by WHERE r.id=?",rid);if(id(row,"patient_id")!=auth.patient(u))throw new ApiError(403,"只能查看本人报告");return row;}
 public List<Map<String,Object>> visitReports(Map<String,Object>u,long vid){clinic.ownedVisit(u,vid,false);return db.list("SELECT r.*,a.name issuer_name FROM patient_report r JOIN account a ON a.id=r.issued_by WHERE r.visit_id=? ORDER BY r.id DESC",vid);}
 public long createReport(Map<String,Object>u,long vid,Map<String,Object>b){var visit=clinic.ownedVisit(u,vid,false);return db.insert("INSERT INTO patient_report(patient_id,visit_id,report_type,title,findings,conclusion,advice,issued_by) VALUES(?,?,?,?,?,?,?,?)",visit.get("patient_id"),vid,text(b,"reportType",30),text(b,"title",200),text(b,"findings",10000),text(b,"conclusion",10000),optional(b,"advice"),u.get("id"));}
 public Object card(Map<String,Object>u){long pid=auth.patient(u);var p=db.one("SELECT p.gender,p.birthday,a.name,a.phone FROM patient p JOIN account a ON a.id=p.account_id WHERE p.id=?",pid);return Map.of("number",String.format("DENTAL-%08d",pid),"name",p.get("name"),"phone",p.get("phone"),"gender",p.get("gender"),"scope","院内就诊识别","clinic","口腔诊所");}
 public Object demoReports(){
  int inserted=0;
  var patients=db.list("SELECT p.id,a.id account_id,a.username,a.name,p.allergy FROM patient p JOIN account a ON a.id=p.account_id");
  for(var p:patients){String username=p.get("username").toString();if(!username.matches("demo_patient(0[1-9]|1[0-9]|20)")&&!username.startsWith("qa_")&&!username.startsWith("sample_today_")&&!username.startsWith("qa_"))continue;
   String name=p.get("name").toString().replace("（演示）", "").replace("(演示)", "").replace("课程演示", "").replace("演示", "");db.update("UPDATE account SET name=? WHERE id=?",name,p.get("account_id"));
   String allergy=Objects.toString(p.get("allergy"),"");if(allergy.isBlank()||allergy.contains("演示")||allergy.contains("虚构"))db.update("UPDATE patient SET allergy='无已知药物及食物过敏史' WHERE id=?",p.get("id"));
   for(var f:db.list("SELECT id,content,reply FROM feedback WHERE patient_id=?",p.get("id")))db.update("UPDATE feedback SET content=?,reply=? WHERE id=?",clean(Objects.toString(f.get("content"),"")),f.get("reply")==null?null:clean(f.get("reply").toString()),f.get("id"));
  }
  var visits=db.list("SELECT v.id,v.status,ap.patient_id,d.account_id,a.username FROM visit v JOIN appointment ap ON ap.id=v.appointment_id JOIN patient p ON p.id=ap.patient_id JOIN account a ON a.id=p.account_id JOIN schedule s ON s.id=ap.schedule_id JOIN doctor d ON d.id=s.doctor_id ORDER BY v.id");
  String[][] cases={
   {"右下后牙进食嵌塞伴冷刺激不适1月。","近1月右下后牙进食后易嵌塞，遇冷短暂酸痛，刺激去除后缓解；无夜间自发痛及面部肿胀。","右下第一磨牙邻面龋损，探诊敏感，叩诊阴性，牙齿无松动；牙龈边缘可见少量菌斑。","右下第一磨牙中龋。","完成口腔检查及龋损评估，去除腐质后行树脂充填，调整咬合并抛光，患者试咬无明显不适。","保持牙面及牙间隙清洁，避免用患牙咬硬物；1周后复查修复体和咬合情况。","右下第一磨牙邻面可见局限性低密度影，未累及髓腔；根尖周未见明显异常透射影。","右下第一磨牙邻面龋，根尖周未见明显异常。"},
   {"刷牙时牙龈出血2周。","近2周刷牙时牙龈局部出血，伴口腔异味；无自发出血、明显牙痛及牙齿松动。","下前牙舌侧及后牙区牙石沉积，牙龈边缘轻度红肿，探诊出血阳性；牙齿无明显松动。","菌斑性牙龈炎。","完成全口牙周基础检查、超声洁治与牙面抛光，讲解巴氏刷牙法和牙线使用方法。","洁治后注意口腔清洁，短期内避免过冷过热刺激，2周后复查牙龈出血及菌斑控制情况。","牙槽骨高度基本正常，根尖周骨质结构清晰；下前牙区可见牙颈部牙石影。","牙槽骨未见明显吸收，根尖周未见明显异常。"},
   {"定期口腔健康检查。","距上次口腔检查约半年，目前无牙痛、牙龈出血及咀嚼不适，要求了解口腔健康情况。","牙列完整，牙齿无明显龋损及松动，咬合关系基本正常；牙龈颜色正常，后牙区少量菌斑。","口腔常规检查，局部菌斑堆积。","完成全口口腔检查、牙周基础评估与口腔卫生指导，建立本次口腔检查记录。","每日早晚刷牙并清洁牙间隙，每半年进行一次口腔检查；出现疼痛、出血等不适时及时复诊。","牙体及根尖周结构清晰，牙周膜间隙均匀，牙槽骨高度未见明显异常。","所查牙体、根尖周及牙槽骨未见明显异常。"}
  };
  for(var v:visits){String username=v.get("username").toString();if(!username.matches("demo_patient(0[1-9]|1[0-9]|20)")&&!username.startsWith("sample_today_")&&!username.startsWith("qa_"))continue;
   var records=db.list("SELECT * FROM medical_record WHERE visit_id=?",v.get("id"));if(records.isEmpty())continue;var record=records.get(0);
   String billed=db.list("SELECT bi.item_name FROM bill_item bi JOIN bill b ON b.id=bi.bill_id WHERE b.visit_id=?",v.get("id")).toString();var detail=cases[billed.contains("树脂")?0:billed.contains("洁牙")?1:2];
   String old=record.toString();if(old.contains("演示")||old.contains("虚构")||old.contains("示例")||old.contains("模拟"))db.update("UPDATE medical_record SET chief_complaint=?,present_illness=?,allergy=?,examination=?,diagnosis=?,treatment=?,advice=? WHERE visit_id=?",detail[0],detail[1],"无已知药物及食物过敏史",detail[2],detail[3],detail[4],detail[5],v.get("id"));
   for(var rx:db.list("SELECT pi.*,d.name drug_name FROM prescription_item pi JOIN drug d ON d.id=pi.drug_id JOIN prescription pr ON pr.id=pi.prescription_id WHERE pr.visit_id=?",v.get("id")))if(rx.toString().contains("演示")){boolean rinse=rx.get("drug_name").toString().contains("含漱");db.update("UPDATE prescription_item SET dose=?,frequency=?,duration=? WHERE id=?",rinse?"每次10ml，含漱后吐出":"每次0.5g",rinse?"每日2次":"每日3次",rinse?"5天":"3天",rx.get("id"));}
   db.update("UPDATE prescription SET void_reason='处方核对后调整治疗方案，原处方作废' WHERE visit_id=? AND void_reason LIKE '%演示%'",v.get("id"));
   if(!"COMPLETED".equals(v.get("status")))continue;
   String[][] templates={{"IMAGING","口内影像检查报告",detail[6],detail[7],detail[5]},{"EXAM","口腔检查报告",detail[2],detail[3],detail[5]}};
   for(var t:templates){var existing=db.list("SELECT id FROM patient_report WHERE visit_id=? AND report_type=? AND is_demo=TRUE",v.get("id"),t[0]);
    if(existing.isEmpty()){db.insert("INSERT INTO patient_report(patient_id,visit_id,report_type,title,findings,conclusion,advice,issued_by,is_demo) VALUES(?,?,?,?,?,?,?,?,TRUE)",v.get("patient_id"),v.get("id"),t[0],t[1],t[2],t[3],t[4],v.get("account_id"));inserted++;}
    else for(var r:existing)db.update("UPDATE patient_report SET title=?,findings=?,conclusion=?,advice=? WHERE id=?",t[1],t[2],t[3],t[4],r.get("id"));
   }
  }
  return Map.of("created",inserted,"message","就诊资料已完善");
 }
 String clean(String text){return text.replace("【课程演示】", "").replace("【课程虚构演示】", "").replace("（演示）", "").replace("(演示)", "").replace("课程演示：", "");}
}
