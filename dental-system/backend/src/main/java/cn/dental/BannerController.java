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
@RestController @RequestMapping("/api")
public class BannerController {
 final Db db;final Auth auth;final Path root;
 BannerController(Db db,Auth auth,@Value("${app.upload-dir}")String root){this.db=db;this.auth=auth;this.root=Path.of(root).toAbsolutePath().normalize();}
 @PostMapping("/banners/{id}/image") @Transactional
 public Object upload(HttpServletRequest req,@PathVariable long id,@RequestParam("file")MultipartFile file)throws IOException{
  auth.role(req,"ADMIN");db.one("SELECT id FROM banner WHERE id=? FOR UPDATE",id);byte[] data=file.getBytes();ApiError.require(data.length>0&&data.length<=10*1024*1024,"图片须为1字节—10MB");
  String mime;if(data.length>=8&&(data[0]&255)==137&&data[1]=='P'&&data[2]=='N'&&data[3]=='G')mime="image/png";
  else if(data.length>=3&&(data[0]&255)==255&&(data[1]&255)==216&&(data[2]&255)==255)mime="image/jpeg";
  else throw new ApiError(400,"仅支持PNG、JPEG图片");
  Files.createDirectories(root);String key=UUID.randomUUID().toString();Path path=root.resolve(key);Files.write(path,data,StandardOpenOption.CREATE_NEW);
  org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){public void afterCompletion(int status){if(status!=STATUS_COMMITTED)try{Files.deleteIfExists(path);}catch(IOException ignored){}}});
  db.update("UPDATE banner SET image_key=?,image_mime=? WHERE id=?",key,mime,id);return Map.of("message","图片已上传");
 }
 @GetMapping("/public/banners/{id}/image")
 public ResponseEntity<?> image(@PathVariable long id){var row=db.one("SELECT image_key,image_mime FROM banner WHERE id=? AND published=TRUE",id);if(row.get("image_key")==null)throw new ApiError(404,"暂无轮播图片");Path path=root.resolve(row.get("image_key").toString()).normalize();if(!path.startsWith(root)||!Files.isRegularFile(path))throw new ApiError(404,"图片已失效");return ResponseEntity.ok().contentType(MediaType.parseMediaType(row.get("image_mime").toString())).body(new FileSystemResource(path));}
}