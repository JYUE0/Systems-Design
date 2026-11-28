package cn.dental;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
@Component @Order(0)
public class SchemaUpgrade implements CommandLineRunner {
 final Db db;SchemaUpgrade(Db db){this.db=db;}
 public void run(String...args)throws Exception{
  try(var c=db.jdbc.getDataSource().getConnection();var cols=c.getMetaData().getColumns(c.getCatalog(),null,"banner","image_key")){
   if(!cols.next()){db.update("ALTER TABLE banner ADD COLUMN image_key VARCHAR(100)");db.update("ALTER TABLE banner ADD COLUMN image_mime VARCHAR(100)");}
  }  try(var c=db.jdbc.getDataSource().getConnection();var cols=c.getMetaData().getColumns(c.getCatalog(),null,"appointment","followup_visit_id")){
   if(!cols.next())db.update("ALTER TABLE appointment ADD COLUMN followup_visit_id BIGINT");
  }
 }
}