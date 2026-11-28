package cn.dental;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import static cn.dental.Db.id;
@RestController
@RequestMapping("/api")
public class ApiController {
 final Auth auth;final Db db;final ClinicService clinic;final AdminService admin;
 ApiController(Auth auth,Db db,ClinicService clinic,AdminService admin){this.auth=auth;this.db=db;this.clinic=clinic;this.admin=admin;}
 Map<String,Object> done(){return Map.of("message","操作成功");}
 @GetMapping("/health") Object health(){db.count("SELECT 1");return Map.of("status","UP","application","dental");}
 @GetMapping("/public/catalog") Object catalog(){return clinic.catalog();}
 @PostMapping("/auth/login") Object login(HttpServletRequest r,@RequestBody Map<String,Object>b){return auth.login(r,b);}
 @PostMapping("/auth/register") Object register(@RequestBody Map<String,Object>b){return Map.of("id",auth.register(b));}
 @PostMapping("/auth/logout") Object logout(HttpServletRequest r){auth.logout(r);return done();}
 @GetMapping("/auth/me") Object me(HttpServletRequest r){return auth.profile(r);}
 @PutMapping("/auth/me") Object profile(HttpServletRequest r,@RequestBody Map<String,Object>b){auth.updateProfile(r,b);return auth.profile(r);}
 @PostMapping("/auth/password") Object password(HttpServletRequest r,@RequestBody Map<String,Object>b){auth.changePassword(r,b);return done();}
 @GetMapping("/appointments") Object appointments(HttpServletRequest r){var u=auth.user(r);String role=u.get("role").toString();
  return switch(role){case "PATIENT"->db.list(ClinicService.APPOINT+" WHERE ap.patient_id=? ORDER BY s.work_date DESC,s.start_time,ap.id DESC",auth.patient(u));
   case "DOCTOR"->db.list(ClinicService.APPOINT+" WHERE s.doctor_id=? ORDER BY s.work_date DESC,s.start_time,ap.arrived_at",auth.doctor(u));
   case "ADMIN"->db.list(ClinicService.APPOINT+" ORDER BY s.work_date DESC,s.start_time,ap.id DESC");default->throw new ApiError(403,"无访问权限");};}
 @PostMapping("/appointments") Object book(HttpServletRequest r,@RequestBody Map<String,Object>b){return Map.of("id",clinic.book(auth.role(r,"PATIENT"),b));}
 @PostMapping("/appointments/{aid}/cancel") Object cancel(HttpServletRequest r,@PathVariable long aid){clinic.cancel(auth.role(r,"PATIENT"),aid);return done();}
 @PostMapping("/appointments/{aid}/reschedule") Object reschedule(HttpServletRequest r,@PathVariable long aid,@RequestBody Map<String,Object>b){auth.role(r,"ADMIN");clinic.reschedule(aid,b);return done();}
 @PostMapping("/appointments/{aid}/arrive") Object arrive(HttpServletRequest r,@PathVariable long aid){auth.role(r,"ADMIN");clinic.arrive(aid);return done();}
 @PostMapping("/appointments/{aid}/start") Object start(HttpServletRequest r,@PathVariable long aid){return Map.of("id",clinic.start(auth.role(r,"DOCTOR"),aid));}
 @GetMapping("/schedules") Object schedules(HttpServletRequest r){var u=auth.role(r,"ADMIN","DOCTOR");if("DOCTOR".equals(u.get("role")))return db.list(ClinicService.SCHEDULE+" WHERE s.doctor_id=? ORDER BY s.work_date DESC,s.start_time",auth.doctor(u));return db.list(ClinicService.SCHEDULE+" ORDER BY s.work_date DESC,s.start_time");}
 @PostMapping("/schedules") Object schedule(HttpServletRequest r,@RequestBody Map<String,Object>b){auth.role(r,"ADMIN");return Map.of("id",clinic.saveSchedule(null,b));}
 @PutMapping("/schedules/{sid}") Object schedule(HttpServletRequest r,@PathVariable long sid,@RequestBody Map<String,Object>b){auth.role(r,"ADMIN");return Map.of("id",clinic.saveSchedule(sid,b));}
 @GetMapping("/visits") Object visits(HttpServletRequest r){var u=auth.user(r);if("PATIENT".equals(u.get("role")))return db.list(ClinicService.VISIT+" WHERE ap.patient_id=? ORDER BY v.id DESC",auth.patient(u));
  if("DOCTOR".equals(u.get("role")))return db.list(ClinicService.VISIT+" WHERE s.doctor_id=? ORDER BY v.id DESC",auth.doctor(u));
  if(!Boolean.TRUE.equals(u.get("can_view_records")))throw new ApiError(403,"当前管理员未获医疗资料查询授权，可在账单页面查看收费信息");return db.list(ClinicService.VISIT+" ORDER BY v.id DESC");}
 @GetMapping("/visits/{vid}") Object details(HttpServletRequest r,@PathVariable long vid){return clinic.details(auth.user(r),vid);}
 @GetMapping("/visits/{vid}/history") Object history(HttpServletRequest r,@PathVariable long vid){var u=auth.role(r,"DOCTOR");var v=clinic.ownedVisit(u,vid,false);
  return db.list("SELECT mr.*,v.started_at FROM medical_record mr JOIN visit v ON v.id=mr.visit_id JOIN appointment ap ON ap.id=v.appointment_id JOIN schedule s ON s.id=ap.schedule_id WHERE ap.patient_id=? AND s.doctor_id=? AND v.id<>? ORDER BY v.id DESC",v.get("patient_id"),auth.doctor(u),vid);}
 @PutMapping("/visits/{vid}/record") Object record(HttpServletRequest r,@PathVariable long vid,@RequestBody Map<String,Object>b){clinic.saveRecord(auth.role(r,"DOCTOR"),vid,b);return done();}
 @PostMapping("/visits/{vid}/prescriptions") Object prescribe(HttpServletRequest r,@PathVariable long vid,@RequestBody Map<String,Object>b){return Map.of("id",clinic.prescribe(auth.role(r,"DOCTOR"),vid,b));}
 @PostMapping("/prescriptions/{rid}/void") Object voidRx(HttpServletRequest r,@PathVariable long rid,@RequestBody Map<String,Object>b){clinic.voidPrescription(auth.role(r,"DOCTOR"),rid,b);return done();}
 @PostMapping("/visits/{vid}/bill") Object charge(HttpServletRequest r,@PathVariable long vid,@RequestBody Map<String,Object>b){return Map.of("id",clinic.charge(auth.role(r,"DOCTOR"),vid,b));}
 @PostMapping("/visits/{vid}/finish") Object finish(HttpServletRequest r,@PathVariable long vid){clinic.finish(auth.role(r,"DOCTOR"),vid);return done();}
 @GetMapping("/bills") Object bills(HttpServletRequest r){var u=auth.user(r);String where="";var args=new ArrayList<Object>();
  if("PATIENT".equals(u.get("role"))){where=" WHERE ap.patient_id=?";args.add(auth.patient(u));}else if("DOCTOR".equals(u.get("role"))){where=" WHERE s.doctor_id=?";args.add(auth.doctor(u));}
  var rows=db.list("SELECT b.*,a.name patient_name,ap.patient_id,v.status visit_status,s.work_date,s.start_time,(SELECT da.name FROM doctor dr JOIN account da ON da.id=dr.account_id WHERE dr.id=s.doctor_id) doctor_name FROM bill b JOIN visit v ON v.id=b.visit_id JOIN appointment ap ON ap.id=v.appointment_id JOIN schedule s ON s.id=ap.schedule_id JOIN patient p ON p.id=ap.patient_id JOIN account a ON a.id=p.account_id"+where+" ORDER BY b.id DESC",args.toArray());
  for(var b:rows){b.put("items",db.list("SELECT * FROM bill_item WHERE bill_id=?",b.get("id")));b.put("payments",db.list("SELECT id,amount,method,paid_at FROM payment WHERE bill_id=?",b.get("id")));}return rows;}
 @PostMapping("/bills/{bid}/payments") Object pay(HttpServletRequest r,@PathVariable long bid,@RequestBody Map<String,Object>b){return Map.of("id",clinic.pay(auth.role(r,"ADMIN"),bid,b));}
 @GetMapping("/feedback") Object feedback(HttpServletRequest r){var u=auth.role(r,"PATIENT","ADMIN");String sql="SELECT f.*,a.name patient_name FROM feedback f JOIN patient p ON p.id=f.patient_id JOIN account a ON a.id=p.account_id";
  return "PATIENT".equals(u.get("role"))?db.list(sql+" WHERE f.patient_id=? ORDER BY f.id DESC",auth.patient(u)):db.list(sql+" ORDER BY f.id DESC");}
 @PostMapping("/feedback") Object feedback(HttpServletRequest r,@RequestBody Map<String,Object>b){return Map.of("id",clinic.feedback(auth.role(r,"PATIENT"),b));}
 @PutMapping("/feedback/{fid}") Object handle(HttpServletRequest r,@PathVariable long fid,@RequestBody Map<String,Object>b){clinic.handleFeedback(auth.role(r,"ADMIN"),fid,b);return done();}
 @GetMapping("/reference") Object reference(HttpServletRequest r){auth.role(r,"DOCTOR","ADMIN");return Map.of("drugs",db.list("SELECT * FROM drug WHERE enabled=TRUE"),"services",db.list("SELECT * FROM service_item WHERE enabled=TRUE"));}
 @GetMapping("/stats") Object stats(HttpServletRequest r){return admin.stats(auth.role(r,"ADMIN","DOCTOR"));}
 @GetMapping("/admin/{type}") Object list(HttpServletRequest r,@PathVariable String type){auth.role(r,"ADMIN");return admin.list(type);}
 @PostMapping("/admin/{type}") Object save(HttpServletRequest r,@PathVariable String type,@RequestBody Map<String,Object>b){return Map.of("id",admin.save(auth.role(r,"ADMIN"),type,null,b));}
 @PutMapping("/admin/{type}/{rid}") Object save(HttpServletRequest r,@PathVariable String type,@PathVariable long rid,@RequestBody Map<String,Object>b){return Map.of("id",admin.save(auth.role(r,"ADMIN"),type,rid,b));}
}
