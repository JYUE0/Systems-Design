package cn.dental;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.dental.Input.*;
import static cn.dental.Db.id;
import static cn.dental.ApiError.require;
@Service
@Transactional
public class AdminService {
 final Db db;final Auth auth;
 AdminService(Db db,Auth auth){this.db=db;this.auth=auth;}
 public Object list(String type){return switch(type){
  case "departments"->db.list("SELECT * FROM department ORDER BY id");
  case "doctors"->db.list("SELECT d.*,a.username,a.name,a.phone,a.enabled,dep.name department_name FROM doctor d JOIN account a ON a.id=d.account_id JOIN department dep ON dep.id=d.department_id ORDER BY d.id");
  case "patients"->db.list("SELECT p.id,p.gender,p.birthday,a.name,a.phone,a.username,a.enabled FROM patient p JOIN account a ON a.id=p.account_id ORDER BY p.id DESC");
  case "drugs"->db.list("SELECT * FROM drug ORDER BY id");
  case "services"->db.list("SELECT * FROM service_item ORDER BY id");
  case "announcements"->db.list("SELECT * FROM announcement ORDER BY id DESC");
  case "banners"->db.list("SELECT * FROM banner ORDER BY sort_order,id");
  default->throw new ApiError(404,"资源不存在");};}
 public long save(Map<String,Object>u,String type,Long rid,Map<String,Object>b){
  switch(type){
   case "departments":{
    String name=text(b,"name",100),desc=optional(b,"description");boolean enabled=flag(b,"enabled");
    if(rid==null)return db.insert("INSERT INTO department(name,description,enabled) VALUES(?,?,?)",name,desc,enabled);
    exists("department",rid);db.update("UPDATE department SET name=?,description=?,enabled=? WHERE id=?",name,desc,enabled,rid);return rid;}
   case "doctors":{
    long dep=number(b,"departmentId");exists("department",dep);String name=text(b,"name",50),phone=Auth.phone(b),title=text(b,"title",50),specialty=text(b,"specialty",1000);boolean enabled=flag(b,"enabled");
    if(rid==null){long uid=db.insert("INSERT INTO account(username,password_hash,role,name,phone,enabled) VALUES(?,?,'DOCTOR',?,?,?)",text(b,"username",50),auth.hash(Auth.password(b,"password")),name,phone,enabled);
     return db.insert("INSERT INTO doctor(account_id,department_id,title,specialty) VALUES(?,?,?,?)",uid,dep,title,specialty);}
    var d=db.one("SELECT account_id FROM doctor WHERE id=?",rid);db.update("UPDATE account SET name=?,phone=?,enabled=? WHERE id=?",name,phone,enabled,d.get("account_id"));
    db.update("UPDATE doctor SET department_id=?,title=?,specialty=? WHERE id=?",dep,title,specialty,rid);return rid;}
   case "patients":{
    require(rid!=null,"患者通过患者端注册");var p=db.one("SELECT account_id FROM patient WHERE id=?",rid);
    db.update("UPDATE account SET name=?,phone=?,enabled=? WHERE id=?",text(b,"name",50),Auth.phone(b),flag(b,"enabled"),p.get("account_id"));return rid;}
   case "drugs":{
    String name=text(b,"name",100),spec=text(b,"specification",100);boolean enabled=flag(b,"enabled");
    if(rid==null)return db.insert("INSERT INTO drug(name,specification,enabled) VALUES(?,?,?)",name,spec,enabled);
    exists("drug",rid);db.update("UPDATE drug SET name=?,specification=?,enabled=? WHERE id=?",name,spec,enabled,rid);return rid;}
   case "services":{
    String name=text(b,"name",100);var price=money(b,"price");boolean enabled=flag(b,"enabled");
    if(rid==null)return db.insert("INSERT INTO service_item(name,price,enabled) VALUES(?,?,?)",name,price,enabled);
    exists("service_item",rid);db.update("UPDATE service_item SET name=?,price=?,enabled=? WHERE id=?",name,price,enabled,rid);return rid;}
   case "announcements":{
    String title=text(b,"title",200),content=text(b,"content",10000);boolean pub=flag(b,"published");
    if(rid==null)return db.insert("INSERT INTO announcement(title,content,published,publisher_id) VALUES(?,?,?,?)",title,content,pub,u.get("id"));
    exists("announcement",rid);db.update("UPDATE announcement SET title=?,content=?,published=? WHERE id=?",title,content,pub,rid);return rid;}
   case "banners":{
    String title=text(b,"title",100),subtitle=text(b,"subtitle",500);long sort=number(b,"sortOrder");boolean pub=flag(b,"published");
    if(rid==null)return db.insert("INSERT INTO banner(title,subtitle,sort_order,published,publisher_id) VALUES(?,?,?,?,?)",title,subtitle,sort,pub,u.get("id"));
    exists("banner",rid);db.update("UPDATE banner SET title=?,subtitle=?,sort_order=?,published=? WHERE id=?",title,subtitle,sort,pub,rid);return rid;}
   default:throw new ApiError(404,"资源不存在");
  }
 }
 void exists(String table,long id){db.one("SELECT id FROM "+table+" WHERE id=?",id);}
 public Map<String,Object> stats(Map<String,Object>u){
  boolean doctor="DOCTOR".equals(u.get("role"));String apFilter=doctor?" AND s.doctor_id="+auth.doctor(u):"";
  String vFilter=doctor?" AND s.doctor_id="+auth.doctor(u):"";
  var result=new LinkedHashMap<String,Object>();
  result.put("todayAppointments",db.count("SELECT COUNT(*) FROM appointment ap JOIN schedule s ON s.id=ap.schedule_id WHERE s.work_date=CURRENT_DATE AND ap.status<>'CANCELLED'"+apFilter));
  result.put("waiting",db.count("SELECT COUNT(*) FROM appointment ap JOIN schedule s ON s.id=ap.schedule_id WHERE ap.status='ARRIVED'"+apFilter));
  result.put("completed",db.count("SELECT COUNT(*) FROM visit v JOIN appointment ap ON ap.id=v.appointment_id JOIN schedule s ON s.id=ap.schedule_id WHERE v.status='COMPLETED'"+vFilter));
  if(!doctor){result.put("unpaid",db.count("SELECT COUNT(*) FROM bill WHERE status='UNPAID'"));result.put("pendingFeedback",db.count("SELECT COUNT(*) FROM feedback WHERE status<>'RESOLVED'"));result.put("revenue",db.one("SELECT COALESCE(SUM(amount),0) amount FROM payment").get("amount"));}
  var days=new ArrayList<Map<String,Object>>();for(int i=6;i>=0;i--){LocalDate day=LocalDate.now().minusDays(i);long n=db.count("SELECT COUNT(*) FROM appointment ap JOIN schedule s ON s.id=ap.schedule_id WHERE s.work_date=? AND ap.status<>'CANCELLED'"+apFilter,day);days.add(Map.of("date",day.toString(),"count",n));}result.put("days",days);return result;
 }
}
