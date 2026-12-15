const term=new Terminal({cursorBlink:true,fontSize:12,lineHeight:1.45,fontFamily:'Consolas,"Noto Sans Mono",monospace',scrollback:20000,theme:{background:'#0c1016',foreground:'#c5cedb',cursor:'#b4efd5',selectionBackground:'#3c5b50'},allowProposedApi:false});
const fit=new FitAddon.FitAddon();term.loadAddon(fit);term.open(document.getElementById('terminal'));
let autoCopy=true,copyTimer=null,marker=null,capturing=false,lastCopied='',connected=false,submitted='',epoch=0,sending=false;
function resize(){fit.fit();Android.resize(term.cols,term.rows)}new ResizeObserver(resize).observe(document.getElementById('terminal'));
function setConnection(text){connected=text.includes('已连接');document.getElementById('badge').textContent=connected?'已连接':text.includes('正在')?'连接中':'未连接';document.getElementById('dot').style.background=connected?'#b4efd5':'#e8bf6d';const error=document.getElementById('error');error.hidden=connected||text.includes('正在');error.textContent=text;}
function setAutoCopy(on){autoCopy=on;const b=document.getElementById('auto');b.classList.toggle('on',on);b.setAttribute('aria-checked',String(on));if(!on)clearTimeout(copyTimer);}
function clearScreen(){if(Android.clearHistory)Android.clearHistory();epoch++;clearTimeout(copyTimer);pendingCopies.clear();capturing=false;submitted='';lastCopied='';term.reset();document.getElementById('copyState').textContent='已清屏';}
function beginResult(){clearScreen();capturing=true;document.getElementById('copyState').textContent='接收本次输出中…';}
function lines(start){const b=term.buffer.active;let text='';for(let i=start;i<b.length;i++){const l=b.getLine(i);if(!l)continue;text+=l.translateToString(true);if(!b.getLine(i+1)?.isWrapped)text+='\n';}return text.replace(/\s+$/,'');}
function result(){if(!capturing)return '';let text=lines(0);const echo=submitted.replace(/\r\n?/g,'\n').replace(/\n+$/,'');
 if(text===echo||echo.startsWith(text))return '';
 if(text.startsWith(echo+'\n'))text=text.slice(echo.length+1);
 text=text.replace(/(?:^|\n)[^\n]*[\w.-]+@[^\n]*[#$] ?$/,'');return text.trimEnd();}
let copySerial=0;const pendingCopies=new Map(),feedbackTimers={};
function requestCopy(text,target,automatic){const id=++copySerial;pendingCopies.set(id,{text,target,automatic});Android.copy(text,automatic,id);}
function copyFinished(id,success){const job=pendingCopies.get(id);if(!job)return;pendingCopies.delete(id);if(!success){document.getElementById('copyState').textContent='复制失败，请重试';return;}
 document.getElementById('copyState').textContent=job.automatic?'✓ 最新输出已复制 · '+job.text.length.toLocaleString()+' 字符':'✓ 已复制';
 if(job.automatic){lastCopied=job.text;return;}
 const button=document.getElementById(job.target);clearTimeout(feedbackTimers[job.target]);button.textContent='✓ 已复制';button.style.color='var(--accent)';
 feedbackTimers[job.target]=setTimeout(()=>{button.textContent=job.target==='copyAll'?'复制全部':'复制结果';button.style.color='';},1800);
}
function copyResult(){const text=term.getSelection()||result();if(text)requestCopy(text,'copyResult',false);else document.getElementById('copyState').textContent='暂无结果，先执行一条命令';}
function copyAll(){const text=term.getSelection()||result();if(text)requestCopy(text,'copyAll',false);}
function output(text){term.write(text,()=>{if(!capturing||!autoCopy||term.buffer.active.type==='alternate')return;clearTimeout(copyTimer);copyTimer=setTimeout(()=>{const text=result();if(text&&text!==lastCopied)requestCopy(text,null,true);},1000);});}
function command(text){if(!connected){document.getElementById('copyState').textContent='连接成功后即可执行';return false;}if(sending)return false;sending=true;
 term.write('',()=>{beginResult();submitted=text.replace(/\r\n?/g,'\n');Android.send(submitted.replace(/\n/g,'\r')+'\r');sending=false;});return true;}
function submit(){const el=document.getElementById('command');if(el.value.trim()&&command(el.value)){el.value='';el.style.height='auto';}}
function sendKey(text){Android.send(text);}
function pasteText(text){const el=document.getElementById('command');const start=el.selectionStart,end=el.selectionEnd;el.value=el.value.slice(0,start)+text+el.value.slice(end);el.focus();el.selectionStart=el.selectionEnd=start+text.length;el.style.height=Math.min(100,el.scrollHeight)+'px';}
term.onData(text=>{pasteText(text.replace(/\r/g,'\n'));});
// Enter adds a newline only. Sending requires an explicit button click.
function focusTerminal(){term.focus()}
resize();

function setFontSize(n){term.options.fontSize=Math.max(10,Math.min(22,n));resize();}
function setHost(name,user,host){document.querySelector(".connection b").textContent=name||"SSH 主机";document.querySelector(".identity").textContent=user+" @ "+host;}

function restoreSession(text){epoch++;clearTimeout(copyTimer);pendingCopies.clear();term.reset();term.write(text);}
