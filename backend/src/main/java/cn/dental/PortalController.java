package cn.dental;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api")
public class PortalController {
 final Auth auth;final PortalService portal;
 PortalController(Auth auth,PortalService portal){this.auth=auth;this.portal=portal;}
 @GetMapping("/public/technical-slots") Object slots(){return portal.slots();}
 @GetMapping("/technical-appointments") Object technical(HttpServletRequest r){return portal.technical(auth.role(r,"PATIENT","ADMIN"));}
 @PostMapping("/technical-appointments") Object book(HttpServletRequest r,@RequestBody Map<String,Object>b){return Map.of("id",portal.bookTechnical(auth.role(r,"PATIENT"),b));}
 @PostMapping("/technical-appointments/{id}/{action:cancel|arrive|complete}") Object change(HttpServletRequest r,@PathVariable long id,@PathVariable String action){var u=auth.role(r,"PATIENT","ADMIN");portal.changeTechnical(u,id,action);return Map.of("message","操作成功");}
 @PostMapping("/appointments/{id}/check-in") Object checkIn(HttpServletRequest r,@PathVariable long id){portal.checkIn(auth.role(r,"PATIENT"),id);return Map.of("message","报到成功");}
 @GetMapping("/reports") Object reports(HttpServletRequest r){return portal.reports(auth.role(r,"PATIENT"));}
 @GetMapping("/reports/{id}") Object report(HttpServletRequest r,@PathVariable long id){return portal.report(auth.role(r,"PATIENT"),id);}
 @GetMapping("/visits/{id}/reports") Object visitReports(HttpServletRequest r,@PathVariable long id){return portal.visitReports(auth.user(r),id);}
 @PostMapping("/visits/{id}/reports") Object createReport(HttpServletRequest r,@PathVariable long id,@RequestBody Map<String,Object>b){return Map.of("id",portal.createReport(auth.role(r,"DOCTOR"),id,b));}
 @GetMapping("/patient-card") Object card(HttpServletRequest r){return portal.card(auth.role(r,"PATIENT"));}
 @PostMapping("/admin/demo-reports") Object demo(HttpServletRequest r){auth.role(r,"ADMIN");return portal.demoReports();}
}