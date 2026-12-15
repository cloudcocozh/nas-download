package com.cloudcoco.mteam;

/** Shared wording for command receipts; saving a switch is distinct from execution. */
final class ControlFeedback {
 enum Stage { IDLE, READING, CONFIRMING, SUBMITTING, VERIFYING, QUEUED, RUNNING, SAVED, COMPLETED, FAILED, UNCONFIRMED, BLOCKED }
 static Stage stageFor(String status,String action){
  switch(status){case "queued":return Stage.QUEUED;case "running":return Stage.RUNNING;case "applying":return Stage.SUBMITTING;case "completed":return "check".equals(action)?Stage.COMPLETED:Stage.SAVED;case "failed":case "interrupted":return Stage.FAILED;default:return Stage.UNCONFIRMED;}
 }
 static Stage afterRefreshFailure(Stage previous){return previous==Stage.SAVED||previous==Stage.COMPLETED||previous==Stage.FAILED?previous:Stage.FAILED;}
 static int timeoutSeconds(boolean write){return write?20:15;}
 static boolean inProgress(Stage s){return s==Stage.READING||s==Stage.SUBMITTING||s==Stage.VERIFYING||s==Stage.QUEUED||s==Stage.RUNNING;}
 static String blockReason(boolean busy,boolean pending,boolean ready,boolean fresh,boolean available){
  if(busy)return "正在处理当前请求，请稍等；顶部会显示进度";
  if(pending)return "有一条操作尚未确认，请先点顶部的「核对操作」";
  if(!available)return "这条规则当前无法读取，暂不能修改；请刷新状态";
  if(!ready)return "控制器手动通道未就绪，暂不能提交；请刷新状态";
  if(!fresh)return "控制器状态已过期，请先刷新状态再操作";
  return "";
 }
 static String title(Stage s){switch(s){
  case READING:return "正在刷新状态";case CONFIRMING:return "等待你确认";case SUBMITTING:return "正在提交操作";case VERIFYING:return "正在核对结果";case QUEUED:return "后端已收到 · 等待执行";case RUNNING:return "控制器正在执行";case SAVED:return "后端已确认保存";case COMPLETED:return "检查已完成";case FAILED:return "操作未完成";case UNCONFIRMED:return "结果尚未确认";case BLOCKED:return "本次点击未提交";default:return "操作反馈";}}
 static String buttonLabel(Stage s,String fallback){switch(s){case SUBMITTING:return "正在提交…";case VERIFYING:return "正在核对…";case QUEUED:return "检查已排队…";case RUNNING:return "检查正在执行…";case UNCONFIRMED:return "待核对操作结果";default:return fallback;}}
}
