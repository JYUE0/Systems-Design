package cn.dental;
import java.math.BigDecimal;
import java.util.*;
public class Input {
 public static String label(String key){return switch(key){case "username"->"账号";case "password","newPassword","oldPassword"->"密码";case "phone"->"联系方式";case "name"->"姓名或名称";case "chiefComplaint"->"主诉";case "examination"->"检查结果";case "diagnosis"->"诊断";case "content"->"内容";case "reply"->"回复";case "quantity"->"数量";case "capacity"->"号源总量";case "title"->"标题或职称";case "reason"->"作废原因";case "dose"->"剂量";case "frequency"->"频次";case "duration"->"疗程";default->"填写信息";};}
 public static String text(Map<String,Object>b,String key,int max){
  String s=Objects.toString(b.get(key),"").trim();ApiError.require(!s.isEmpty(),label(key)+"不能为空");
  ApiError.require(s.length()<=max,label(key)+"过长");return s;
 }
 public static String optional(Map<String,Object>b,String key){String s=Objects.toString(b.get(key),"").trim();ApiError.require(s.length()<=10000,label(key)+"过长");return s;}
 public static long number(Map<String,Object>b,String key){try{return Long.parseLong(Objects.toString(b.get(key)));}catch(Exception e){throw new ApiError(400,label(key)+"须为整数");}}
 public static int positive(Map<String,Object>b,String key){long n=number(b,key);ApiError.require(n>0&&n<=10000,label(key)+"须为1—10000的整数");return (int)n;}
 public static BigDecimal money(Map<String,Object>b,String key){
  try{var v=new BigDecimal(Objects.toString(b.get(key)));ApiError.require(v.signum()>=0&&v.scale()<=2&&v.compareTo(new BigDecimal("99999999.99"))<=0,"金额须非负且最多两位小数");return v;}catch(NumberFormatException e){throw new ApiError(400,"金额格式错误");}
 }
 public static boolean flag(Map<String,Object>b,String key){return Boolean.parseBoolean(Objects.toString(b.get(key),"true"));}
 @SuppressWarnings("unchecked") public static List<Map<String,Object>> lines(Map<String,Object>b){
  Object o=b.get("items");ApiError.require(o instanceof List<?>&&!((List<?>)o).isEmpty()&&((List<?>)o).size()<=100,"至少填写一条明细，最多100条");
  var result=new ArrayList<Map<String,Object>>();for(Object x:(List<?>)o){ApiError.require(x instanceof Map<?,?>,"明细格式不正确");result.add((Map<String,Object>)x);}return result;
 }
}
