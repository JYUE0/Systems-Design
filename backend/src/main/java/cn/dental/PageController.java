package cn.dental;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
@Controller
public class PageController {
 @GetMapping({"/","/user","/user/"}) public String patient(){return "redirect:/user/index.html";}
 @GetMapping({"/admin","/admin/"}) public String staff(){return "redirect:/admin/index.html";}
}