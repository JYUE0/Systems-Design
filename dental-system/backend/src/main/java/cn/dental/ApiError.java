package cn.dental;
public class ApiError extends RuntimeException {
 public final int status;
 public ApiError(int status,String message){super(message);this.status=status;}
 public static void require(boolean ok,String message){if(!ok)throw new ApiError(400,message);}
}
