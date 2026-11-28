package cn.dental;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static cn.dental.Input.*;
import static cn.dental.Db.id;
import static cn.dental.ApiError.require;
@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class ClinicService {
 final Db db;final Auth auth;
 ClinicService(Db db,Auth auth){this.db=db;this.auth=auth;}
 public static final String SCHEDULE="SELECT s.*,a.name doctor_name,d.title,d.specialty,dep.name department_name,dep.id department_id,(s.capacity-(SELECT COUNT(*) FROM appointment ap WHERE ap.schedule_id=s.id AND ap.status<>'CANCELLED')) remaining FROM schedule s JOIN doctor d ON s.doctor_id=d.id JOIN account a ON d.account_id=a.id JOIN department dep ON d.department_id=dep.id";
 public static final String APPOINT="SELECT ap.*,s.doctor_id,s.work_date,s.start_time,s.end_time,da.name doctor_name,pa.name patient_name,dep.name department_name,v.id visit_id FROM appointment ap JOIN schedule s ON ap.schedule_id=s.id JOIN doctor d ON s.doctor_id=d.id JOIN account da ON d.account_id=da.id JOIN patient p ON ap.patient_id=p.id JOIN account pa ON p.account_id=pa.id JOIN department dep ON d.department_id=dep.id LEFT JOIN visit v ON v.appointment_id=ap.id";
 public static final String VISIT="SELECT v.*,ap.patient_id,s.doctor_id,s.work_date,s.start_time,pa.name patient_name,da.name doctor_name,dep.name department_name FROM visit v JOIN appointment ap ON v.appointment_id=ap.id JOIN schedule s ON ap.schedule_id=s.id JOIN patient p ON p.id=ap.patient_id JOIN account pa ON pa.id=p.account_id JOIN doctor d ON d.id=s.doctor_id JOIN account da ON da.id=d.account_id JOIN department dep ON dep.id=d.department_id";
 public Map<String,Object> catalog(){return Map.of(
  "departments",db.list("SELECT * FROM department WHERE enabled=TRUE"),
  "doctors",db.list("SELECT d.id,d.title,d.specialty,d.department_id,a.name,dep.name department_name FROM doctor d JOIN account a ON a.id=d.account_id JOIN department dep ON dep.id=d.department_id WHERE a.enabled=TRUE AND dep.enabled=TRUE"),
  "schedules",db.list(SCHEDULE+" WHERE s.status='PUBLISHED' AND s.work_date>=CURRENT_DATE AND a.enabled=TRUE AND dep.enabled=TRUE ORDER BY s.work_date,s.start_time").stream().filter(this::availableTime).toList(),
  "services",db.list("SELECT id,name,price FROM service_item WHERE enabled=TRUE ORDER BY id"),
  "calendar",db.list("SELECT s.doctor_id,s.work_date,CASE WHEN SUM(CASE WHEN s.status='PUBLISHED' THEN 1 ELSE 0 END)>0 THEN 'WORKING' ELSE 'REST' END day_status FROM schedule s JOIN doctor d ON d.id=s.doctor_id JOIN account a ON a.id=d.account_id JOIN department dep ON dep.id=d.department_id WHERE s.work_date>=? AND s.work_date<=? AND a.enabled=TRUE AND dep.enabled=TRUE GROUP BY s.doctor_id,s.work_date ORDER BY s.work_date",LocalDate.now(),LocalDate.now().plusDays(6)),
  "announcements",db.list("SELECT id,title,content,created_at FROM announcement WHERE published=TRUE ORDER BY id DESC"),
  "banners",db.list("SELECT id,title,subtitle,CASE WHEN image_key IS NULL THEN NULL ELSE CONCAT('/api/public/banners/',id,'/image') END image_url FROM banner WHERE published=TRUE ORDER BY sort_order,id"));}
 boolean availableTime(Map<String,Object>s){return LocalDate.parse(s.get("work_date").toString()).atTime(LocalTime.parse(s.get("end_time").toString())).isAfter(LocalDateTime.now());}
 Map<String,Object> schedule(long sid){return db.one("SELECT s.*,a.enabled doctor_enabled,dep.enabled department_enabled FROM schedule s JOIN doctor d ON d.id=s.doctor_id JOIN account a ON a.id=d.account_id JOIN department dep ON dep.id=d.department_id WHERE s.id=? FOR UPDATE",sid);}
 void usable(Map<String,Object>s){require("PUBLISHED".equals(s.get("status"))&&Boolean.TRUE.equals(s.get("doctor_enabled"))&&Boolean.TRUE.equals(s.get("department_enabled")),"排班未发布或医生、科室已停用");require(availableTime(s),"该出诊时段已结束");}
 long occupied(long sid){return db.count("SELECT COUNT(*) FROM appointment WHERE schedule_id=? AND status<>'CANCELLED'",sid);}
 void noDuplicate(long pid,Map<String,Object>s,long except){require(db.count("SELECT COUNT(*) FROM appointment ap JOIN schedule s ON s.id=ap.schedule_id WHERE ap.patient_id=? AND ap.id<>? AND ap.status<>'CANCELLED' AND s.doctor_id=? AND s.work_date=? AND s.start_time=? AND s.end_time=?",pid,except,s.get("doctor_id"),s.get("work_date"),s.get("start_time"),s.get("end_time"))==0,"已存在该医生同时段的预约");}
 public long book(Map<String,Object>u,Map<String,Object>b){
  long pid=auth.patient(u),sid=number(b,"scheduleId");db.one("SELECT id FROM patient WHERE id=? FOR UPDATE",pid);
  var s=schedule(sid);usable(s);noDuplicate(pid,s,0);require(occupied(sid)<id(s,"capacity"),"该时段号源已满");
  Long source=null;if(b.get("followupVisitId")!=null){source=number(b,"followupVisitId");var previous=ownedVisit(u,source,false);require("COMPLETED".equals(previous.get("status")),"请选择已完成的本人就诊记录复诊");require(id(previous,"doctor_id")==id(s,"doctor_id"),"复诊请预约原接诊医生");}
  return db.insert("INSERT INTO appointment(patient_id,schedule_id,contact_phone,followup_visit_id) VALUES(?,?,?,?)",pid,sid,Auth.phone(b),source);
 }
 public void cancel(Map<String,Object>u,long aid){
  long pid=auth.patient(u);db.one("SELECT id FROM patient WHERE id=? FOR UPDATE",pid);
  var ap=db.one("SELECT * FROM appointment WHERE id=? FOR UPDATE",aid);if(id(ap,"patient_id")!=pid)throw new ApiError(403,"只能取消本人预约");
  require("BOOKED".equals(ap.get("status")),"当前状态不允许取消");schedule(id(ap,"schedule_id"));
  db.update("UPDATE appointment SET status='CANCELLED',cancelled_at=CURRENT_TIMESTAMP WHERE id=?",aid);
 }
 public void reschedule(long aid,Map<String,Object>b){
  var original=db.one("SELECT * FROM appointment WHERE id=?",aid);long pid=id(original,"patient_id"),target=number(b,"scheduleId");
  db.one("SELECT id FROM patient WHERE id=? FOR UPDATE",pid);var ap=db.one("SELECT * FROM appointment WHERE id=? FOR UPDATE",aid);
  require("BOOKED".equals(ap.get("status")),"仅可调整尚未到诊的有效预约");long old=id(ap,"schedule_id");
  require(old!=target,"目标排班与原排班相同");schedule(Math.min(old,target));var s=schedule(Math.max(old,target));if(target<old)s=schedule(target);
  usable(s);noDuplicate(pid,s,aid);require(occupied(target)<id(s,"capacity"),"目标时段号源已满");
  db.update("UPDATE appointment SET schedule_id=? WHERE id=?",target,aid);
 }
 public void arrive(long aid){var ap=db.one("SELECT * FROM appointment WHERE id=? FOR UPDATE",aid);
  require("BOOKED".equals(ap.get("status")),"该预约已登记或已取消");
  var s=db.one("SELECT work_date FROM schedule WHERE id=?",ap.get("schedule_id"));require(LocalDate.parse(s.get("work_date").toString()).equals(LocalDate.now()),"请于预约当日登记到诊");
  db.update("UPDATE appointment SET status='ARRIVED',arrived_at=CURRENT_TIMESTAMP WHERE id=?",aid);
 }
 public long saveSchedule(Long sid,Map<String,Object>b){
  long did=number(b,"doctorId");db.one("SELECT d.id FROM doctor d JOIN account a ON a.id=d.account_id JOIN department dep ON dep.id=d.department_id WHERE d.id=? AND a.enabled=TRUE AND dep.enabled=TRUE FOR UPDATE",did);
  LocalDate date=LocalDate.parse(text(b,"workDate",10));LocalTime start=LocalTime.parse(text(b,"startTime",8)),end=LocalTime.parse(text(b,"endTime",8));
  require(!date.isBefore(LocalDate.now())&&start.isBefore(end),"日期或时段设置不正确");int cap=positive(b,"capacity");String status=text(b,"status",20);require(Set.of("PUBLISHED","CLOSED").contains(status),"排班状态无效");
  if(sid!=null){var old=db.one("SELECT * FROM schedule WHERE id=? FOR UPDATE",sid);long used=occupied(sid);require(cap>=used,"号源总量不能少于已占用数量");
   if(used>0)require(id(old,"doctor_id")==did&&old.get("work_date").toString().equals(date.toString())&&old.get("start_time").toString().equals(start.toString().length()==5?start+":00":start.toString())&&old.get("end_time").toString().equals(end.toString().length()==5?end+":00":end.toString()),"已有预约，请先协调改约再调整医生或时段");}
  require(db.count("SELECT COUNT(*) FROM schedule WHERE doctor_id=? AND work_date=? AND id<>? AND start_time<? AND end_time>?",did,date,sid==null?0:sid,end,start)==0,"该医生已有冲突排班");
  if(sid==null)return db.insert("INSERT INTO schedule(doctor_id,work_date,start_time,end_time,capacity,status) VALUES(?,?,?,?,?,?)",did,date,start,end,cap,status);
  db.update("UPDATE schedule SET doctor_id=?,work_date=?,start_time=?,end_time=?,capacity=?,status=? WHERE id=?",did,date,start,end,cap,status,sid);return sid;
 }
 public long start(Map<String,Object>u,long aid){var ap=db.one("SELECT ap.*,s.doctor_id FROM appointment ap JOIN schedule s ON s.id=ap.schedule_id WHERE ap.id=? FOR UPDATE",aid);
  if(id(ap,"doctor_id")!=auth.doctor(u))throw new ApiError(403,"不属于本人接诊范围");require("ARRIVED".equals(ap.get("status")),"患者尚未到诊或已开始接诊");
  long vid=db.insert("INSERT INTO visit(appointment_id) VALUES(?)",aid);db.update("UPDATE appointment SET status='IN_PROGRESS' WHERE id=?",aid);return vid;
 }
 public Map<String,Object> ownedVisit(Map<String,Object>u,long vid,boolean edit){
  var v=db.one(VISIT+" WHERE v.id=?",vid);String role=u.get("role").toString();
  boolean access=switch(role){case "PATIENT"->id(v,"patient_id")==auth.patient(u)&&!edit;case "DOCTOR"->id(v,"doctor_id")==auth.doctor(u);case "ADMIN"->!edit&&Boolean.TRUE.equals(u.get("can_view_records"));default->false;};
  if(!access)throw new ApiError(403,"无权访问该就诊资料");
  if(edit){var locked=db.one("SELECT id,status FROM visit WHERE id=? FOR UPDATE",vid);require("IN_PROGRESS".equals(locked.get("status")),"就诊已完成，无法修改病历或新开处方");}return v;
 }
 public Map<String,Object> details(Map<String,Object>u,long vid){
  var v=ownedVisit(u,vid,false);var result=new LinkedHashMap<String,Object>();result.put("visit",v);
  result.put("patient",db.one("SELECT p.gender,p.birthday,p.allergy,a.name,a.phone FROM patient p JOIN account a ON a.id=p.account_id WHERE p.id=?",v.get("patient_id")));
  var records=db.list("SELECT * FROM medical_record WHERE visit_id=?",vid);result.put("record",records.isEmpty()?null:records.get(0));
  result.put("attachments",db.list("SELECT ra.id,ra.filename,ra.size_bytes,ra.uploaded_at FROM record_attachment ra JOIN medical_record mr ON mr.id=ra.record_id WHERE mr.visit_id=?",vid));
  var rx=db.list("SELECT * FROM prescription WHERE visit_id=? ORDER BY id DESC",vid);for(var p:rx)p.put("items",db.list("SELECT pi.*,d.name drug_name,d.specification FROM prescription_item pi JOIN drug d ON d.id=pi.drug_id WHERE pi.prescription_id=?",p.get("id")));result.put("prescriptions",rx);
  result.put("bills",billsForVisit(vid));return result;
 }
 public List<Map<String,Object>> billsForVisit(long vid){var rows=db.list("SELECT * FROM bill WHERE visit_id=?",vid);for(var bill:rows){bill.put("items",db.list("SELECT * FROM bill_item WHERE bill_id=?",bill.get("id")));bill.put("payments",db.list("SELECT id,amount,method,paid_at FROM payment WHERE bill_id=?",bill.get("id")));}return rows;}
 public void saveRecord(Map<String,Object>u,long vid,Map<String,Object>b){ownedVisit(u,vid,true);
  var values=new Object[]{text(b,"chiefComplaint",10000),optional(b,"presentIllness"),optional(b,"allergy"),text(b,"examination",10000),text(b,"diagnosis",10000),optional(b,"treatment"),optional(b,"advice"),vid};
  if(db.count("SELECT COUNT(*) FROM medical_record WHERE visit_id=?",vid)==0)db.update("INSERT INTO medical_record(chief_complaint,present_illness,allergy,examination,diagnosis,treatment,advice,visit_id) VALUES(?,?,?,?,?,?,?,?)",values);
  else db.update("UPDATE medical_record SET chief_complaint=?,present_illness=?,allergy=?,examination=?,diagnosis=?,treatment=?,advice=?,updated_at=CURRENT_TIMESTAMP WHERE visit_id=?",values);
 }
 public long prescribe(Map<String,Object>u,long vid,Map<String,Object>b){ownedVisit(u,vid,true);var lines=lines(b);long rx=db.insert("INSERT INTO prescription(visit_id) VALUES(?)",vid);
  for(var line:lines){long drug=number(line,"drugId");db.one("SELECT id FROM drug WHERE id=? AND enabled=TRUE",drug);
   db.insert("INSERT INTO prescription_item(prescription_id,drug_id,dose,frequency,duration,quantity) VALUES(?,?,?,?,?,?)",rx,drug,text(line,"dose",100),text(line,"frequency",100),text(line,"duration",100),positive(line,"quantity"));}return rx;
 }
 public void voidPrescription(Map<String,Object>u,long rid,Map<String,Object>b){
  var rx=db.one("SELECT * FROM prescription WHERE id=? FOR UPDATE",rid);ownedVisit(u,id(rx,"visit_id"),false);
  require("DOCTOR".equals(u.get("role")),"仅接诊医生可作废处方");require("ACTIVE".equals(rx.get("status")),"处方已作废");
  db.one("SELECT id FROM visit WHERE id=? FOR UPDATE",rx.get("visit_id"));
  require(db.count("SELECT COUNT(*) FROM bill WHERE visit_id=? AND status='PAID'",rx.get("visit_id"))==0,"该就诊已结算，请先核实账单");
  db.update("UPDATE prescription SET status='VOIDED',void_reason=?,voided_at=CURRENT_TIMESTAMP WHERE id=?",text(b,"reason",1000),rid);
 }
 public long charge(Map<String,Object>u,long vid,Map<String,Object>b){
  ownedVisit(u,vid,false);require("DOCTOR".equals(u.get("role")),"仅接诊医生可确认费用");db.one("SELECT id FROM visit WHERE id=? FOR UPDATE",vid);
  require(db.count("SELECT COUNT(*) FROM medical_record WHERE visit_id=?",vid)==1,"请先保存病历");var existing=db.list("SELECT * FROM bill WHERE visit_id=? FOR UPDATE",vid);
  if(!existing.isEmpty())require("UNPAID".equals(existing.get(0).get("status")),"已结算账单不得更改");
  var lines=lines(b);BigDecimal total=BigDecimal.ZERO;var prices=new ArrayList<BigDecimal>();var names=new ArrayList<String>();
  for(var line:lines){var item=db.one("SELECT * FROM service_item WHERE id=? AND enabled=TRUE",number(line,"serviceItemId"));int qty=positive(line,"quantity");var price=(BigDecimal)item.get("price");String itemName=item.get("name").toString();if(!existing.isEmpty()){var old=db.list("SELECT unit_price,item_name FROM bill_item WHERE bill_id=? AND service_item_id=? ORDER BY id LIMIT 1",existing.get(0).get("id"),item.get("id"));if(!old.isEmpty()){price=(BigDecimal)old.get(0).get("unit_price");itemName=old.get(0).get("item_name").toString();}}prices.add(price);names.add(itemName);total=total.add(price.multiply(BigDecimal.valueOf(qty)));}
  require(total.compareTo(new BigDecimal("99999999.99"))<=0,"总金额超出范围");
  long bid;if(existing.isEmpty())bid=db.insert("INSERT INTO bill(visit_id,amount) VALUES(?,?)",vid,total);else{bid=id(existing.get(0),"id");db.update("UPDATE bill SET amount=? WHERE id=?",total,bid);db.update("DELETE FROM bill_item WHERE bill_id=?",bid);}
  for(int i=0;i<lines.size();i++){var line=lines.get(i);db.insert("INSERT INTO bill_item(bill_id,service_item_id,item_name,quantity,unit_price) VALUES(?,?,?,?,?)",bid,number(line,"serviceItemId"),names.get(i),positive(line,"quantity"),prices.get(i));}
  return bid;
 }
 public void finish(Map<String,Object>u,long vid){
  ownedVisit(u,vid,true);
  require(db.count("SELECT COUNT(*) FROM medical_record WHERE visit_id=?",vid)==1,"请先保存本次病历");
  require(db.count("SELECT COUNT(*) FROM bill WHERE visit_id=?",vid)==1,"请先保存诊疗项目与费用");
  db.update("UPDATE visit SET status='COMPLETED',ended_at=CURRENT_TIMESTAMP WHERE id=?",vid);
  db.update("UPDATE appointment SET status='COMPLETED' WHERE id=(SELECT appointment_id FROM visit WHERE id=?)",vid);
 }
 public long pay(Map<String,Object>u,long bid,Map<String,Object>b){
  long vid=id(db.one("SELECT visit_id FROM bill WHERE id=?",bid),"visit_id");var visit=db.one("SELECT id,status FROM visit WHERE id=? FOR UPDATE",vid);require("COMPLETED".equals(visit.get("status")),"医生尚未结束接诊，请待诊疗确认后收款");
  var bill=db.one("SELECT * FROM bill WHERE id=? FOR UPDATE",bid);require("UNPAID".equals(bill.get("status")),"该账单已结清，不能重复收款");
  BigDecimal amount=money(b,"amount");require(amount.compareTo((BigDecimal)bill.get("amount"))==0,"实收金额须与应收金额一致");
  String method=text(b,"method",20);require(Set.of("现金","微信","支付宝","银行卡").contains(method),"请选择有效收款方式");
  LocalDateTime paid=LocalDateTime.parse(text(b,"paidAt",30));require(!paid.isAfter(LocalDateTime.now().plusMinutes(1)),"收款时间不能在未来");
  long pay=db.insert("INSERT INTO payment(bill_id,amount,method,paid_at,operator_id) VALUES(?,?,?,?,?)",bid,amount,method,paid,u.get("id"));
  db.update("UPDATE bill SET status='PAID' WHERE id=?",bid);return pay;
 }
 public long feedback(Map<String,Object>u,Map<String,Object>b){long pid=auth.patient(u);String type=text(b,"type",20);require(Set.of("GENERAL","REVIEW").contains(type),"反馈类型无效");
  Long vid=null,rating=null;if("REVIEW".equals(type)){vid=number(b,"visitId");var v=ownedVisit(u,vid,false);require("COMPLETED".equals(v.get("status")),"只能评价已完成的本人就诊");rating=number(b,"rating");require(rating>=1&&rating<=5,"评分须为1—5的整数");}
  return db.insert("INSERT INTO feedback(patient_id,visit_id,type,content,rating) VALUES(?,?,?,?,?)",pid,vid,type,text(b,"content",10000),rating);
 }
 public void handleFeedback(Map<String,Object>u,long fid,Map<String,Object>b){String status=text(b,"status",20);require(Set.of("PROCESSING","RESOLVED").contains(status),"处理状态无效");
  var f=db.one("SELECT status FROM feedback WHERE id=? FOR UPDATE",fid);require(!"RESOLVED".equals(f.get("status")),"反馈已处理");String reply=optional(b,"reply");if("RESOLVED".equals(status))require(!reply.isBlank(),"处理完成时请填写回复");
  db.update("UPDATE feedback SET status=?,reply=?,handler_id=?,handled_at=CURRENT_TIMESTAMP WHERE id=?",status,reply,u.get("id"),fid);
 }
}
