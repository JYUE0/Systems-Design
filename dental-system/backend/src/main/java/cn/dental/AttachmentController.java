package cn.dental;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static cn.dental.Db.id;
@RestController
@RequestMapping("/api")
public class AttachmentController {
 final Db db;final Auth auth;final ClinicService clinic;final Path root;
 AttachmentController(Db db,Auth auth,ClinicService clinic,@Value("${app.upload-dir}")String root){this.db=db;this.auth=auth;this.clinic=clinic;this.root=Path.of(root).toAbsolutePath().normalize();}
 @PostMapping("/visits/{vid}/attachments")
 @Transactional public Object upload(HttpServletRequest req,@PathVariable long vid,@RequestParam("file") MultipartFile file)throws IOException{
  var u=auth.role(req,"DOCTOR");clinic.ownedVisit(u,vid,true);var record=db.one("SELECT id FROM medical_record WHERE visit_id=?",vid);
  byte[] data=file.getBytes();ApiError.require(data.length>0&&data.length<=10*1024*1024,"附件须为1字节—10MB");
  String type;if(data.length>=4&&data[0]=='%'&&data[1]=='P'&&data[2]=='D'&&data[3]=='F')type="application/pdf";
  else if(data.length>=8&&(data[0]&255)==137&&data[1]=='P'&&data[2]=='N'&&data[3]=='G')type="image/png";
  else if(data.length>=3&&(data[0]&255)==255&&(data[1]&255)==216&&(data[2]&255)==255)type="image/jpeg";
  else throw new ApiError(400,"仅支持PDF、PNG、JPEG附件");
  String name=Objects.toString(file.getOriginalFilename(),"附件").replaceAll("[\\\\/\\r\\n]","_");ApiError.require(name.length()<=255,"文件名过长");
  Files.createDirectories(root);String key=UUID.randomUUID().toString();Path target=root.resolve(key);Files.write(target,data,StandardOpenOption.CREATE_NEW);
  org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){public void afterCompletion(int status){if(status!=STATUS_COMMITTED)try{Files.deleteIfExists(target);}catch(IOException ignored){}}});
  return Map.of("id",db.insert("INSERT INTO record_attachment(record_id,filename,storage_key,mime_type,size_bytes) VALUES(?,?,?,?,?)",id(record,"id"),name,key,type,data.length));
 }
 @GetMapping("/attachments/{aid}") public ResponseEntity<?> download(HttpServletRequest req,@PathVariable long aid){
  var row=db.one("SELECT ra.*,mr.visit_id FROM record_attachment ra JOIN medical_record mr ON mr.id=ra.record_id WHERE ra.id=?",aid);clinic.ownedVisit(auth.user(req),id(row,"visit_id"),false);
  Path file=root.resolve(row.get("storage_key").toString()).normalize();if(!file.startsWith(root)||!Files.isRegularFile(file))throw new ApiError(404,"附件已失效");
  return ResponseEntity.ok().contentType(MediaType.parseMediaType(row.get("mime_type").toString())).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(row.get("filename").toString(),java.nio.charset.StandardCharsets.UTF_8).build().toString()).body(new FileSystemResource(file));
 }
}
