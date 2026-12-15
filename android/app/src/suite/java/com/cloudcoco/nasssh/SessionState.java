package com.cloudcoco.nasssh;

/** Session lifetime is independent from any terminal window. */
public final class SessionState {
  public interface Resource { void close(); }
  public interface View {
    void snapshot(String status, String history);
    void output(String text);
    void status(String text);
  }
  private int generation;
  private Resource resource;
  private View view;
  private String status="未连接 · 可在设置中连接";
  private final StringBuilder history=new StringBuilder();
  public synchronized int begin(Resource next) {
    release(); generation++; resource=next; history.setLength(0);
    status="正在连接…";
    if(view!=null)view.snapshot(status, "");
    return generation;
  }
  public synchronized boolean active() { return resource!=null; }
  public synchronized boolean current(int token) { return resource!=null&&generation==token; }
  public synchronized void attach(View next) { view=next; next.snapshot(status,history.toString()); }
  public synchronized void detach(View old) { if(view==old)view=null; }
  public synchronized void output(int token, String text) {
    if(!current(token))return;
    history.append(text);if(history.length()>262144)history.delete(0,history.length()-262144);
    if(view!=null)view.output(text);
  }
  public synchronized void status(int token, String text) {
    if(!current(token))return;status=text;if(view!=null)view.status(text);
  }
  public synchronized void finish(int token, String text) {
    if(!current(token))return;release();generation++;status=text;if(view!=null)view.status(text);
  }
  public synchronized void disconnect() {
    release();generation++;status="已断开 · 点击连接可重连";if(view!=null)view.status(status);
  }
  public synchronized void clearHistory(){history.setLength(0);}
  private void release(){Resource old=resource;resource=null;if(old!=null)old.close();}
}
