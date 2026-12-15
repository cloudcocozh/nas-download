package com.cloudcoco.mteam;

import android.content.Context;
import org.json.*;

/** Allowlisted export: never includes URLs, account names, cookies, task titles or trackers. */
public final class ServiceDiagnostics {
  private ServiceDiagnostics(){}
  static int compare(String a,String b){
    if(a==null||b==null||!a.matches("[0-9]+(\\.[0-9]+){1,3}")||!b.matches("[0-9]+(\\.[0-9]+){1,3}"))return Integer.MIN_VALUE;
    String[] x=a.split("\\."),y=b.split("\\.");
    try{for(int i=0;i<Math.max(x.length,y.length);i++){long n=i<x.length?Long.parseLong(x[i]):0,m=i<y.length?Long.parseLong(y[i]):0;if(n!=m)return n<m?-1:1;}return 0;}catch(Exception e){return Integer.MIN_VALUE;}
  }
  static String version(String s){return s!=null&&s.matches("[0-9]+(\\.[0-9]+){1,3}")?s:"未知";}
  public static String compatibility(String app,JSONObject data){
    if(data==null)return "尚未检查后端";
    int result=compare(app,data.optString("minimum_app_version"));
    if(result==Integer.MIN_VALUE)return "后端未提供可核验的最低版本";
    if(result<0)return "需要更新 App；当前后端要求 "+version(data.optString("minimum_app_version"))+" 或更新版本";
    if(data.optInt("api_version",-1)!=1)return "接口版本未兼容，请核对后端版本";
    return "版本兼容";
  }
  public static String report(Context c,JSONObject capability,JSONObject overview){
    StringBuilder out=new StringBuilder("Nas Download 诊断\nApp: ").append(version(SuiteTheme.version(c)))
      .append("\nAndroid API: ").append(android.os.Build.VERSION.SDK_INT)
      .append("\n后端: ").append(capability==null?"未读取":version(capability.optString("backend_version")))
      .append("\n兼容性: ").append(compatibility(SuiteTheme.version(c),capability))
      .append("\n后台提醒: ").append(SuiteNotifications.anyEnabled(c)?"已选择下载器":"关闭")
      .append("\n通知权限: ").append(SuiteNotifications.allowed(c)?"允许":"未允许");
    JSONArray sources=overview==null?null:overview.optJSONArray("downloaders");
    if(sources!=null)for(int i=0;i<sources.length();i++){JSONObject s=sources.optJSONObject(i);if(s==null||!NotificationRules.validId(s.optString("id")))continue;
      out.append("\n").append(SuiteNotifications.name(s.optString("id"))).append(": ").append("ok".equals(s.optString("status"))?"可读取":"读取未确认");
      JSONObject summary=s.optJSONObject("summary");if(summary!=null){long count=summary.optLong("total_count",-1);if(count>=0)out.append("，任务数 ").append(count);}
    }
    return out.append("\n").append(NasRoute.report()).append("\n不包含地址、账号、凭证、文件名、Tracker 或原始日志。\n生成时间: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.CHINA).format(new java.util.Date())).toString();
  }
  public static String changes(){return "3.1.5\n\n• 首页中部左右滑动或点圆点，切换正在下载和四个下载器的概览，两页保持同高。\n• 查看各下载器的下载和上传速度、任务完成数、今日上传量。点行进入对应下载器，点汇总查看合计。\n\n3.1.4\n\n• 桌面、首页及连接页统一使用带蓝色下载徽标的四盘位 NAS 立体图标。适配 Android 单色主题图标。\n\n3.1.3\n\n• 首页拉到顶部后继续下拉可查看进度环，显示「松开刷新」时松手，更新下载、速度与三个站点的状态。\n• 轻拉或往回推可取消。更新失败时保留上次数据并提示，不自动重复刷新。\n\n3.1.2\n\n• 首页与签到详情按站点分别显示馒头网页保活、HDFans 和 OurBits 签到结果。\n• 签到日期按北京时间核对，区分未连接、读取失败和今天暂无记录。返回首页时重新核对。\n\n3.1.1\n\n• 修正首页设备图的浅色边缘，适配深色模式和窄屏。\n• 停留首页不再定时刷新。返回首页、暂停任务或点设备卡片中的「立即刷新」时更新。\n• 更新时保留同一账号的任务和封面，显示最近更新时间。\n\n3.1.0\n\n• 首页直达主下载任务、站点动态与统计，右上角保留终端和记录。\n• PT 全新海报布局，搜索页可切换影视与站点直搜。\n• 下载页显示近期真实采样速度和任务状态，设置页集中管理站点与连接。\n\n3.0.1\n\n• 按账号查看 NAS 上的 PT 和搜索下载批次，逐项核对处理结果。\n• 连接与耗时中可查看最近的网络请求，切换私网优先。\n• 翻页时复用卡片，释放离屏的大图。\n\n3.0.0\n\n• PT 海报显示画质和免费标记。可在设置切换启动页面。\n• 站点直搜可切换范围，PT 和 NAS 搜索可对比资源版本。\n• PT 提交记录按批次核对新增、已有、失败和待确认项。\n• 优化连接复用、分页和封面加载。\n\n2.5.43\n\n• 修正 PT 单站和全站搜索范围。\n\n2.5.42\n\n• 翻页、刷新、筛选和切站保留已勾选资源。\n• 待提交选择独立保存，返回页面可继续多选。\n• 清空已选需确认；NAS 接收后仅移除该批资源。\n\n2.5.41\n\n• 站点直搜直接查询馒头、HDFans、OurBits 三站。\n• 不经过影片识别，分别显示站点进度与失败状态。\n• 保留已返回资源，修正直搜结果的返回入口。\n\n2.5.40\n\n• 顶部恢复独立小房子主页按钮。\n• 统一文字按钮与选择菜单的高度、圆角、字号和按压反馈。\n• 任务详情底部三个操作等宽等高，移除独立大关闭按钮。\n• 移除账户页写死的旧版本号，当前版本统一在设置内显示。\n\n2.5.39\n\n• 展示菜单补齐超大图、大图、列表，三种布局分别生效。\n• 女优与论坛分别直达新版页面，移除旧资源栏目。\n• 女优目录采用新版卡片、搜索及布局选择。\n• 论坛版块使用统一线条图标与紧凑布局。\n\n2.5.38\n\n• 按已确认效果图重设计设置、PT 与下载界面。\n• 设置分为六类，三个站点分别管理。\n• 顶部选择器、筛选按钮与线条图标统一。\n• 下载列表改为紧凑进度行，增加暂停筛选。\n\n2.5.35\n\n• 馒头分类恢复普通区、成人区及网站父子分类的逐级展开。\n• 已选分类显示完整路径，父分类包含其下级资源。\n\n2.5.34\n\n• 可见封面优先加载，刷新列表复用图片，失败后自动重试。\n• 两站图片由 NAS 缓存缩略图，手机通过 NAS 获取。\n• 去掉图片点击重试，资源卡片只负责查看详情。\n\n2.5.33\n\n• HDFans、OurBits 可见资源从原网页补取封面并缓存。\n• 列表、分类和站点功能恢复轻量入口。\n• 搜索页恢复站点直搜。\n\n2.5.32\n\n• PT 三站独立资源、分类筛选和全站搜索，支持跨站多选后台下载。\n• 主页增加三站入口，下载管理与上传统计补齐 OurBits。\n• 站点按钮增加选中态、背景和按压反馈。\n\n2.5.31\n\n• PT 新增三站选择，OurBits 资源搜索、主下载器下载及现有刷流控制。\n• 各站签到与保活支持查看状态、签到时间和启停设置。\n\n2.5.26\n\n• 馒头资源、站内搜索和女优关联资源支持批量下载。\n• 资源详情可加入批量下载，馒头批量支持目录选择和原请求回执核对。\n\n2.5.25\n\n• NAS 搜索的 PT 结果支持勾选后批量提交到主下载器。\n• 固定操作栏显示进度和每项结果，回执待确认时暂停本批。\n\n2.5.24\n\n• 刷流控制新增固定操作状态栏：提交、排队、执行、完成和失败全程可见。\n• 按钮增加按压反馈，不可操作时解释原因；超时可核对原请求，不重复提交。\n• 保存最近操作结果，区分设置已保存与检查已完成。\n\n2.5.23\n\n• 设置新增馒头刷流控制：实时状态、现有换血规则开关、手动检查、自动选种启停。\n• 操作编号持久保存，避免重复提交；馒头优选开关独立于其他下载器。\n\n2.5.22\n\n• 任务详情缩小字号，紧凑表格，底部改为单行工具栏。\n• 网页资料持久缓存，封面读取预留详情额度；限流原因和重试时间分开显示。\n\n2.5.21\n\n• 下载中和已完成任务的详情加入对应网页图片、版本、大小、字幕、音轨及原介绍。\n• 网页资料按准确资源关联获取并缓存，缺失信息明确提示。\n\n2.5.20\n\n• 转入永久保存时可选择电影、电视剧、动漫或学习资料。\n• 直接保存到对应分类目录，不再创建永久保留或编号文件夹。\n• 复制失败时，在所选目录校验并补下载，原任务受保护。\n\n2.5.19\n\n• 分别提示证书过期、证书信任或身份验证失败、加密握手失败和连接中断。\n• 握手中断不再统一提示检查证书和手机时间。\n• 连接诊断可复制本次错误类别，不包含地址、凭证和原始日志。\n• 连接未成功时明确显示「尚未连接到后端」。";}
}
