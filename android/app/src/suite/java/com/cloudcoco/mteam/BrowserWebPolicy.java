package com.cloudcoco.mteam;

import java.net.URI;

/** NAS desktop credentials stay inside the authenticated HTTPS mount. */
public final class BrowserWebPolicy {
 private BrowserWebPolicy(){}
 public static boolean allowed(String origin,String target){
  try{
   URI a=new URI(origin),b=new URI(target);String path=b.getPath();
   if(!"https".equals(a.getScheme())||!"https".equals(b.getScheme())||a.getHost()==null||!a.getHost().equalsIgnoreCase(b.getHost())||a.getPort()!=b.getPort()||b.getRawUserInfo()!=null||path==null||!path.startsWith("/mteam-browser/")||path.contains("%")||path.contains("\\"))return false;
   for(String segment:path.split("/"))if(segment.equals(".")||segment.equals(".."))return false;
   return true;
  }catch(Exception e){return false;}
 }
}
