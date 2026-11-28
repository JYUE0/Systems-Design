package cn.dental;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
public class Seed implements CommandLineRunner {
 final Db db;final Auth auth;final boolean demo;final String adminName,adminPass;
 Seed(Db db,Auth auth,@Value("${app.demo}")boolean demo,@Value("${app.admin-username}")String adminName,@Value("${app.admin-password}")String adminPass){this.db=db;this.auth=auth;this.demo=demo;this.adminName=adminName;this.adminPass=adminPass;}
 long account(String name,String username,String role,String phone,String password){return db.insert("INSERT INTO account(username,password_hash,role,name,phone) VALUES(?,?,?,?,?)",username,auth.hash(password),role,name,phone);}
 @Transactional public void run(String...args){
  if(db.count("SELECT COUNT(*) FROM account")>0)return;
  if(!demo){if(adminName.isBlank()||adminPass.length()<12)throw new IllegalStateException("首次启动请设置 ADMIN_USERNAME 和至少12位 ADMIN_PASSWORD");account("诊所管理员",adminName,"ADMIN","13800000000",adminPass);return;}
  long admin=account("诊所管理员","admin","ADMIN","13800000001","Dental@2026");
  long p1=account("林同学","patient","PATIENT","13800000002","Dental@2026");
  long p2=account("周同学","patient2","PATIENT","13800000003","Dental@2026");
  long patient=db.insert("INSERT INTO patient(account_id,gender,allergy) VALUES(?,'女','无已知过敏史')",p1);db.insert("INSERT INTO patient(account_id,gender,allergy) VALUES(?,'男','')",p2);
  long dep=db.insert("INSERT INTO department(name,description) VALUES('综合口腔科','提供口腔检查、洁治及常见口腔问题的诊疗服务')");
  long dep2=db.insert("INSERT INTO department(name,description) VALUES('牙体牙髓科','提供龋齿及牙髓相关疾病的诊疗服务')");
  long d1=account("陈医生","doctor","DOCTOR","13800000004","Dental@2026");
  long d2=account("李医生","doctor2","DOCTOR","13800000005","Dental@2026");
  long doc=db.insert("INSERT INTO doctor(account_id,department_id,title,specialty) VALUES(?,?,'主治医师','口腔检查、牙周基础治疗及口腔预防保健')",d1,dep);
  long doc2=db.insert("INSERT INTO doctor(account_id,department_id,title,specialty) VALUES(?,?,'主治医师','龋病治疗、牙体修复及牙髓疾病诊治')",d2,dep2);
  for(int i=0;i<8;i++)for(long did:new long[]{doc,doc2}){var date=LocalDate.now().plusDays(i);db.insert("INSERT INTO schedule(doctor_id,work_date,start_time,end_time,capacity) VALUES(?,?,'09:00:00','12:00:00',8)",did,date);db.insert("INSERT INTO schedule(doctor_id,work_date,start_time,end_time,capacity) VALUES(?,?,'14:00:00','18:00:00',8)",did,date);}
  db.insert("INSERT INTO drug(name,specification) VALUES('氯己定含漱液','200ml/瓶')");db.insert("INSERT INTO drug(name,specification) VALUES('阿莫西林胶囊','0.25g×24粒/盒')");
  db.insert("INSERT INTO service_item(name,price) VALUES('口腔检查',30.00)");db.insert("INSERT INTO service_item(name,price) VALUES('超声洁牙',180.00)");db.insert("INSERT INTO service_item(name,price) VALUES('树脂充填',260.00)");
  db.insert("INSERT INTO announcement(title,content,publisher_id) VALUES('就诊须知','请按预约时段到店，向前台核对身份并登记到诊。诊疗前请主动告知医生既往病史与过敏情况。',?)",admin);
  db.insert("INSERT INTO banner(title,subtitle,publisher_id) VALUES('让每次就诊更从容','提前预约出诊时段，随时查看本人就诊安排。',?)",admin);
  db.insert("INSERT INTO banner(title,subtitle,sort_order,publisher_id) VALUES('关心口腔，也关心你的时间','病历、处方与费用明细，登录后即可查询。',1,?)",admin);
  db.insert("INSERT INTO feedback(patient_id,type,content) VALUES(?,'GENERAL','希望首页能方便查看医生近期出诊安排。')",patient);
 }
}
