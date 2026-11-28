package cn.dental;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.dental.Input.*;
import static cn.dental.Db.id;
@Service
public class Auth {
 final Db db; final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
 Auth(Db db){this.db=db;}
 public String hash(String password){return encoder.encode(password);}
 String sessionKey(HttpServletRequest r){
  String portal=r.getHeader("X-Portal");
  if(portal==null){String referer=r.getHeader("Referer");if(referer!=null)try{String path=java.net.URI.create(referer).getPath();if(path.startsWith("/user/"))portal="patient";else if(path.startsWith("/admin/"))portal="staff";}catch(IllegalArgumentException ignored){} }
  return "patient".equals(portal)?"uid_patient":"staff".equals(portal)?"uid_staff":"uid";
 }
 Object sessionUid(HttpServletRequest r){var session=r.getSession(false);if(session==null)return null;String key=sessionKey(r);Object uid=session.getAttribute(key);if(uid==null&&key.equals("uid")){Object patient=session.getAttribute("uid_patient"),staff=session.getAttribute("uid_staff");if(patient==null)uid=staff;else if(staff==null)uid=patient;}return uid;}
 public void logout(HttpServletRequest r){var session=r.getSession(false);if(session!=null)session.removeAttribute(sessionKey(r));}
 public Map<String,Object> user(HttpServletRequest r){
  var session=r.getSession(false);if(session==null||sessionUid(r)==null)throw new ApiError(401,"请先登录");
  var rows=db.list("SELECT id,username,role,name,phone,can_view_records FROM account WHERE id=? AND enabled=TRUE",sessionUid(r));
  if(rows.isEmpty()){session.invalidate();throw new ApiError(401,"账号已停用，请重新登录");}return rows.get(0);
 }
 public Map<String,Object> role(HttpServletRequest r,String... roles){var u=user(r);if(!Arrays.asList(roles).contains(u.get("role")))throw new ApiError(403,"无此操作权限");return u;}
 public long patient(Map<String,Object>u){return id(db.one("SELECT id FROM patient WHERE account_id=?",u.get("id")),"id");}
 public long doctor(Map<String,Object>u){return id(db.one("SELECT id FROM doctor WHERE account_id=?",u.get("id")),"id");}
 public Map<String,Object> login(HttpServletRequest r,Map<String,Object>b){
  String name=text(b,"username",50),pass=text(b,"password",72);
  var rows=db.list("SELECT * FROM account WHERE username=? AND enabled=TRUE",name);
  if(rows.isEmpty()||!encoder.matches(pass,Objects.toString(rows.get(0).get("password_hash"))))throw new ApiError(401,"账号或密码错误");
  var session=r.getSession();r.changeSessionId();session.setAttribute(sessionKey(r),rows.get(0).get("id"));return profile(r);
 }
 @Transactional public long register(Map<String,Object>b){
  String username=text(b,"username",50);ApiError.require(username.matches("[A-Za-z0-9_]{4,50}"),"账号须为4—50位字母、数字或下划线");
  String pass=password(b,"password");
  long uid=db.insert("INSERT INTO account(username,password_hash,role,name,phone) VALUES(?,?,'PATIENT',?,?)",username,encoder.encode(pass),text(b,"name",50),phone(b));
  db.insert("INSERT INTO patient(account_id,allergy) VALUES(?,'')",uid);return uid;
 }
 static String password(Map<String,Object>b,String k){String p=text(b,k,72);ApiError.require(p.length()>=8&&p.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=72,"密码须至少8位，UTF-8编码不超过72字节");return p;}
 static String phone(Map<String,Object>b){String p=text(b,"phone",30);ApiError.require(p.matches("[0-9+() -]{6,30}"),"请填写有效联系方式");return p;}
 public Map<String,Object> profile(HttpServletRequest r){var u=user(r);if("PATIENT".equals(u.get("role")))u.putAll(db.one("SELECT gender,birthday,allergy FROM patient WHERE account_id=?",u.get("id")));return u;}
 @Transactional public void updateProfile(HttpServletRequest r,Map<String,Object>b){
  var u=user(r);db.update("UPDATE account SET name=?,phone=? WHERE id=?",text(b,"name",50),phone(b),u.get("id"));
  if("PATIENT".equals(u.get("role"))){String birthday=optional(b,"birthday");if(!birthday.isEmpty())ApiError.require(!java.time.LocalDate.parse(birthday).isAfter(java.time.LocalDate.now()),"出生日期不能在未来");
   String gender=optional(b,"gender");ApiError.require(Set.of("男","女","未填写").contains(gender),"性别选项无效");
   db.update("UPDATE patient SET gender=?,birthday=?,allergy=? WHERE account_id=?",gender,birthday.isEmpty()?null:birthday,optional(b,"allergy"),u.get("id"));}
 }
 public void changePassword(HttpServletRequest r,Map<String,Object>b){var u=user(r);var row=db.one("SELECT password_hash FROM account WHERE id=?",u.get("id"));
  ApiError.require(encoder.matches(text(b,"oldPassword",72),Objects.toString(row.get("password_hash"))),"原密码不正确");
  db.update("UPDATE account SET password_hash=? WHERE id=?",encoder.encode(password(b,"newPassword")),u.get("id"));logout(r);
 }
}
