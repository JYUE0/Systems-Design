package cn.dental;
import jakarta.servlet.http.*;
import java.net.URI;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
@Configuration
public class WebConfig implements WebMvcConfigurer {
 final Auth auth;final Set<String> origins;
 WebConfig(Auth auth,@Value("${app.allowed-origins:}")String origins){this.auth=auth;this.origins=new HashSet<>(Arrays.asList(origins.split(",")));}
 public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(new HandlerInterceptor(){
  public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler){
   res.setHeader("X-Content-Type-Options","nosniff");res.setHeader("X-Frame-Options","DENY");res.setHeader("Cache-Control","no-store");
   if(!Set.of("GET","HEAD","OPTIONS").contains(req.getMethod())){
    String origin=req.getHeader("Origin");if(origin!=null){try{URI uri=URI.create(origin);if(!Objects.equals(uri.getRawAuthority(),req.getHeader("Host"))&&!origins.contains(origin))throw new ApiError(403,"请求来源不允许");}catch(IllegalArgumentException e){throw new ApiError(403,"请求来源无效");}}
   }
   String path=req.getRequestURI();if(!path.startsWith("/api/public/")&&!Set.of("/api/auth/login","/api/auth/register","/api/health").contains(path))auth.user(req);
   return true;
  }
 }).addPathPatterns("/api/**");}
}
