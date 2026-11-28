package cn.dental;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.profiles.active=local","spring.datasource.url=jdbc:h2:mem:dental_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","app.demo=true","app.upload-dir=./target/test-uploads"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ClinicIntegrationTest {
 @LocalServerPort int port;@Autowired Db db;@Autowired ObjectMapper json;
 class Client {
  HttpClient http=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
  HttpRequest request(String path,String method,Object body)throws Exception{return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api"+path)).header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();}
  JsonNode send(String path,String method,Object body,int status)throws Exception{var r=http.send(request(path,method,body),HttpResponse.BodyHandlers.ofString());assertEquals(status,r.statusCode(),r.body());return json.readTree(r.body());}
 }
 Client login(String username)throws Exception{var c=new Client();c.send("/auth/login","POST",Map.of("username",username,"password","Dental@2026"),200);return c;}
 long schedule(int capacity,int dayOffset,String start,String end){return db.insert("INSERT INTO schedule(doctor_id,work_date,start_time,end_time,capacity) VALUES(1,?,?,?,?)",LocalDate.now().plusDays(dayOffset),start,end,capacity);}
 Map<String,Object> booking(long sid){return Map.of("scheduleId",sid,"phone","13800138000");}
 @Test @Order(1) void concurrentLastSlotDoesNotOverbook()throws Exception{
  var a=login("patient");var b=login("patient2");long sid=schedule(1,12,"12:10:00","13:10:00");
  var r1=a.http.sendAsync(a.request("/appointments","POST",booking(sid)),HttpResponse.BodyHandlers.ofString());var r2=b.http.sendAsync(b.request("/appointments","POST",booking(sid)),HttpResponse.BodyHandlers.ofString());
  var statuses=new ArrayList<>(List.of(r1.get(20,TimeUnit.SECONDS).statusCode(),r2.get(20,TimeUnit.SECONDS).statusCode()));Collections.sort(statuses);assertEquals(List.of(200,400),statuses);assertEquals(1,db.count("SELECT COUNT(*) FROM appointment WHERE schedule_id=? AND status<>'CANCELLED'",sid));
 }
 @Test @Order(2) void duplicateConcurrentSubmissionCreatesOneAppointment()throws Exception{
  var a=login("patient");var b=login("patient");long sid=schedule(3,13,"12:10:00","13:10:00");
  var r1=a.http.sendAsync(a.request("/appointments","POST",booking(sid)),HttpResponse.BodyHandlers.ofString());var r2=b.http.sendAsync(b.request("/appointments","POST",booking(sid)),HttpResponse.BodyHandlers.ofString());
  var statuses=new ArrayList<>(List.of(r1.get(20,TimeUnit.SECONDS).statusCode(),r2.get(20,TimeUnit.SECONDS).statusCode()));Collections.sort(statuses);assertEquals(List.of(200,400),statuses);assertEquals(1,db.count("SELECT COUNT(*) FROM appointment WHERE schedule_id=?",sid));
 }
 @Test @Order(3) void invalidPrescriptionRollsBackHeaderAndLines()throws Exception{
  var p=login("patient");var doc=login("doctor");long sid=schedule(3,14,"12:10:00","13:10:00");long aid=p.send("/appointments","POST",booking(sid),200).get("id").asLong();
  db.update("UPDATE appointment SET status='ARRIVED' WHERE id=?",aid);long vid=doc.send("/appointments/"+aid+"/start","POST",null,200).get("id").asLong();
  var line1=Map.of("drugId",1,"dose","测试","frequency","测试","duration","测试","quantity",1);var line2=Map.of("drugId",99999,"dose","测试","frequency","测试","duration","测试","quantity",1);
  doc.send("/visits/"+vid+"/prescriptions","POST",Map.of("items",List.of(line1,line2)),404);assertEquals(0,db.count("SELECT COUNT(*) FROM prescription WHERE visit_id=?",vid));assertEquals(0,db.count("SELECT COUNT(*) FROM prescription_item"));
 }
 @Test @Order(4) void failedReschedulePreservesOriginalSlot()throws Exception{
  var p=login("patient");var admin=login("admin");long from=schedule(3,15,"12:10:00","13:10:00");long full=schedule(1,16,"12:10:00","13:10:00");long aid=p.send("/appointments","POST",booking(from),200).get("id").asLong();
  var p2=login("patient2");p2.send("/appointments","POST",booking(full),200);admin.send("/appointments/"+aid+"/reschedule","POST",Map.of("scheduleId",full),400);assertEquals(from,Db.id(db.one("SELECT schedule_id FROM appointment WHERE id=?",aid),"schedule_id"));
 }
 @Test @Order(5) void scheduleCannotBreakExistingAppointments()throws Exception{
  var admin=login("admin");var p=login("patient");long sid=schedule(3,17,"12:10:00","13:10:00");p.send("/appointments","POST",booking(sid),200);
  admin.send("/schedules/"+sid,"PUT",Map.of("doctorId",1,"workDate",LocalDate.now().plusDays(17).toString(),"startTime","12:20","endTime","13:20","capacity",3,"status","PUBLISHED"),400);
 }
 @Test @Order(6) void patientCannotAccessManagementOrOtherMedicalRecords()throws Exception{
  var p=login("patient2");p.send("/admin/patients","GET",null,403);var v=db.one("SELECT id FROM visit ORDER BY id LIMIT 1");p.send("/visits/"+v.get("id"),"GET",null,403);var admin=login("admin");admin.send("/visits/"+v.get("id"),"GET",null,403);
 }
 @Test @Order(7) void billRevisionPreservesHistoricalPrice()throws Exception{
  var p=login("patient");var doc=login("doctor");long sid=schedule(3,18,"12:10:00","13:10:00");long aid=p.send("/appointments","POST",booking(sid),200).get("id").asLong();db.update("UPDATE appointment SET status='ARRIVED' WHERE id=?",aid);long vid=doc.send("/appointments/"+aid+"/start","POST",null,200).get("id").asLong();
  doc.send("/visits/"+vid+"/record","PUT",Map.of("chiefComplaint","测试","examination","测试","diagnosis","测试"),200);
  long bid=doc.send("/visits/"+vid+"/bill","POST",Map.of("items",List.of(Map.of("serviceItemId",1,"quantity",1))),200).get("id").asLong();
  db.update("UPDATE service_item SET price=999 WHERE id=1");
  doc.send("/visits/"+vid+"/bill","POST",Map.of("items",List.of(Map.of("serviceItemId",1,"quantity",2))),200);
  assertEquals(0,new java.math.BigDecimal("60.00").compareTo((java.math.BigDecimal)db.one("SELECT amount FROM bill WHERE id=?",bid).get("amount")));
 }

 @Test @Order(8) void savingFeesDoesNotFinishVisitOrAllowPrematureCollection()throws Exception{
  var p=login("patient");var doc=login("doctor");var admin=login("admin");long sid=schedule(3,20,"12:10:00","13:10:00");long aid=p.send("/appointments","POST",booking(sid),200).get("id").asLong();db.update("UPDATE appointment SET status='ARRIVED' WHERE id=?",aid);long vid=doc.send("/appointments/"+aid+"/start","POST",null,200).get("id").asLong();
  doc.send("/visits/"+vid+"/finish","POST",null,400);
  doc.send("/visits/"+vid+"/record","PUT",Map.of("chiefComplaint","流程测试","examination","检查","diagnosis","测试"),200);
  doc.send("/visits/"+vid+"/finish","POST",null,400);
  long bid=doc.send("/visits/"+vid+"/bill","POST",Map.of("items",List.of(Map.of("serviceItemId",2,"quantity",1))),200).get("id").asLong();
  assertEquals("IN_PROGRESS",db.one("SELECT status FROM visit WHERE id=?",vid).get("status"));assertEquals("IN_PROGRESS",db.one("SELECT status FROM appointment WHERE id=?",aid).get("status"));
  p.send("/visits/"+vid+"/finish","POST",null,403);login("doctor2").send("/visits/"+vid+"/finish","POST",null,403);
  admin.send("/bills/"+bid+"/payments","POST",Map.of("amount",180,"method","现金","paidAt",LocalDateTime.now().toString()),400);
  doc.send("/visits/"+vid+"/finish","POST",null,200);doc.send("/visits/"+vid+"/finish","POST",null,400);
  assertEquals("COMPLETED",db.one("SELECT status FROM appointment WHERE id=?",aid).get("status"));
  admin.send("/bills/"+bid+"/payments","POST",Map.of("amount",180,"method","现金","paidAt",LocalDateTime.now().withNano(0).toString()),200);
 }

 @Test @Order(9) void publicCalendarShowsRestWithoutExposingBookableSlots()throws Exception{
  long sid=schedule(8,2,"18:10:00","19:10:00");db.update("UPDATE schedule SET status='CLOSED' WHERE doctor_id=1 AND work_date=?",LocalDate.now().plusDays(2));
  var p=login("patient");var catalog=p.send("/public/catalog","GET",null,200);boolean rest=false;for(var day:catalog.get("calendar"))if(day.get("doctor_id").asLong()==1&&day.get("work_date").asText().equals(LocalDate.now().plusDays(2).toString()))rest=day.get("day_status").asText().equals("REST");assertTrue(rest);
  for(var slot:catalog.get("schedules"))assertNotEquals(sid,slot.get("id").asLong());p.send("/appointments","POST",booking(sid),400);
 }
 @Test @Order(10) void technicalCapacityOwnershipAndCancellation()throws Exception{
  var p=login("patient");var p2=login("patient2");long slot=db.insert("INSERT INTO technical_slot(service_code,service_name,work_date,start_time,end_time,capacity) VALUES('TEST','测试检查',?,'09:00','12:00',1)",LocalDate.now().plusDays(5));
  long ap=p.send("/technical-appointments","POST",Map.of("slotId",slot),200).get("id").asLong();
  p.send("/technical-appointments","POST",Map.of("slotId",slot),400);p2.send("/technical-appointments","POST",Map.of("slotId",slot),400);
  p2.send("/technical-appointments/"+ap+"/cancel","POST",null,403);p.send("/technical-appointments/"+ap+"/arrive","POST",null,400);
  p.send("/technical-appointments/"+ap+"/complete","POST",null,400);p.send("/technical-appointments/"+ap+"/cancel","POST",null,200);
  p2.send("/technical-appointments","POST",Map.of("slotId",slot),200);
 }
 @Test @Order(11) void patientCheckInOnlyOwnAppointmentOnBookingDay()throws Exception{
  var p=login("patient");long sid=schedule(3,0,"01:00","23:59");long aid=p.send("/appointments","POST",booking(sid),200).get("id").asLong();
  login("patient2").send("/appointments/"+aid+"/check-in","POST",null,403);p.send("/appointments/"+aid+"/check-in","POST",null,200);p.send("/appointments/"+aid+"/check-in","POST",null,400);
  assertEquals("ARRIVED",db.one("SELECT status FROM appointment WHERE id=?",aid).get("status"));
 }
 @Test @Order(12) void reportsArePrivateAndFollowupKeepsOriginalDoctor()throws Exception{
  var p=login("patient");var other=login("patient2");var doc=login("doctor");long vid=Db.id(db.one("SELECT id FROM visit WHERE status='COMPLETED' ORDER BY id LIMIT 1"),"id");
  var report=Map.of("reportType","EXAM","title","测试检查报告","findings","检查所见内容","conclusion","检查结论内容","advice","复诊建议");
  long rid=doc.send("/visits/"+vid+"/reports","POST",report,200).get("id").asLong();
  p.send("/reports/"+rid,"GET",null,200);other.send("/reports/"+rid,"GET",null,403);login("admin").send("/reports/"+rid,"GET",null,403);login("doctor2").send("/visits/"+vid+"/reports","POST",report,403);
  long sid=schedule(4,25,"12:10","13:10");p.send("/appointments","POST",Map.of("scheduleId",sid,"phone","13800138000","followupVisitId",vid),200);other.send("/appointments","POST",Map.of("scheduleId",sid,"phone","13800138000","followupVisitId",vid),403);
  long wrong=db.insert("INSERT INTO schedule(doctor_id,work_date,start_time,end_time,capacity) VALUES(2,?,'12:10','13:10',4)",LocalDate.now().plusDays(26));p.send("/appointments","POST",Map.of("scheduleId",wrong,"phone","13800138000","followupVisitId",vid),400);
  assertTrue(p.send("/patient-card","GET",null,200).get("number").asText().startsWith("DENTAL-"));
 }
 @Test @Order(13) void patientAndStaffCanUseSameBrowserSessionIndependently()throws Exception{
  var browser=new Client();
  java.util.function.BiFunction<String,String,HttpRequest> get=(path,portal)->{try{return HttpRequest.newBuilder(browser.request(path,"GET",null),(k,v)->true).header("X-Portal",portal).build();}catch(Exception e){throw new RuntimeException(e);}};
  for(var pair:new String[][]{{"doctor","staff"},{"patient","patient"}}){var request=HttpRequest.newBuilder(browser.request("/auth/login","POST",Map.of("username",pair[0],"password","Dental@2026")),(k,v)->true).header("X-Portal",pair[1]).build();assertEquals(200,browser.http.send(request,HttpResponse.BodyHandlers.ofString()).statusCode());}
  var staff=browser.http.send(get.apply("/auth/me","staff"),HttpResponse.BodyHandlers.ofString());assertEquals("DOCTOR",json.readTree(staff.body()).get("role").asText());
  var patient=browser.http.send(get.apply("/auth/me","patient"),HttpResponse.BodyHandlers.ofString());assertEquals("PATIENT",json.readTree(patient.body()).get("role").asText());
  assertEquals(200,browser.http.send(get.apply("/schedules","staff"),HttpResponse.BodyHandlers.ofString()).statusCode());assertEquals(403,browser.http.send(get.apply("/schedules","patient"),HttpResponse.BodyHandlers.ofString()).statusCode());
  var logout=HttpRequest.newBuilder(browser.request("/auth/logout","POST",null),(k,v)->true).header("X-Portal","patient").build();assertEquals(200,browser.http.send(logout,HttpResponse.BodyHandlers.ofString()).statusCode());
  assertEquals(200,browser.http.send(get.apply("/auth/me","staff"),HttpResponse.BodyHandlers.ofString()).statusCode());assertEquals(401,browser.http.send(get.apply("/auth/me","patient"),HttpResponse.BodyHandlers.ofString()).statusCode());
 }
}
