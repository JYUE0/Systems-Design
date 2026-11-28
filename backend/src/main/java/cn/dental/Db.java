package cn.dental;
import java.sql.Statement;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
@Component
public class Db {
 final JdbcTemplate jdbc;
 Db(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public List<Map<String,Object>> list(String sql,Object... args){return jdbc.queryForList(sql,args);}
 public Map<String,Object> one(String sql,Object... args){
  var rows=list(sql,args); if(rows.isEmpty())throw new ApiError(404,"记录不存在"); return rows.get(0);
 }
 public long count(String sql,Object... args){return jdbc.queryForObject(sql,Long.class,args);}
 public int update(String sql,Object... args){return jdbc.update(sql,args);}
 public long insert(String sql,Object... args){
  var key=new GeneratedKeyHolder();jdbc.update(c->{var s=c.prepareStatement(sql,new String[]{"id"});
   for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);return s;},key);
  return Objects.requireNonNull(key.getKey()).longValue();
 }
 public static long id(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
}
