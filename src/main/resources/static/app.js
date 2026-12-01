'use strict';
const $ = s => document.querySelector(s);
const state = {jobs:[], handlers:[], page:0, pages:0, selected:null, history:[], stats:null, historyPage:0, historyPages:0, editId:null, executionId:null, busy:false, loading:false, version:0};
const presets = {
 log:{icon:'≡', title:'日志记录', description:'把一条消息写入应用日志，用最简单的方式观察调度。', parameters:{message:'Hello from TaskManager'}, help:'message 为必填字符串，最多 4000 个字符。'},
 delay:{icon:'◷', title:'延迟任务', description:'模拟耗时操作或业务失败，观察异步执行与状态变化。', parameters:{durationMs:1000,shouldFail:false}, help:'durationMs 为 0–30000 的整数；shouldFail 为布尔值。'},
 healthCheck:{icon:'↗', title:'健康检查', description:'检查已配置的服务端点，记录 HTTP 状态与响应耗时。', parameters:{target:'self'}, help:'target 是配置中的白名单名称，例如 self，不是任意 URL。'}
};
const esc = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const date = value => value ? new Date(value).toLocaleString('zh-CN',{hour12:false}) : '—';
const statuses = {PENDING:'等待执行',RUNNING:'执行中',SUCCESS:'成功',FAILED:'失败'};
const badge = s => '<span class="badge '+s+'">'+statuses[s]+'</span>';
const selected = () => state.jobs.find(j=>j.id===state.selected);
let toastTimer;
function toast(message){$('#toast').textContent=message;$('#toast').hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('#toast').hidden=true,4500);}
function showError(message){$('#error').textContent=message;$('#error').hidden=!message;}
async function api(path,options={}){
 const controller=new AbortController(), timer=setTimeout(()=>controller.abort(),12000);
 try{
  const response=await fetch(path,{...options,signal:controller.signal,headers:{'Content-Type':'application/json',...options.headers}});
  const data=await response.json().catch(()=>null);
  if(!response.ok)throw new Error(data?.errors?.map(e=>e.field+': '+e.message).join('；')||data?.detail||'请求失败（'+response.status+'）');
  if(data===null)throw new Error('服务返回了无法识别的数据。');
  return data;
 }catch(e){if(e.name==='AbortError')throw new Error('请求超时，请检查连接后刷新。');throw e;}
 finally{clearTimeout(timer);}
}
function renderJobs(){
 const term=$('#search').value.toLowerCase(), filter=$('#filter').value;
 const jobs=state.jobs.filter(j=>(j.name+' '+j.handlerName).toLowerCase().includes(term)&&(filter==='all'||j.enabled===(filter==='enabled')));
 $('#list').innerHTML=jobs.length?jobs.map(j=>'<button class="job '+(j.id===state.selected?'selected':'')+'" data-job="'+j.id+'" aria-pressed="'+(j.id===state.selected)+'"><span class="job-icon '+(presets[j.handlerName]?j.handlerName:'')+'">'+(presets[j.handlerName]?.icon||'◇')+'</span><div class="job-body"><div class="job-name">'+esc(j.name)+'</div><div class="job-meta"><span>'+esc(j.handlerName)+'</span><span>·</span><code>'+esc(j.cronExpression)+'</code></div><div class="job-next">'+(j.enabled?'下次执行 '+date(j.nextRunAt):'自动调度已暂停')+'</div></div><span class="badge '+(j.enabled?'enabled':'')+'">'+(j.enabled?'已启用':'已暂停')+'</span></button>').join(''):'<div class="empty">没有匹配的任务<br>创建一个计划，或调整本页筛选条件。</div>';
 $('#count').textContent=state.jobs.length;
 $('#enabled').textContent=state.jobs.filter(j=>j.enabled).length;
 $('#disabled').textContent=state.jobs.filter(j=>!j.enabled).length;
 $('#page-info').textContent='第 '+(state.page+1)+' / '+Math.max(1,state.pages)+' 页 · 每页 10 条';
 $('#prev').disabled=state.page===0;$('#next').disabled=state.page+1>=state.pages;
}
function renderDetail(){
 const j=selected();
 if(!j){$('#detail').innerHTML='<div class="empty large"><div class="empty-icon">⌁</div><h3>从一个任务开始</h3><p>创建你的第一个计划，查看它的执行轨迹。</p></div>';return;}
 const s=state.stats?.jobId===j.id?state.stats:null, cell=(label,value)=>'<div><dt>'+label+'</dt><dd>'+value+'</dd></div>';
 const stats=s?'<dl class="job-stats">'+cell('累计执行',s.total+' 次')+cell('成功率',s.successRatePercent==null?'—':s.successRatePercent+'%')+cell('平均耗时',s.averageDurationMs==null?'—':s.averageDurationMs+' ms')+cell('最近失败',date(s.lastFailureAt))+'</dl>':'';
 const rows=state.history.map(e=>'<button class="execution" data-execution="'+e.id+'"><span class="dot '+e.status+'"></span><span class="execution-body"><strong>'+(e.triggerType==='MANUAL'?'手动触发':'定时调度')+'</strong><small>'+date(e.createdAt)+'</small></span><span class="duration">'+(e.durationMs==null?'—':e.durationMs+' ms')+'</span>'+badge(e.status)+'<span>›</span></button>').join('');
 $('#detail').innerHTML='<div class="detail-top"><div class="kicker">JOB DETAILS</div><div class="detail-title"><h2>'+esc(j.name)+'</h2><span class="badge '+(j.enabled?'enabled':'')+'">'+(j.enabled?'已启用':'已暂停')+'</span></div><div class="id-text">'+j.id+'</div><div class="detail-actions"><button class="btn primary" data-action="trigger">▷ 立即执行</button><button class="btn" data-action="toggle">'+(j.enabled?'Ⅱ 暂停调度':'▷ 启用调度')+'</button><button class="btn" data-action="edit">编辑</button></div></div><dl class="definition"><div><dt>CRON 表达式</dt><dd><code>'+esc(j.cronExpression)+'</code></dd></div><div><dt>任务时区</dt><dd>'+esc(j.timezone)+'</dd></div><div><dt>处理器</dt><dd>'+esc(j.handlerName)+'</dd></div><div><dt>下次计划时间</dt><dd>'+date(j.nextRunAt)+'</dd></div></dl><details><summary>查看执行参数</summary><pre>'+esc(JSON.stringify(j.parameters,null,2))+'</pre></details>'+stats+'<div class="history-heading"><h3>执行轨迹</h3><small>点击记录查看详情</small></div><div class="history-summary">当前历史页：'+state.history.filter(e=>e.status==='SUCCESS').length+' 成功 · '+state.history.filter(e=>e.status==='FAILED').length+' 失败</div><div class="timeline">'+(rows||'<div class="empty">还没有执行记录<br>点击「立即执行」开始第一次运行。</div>')+'</div><div class="pagination"><span>执行历史 · 第 '+(state.historyPage+1)+' / '+Math.max(1,state.historyPages)+' 页</span><div><button class="icon-btn" data-action="history-prev" aria-label="上一页执行历史" '+(state.historyPage===0?'disabled':'')+'>←</button><button class="icon-btn" data-action="history-next" aria-label="下一页执行历史" '+(state.historyPage+1>=state.historyPages?'disabled':'')+'>→</button></div></div>';
 $('#detail').querySelectorAll('[data-action]').forEach(b=>b.disabled ||= state.busy);
}
async function loadHistory(){
 const id=state.selected,page=state.historyPage,version=++state.version;
 if(!id)return;
 const [data,stats]=await Promise.all([api('/api/v1/jobs/'+id+'/executions?page='+page+'&size=6'),api('/api/v1/jobs/'+id+'/stats')]);
 if(version!==state.version||id!==state.selected||page!==state.historyPage)return;
 state.history=data.content;state.historyPages=data.totalPages;state.stats=stats;
 const open=$('#detail details')?.open;renderDetail();if(open&&$('#detail details'))$('#detail details').open=true;
}
function renderHandlers(){
 $('#handlers').innerHTML=state.handlers.map(name=>{
  const p=presets[name];
  return '<article class="handler-card"><span class="job-icon '+(p?name:'')+'">'+(p?.icon||'◇')+'</span><h3>'+esc(name)+'</h3><b>'+esc(p?.title||'自定义处理器')+'</b><p>'+esc(p?.description||'应用中已注册的业务处理器，可通过 JSON 参数配置。')+'</p><pre>'+esc(JSON.stringify(p?.parameters||{},null,2))+'</pre><button class="btn" data-handler="'+esc(name)+'">使用此处理器 ↗</button></article>';
 }).join('');
}
async function refresh(){
 if(state.loading||state.busy)return;
 state.loading=true;$('#refresh').disabled=true;
 try{
  const [data,handlers,health]=await Promise.all([api('/api/v1/jobs?page='+state.page+'&size=10'),api('/api/v1/handlers'),api('/health')]);
  state.jobs=data.content;state.handlers=handlers;state.pages=data.totalPages;
  $('#total').textContent=data.totalElements;$('#handler-count').textContent=handlers.length;
  if(!selected()){state.selected=state.jobs[0]?.id||null;state.historyPage=0;state.history=[];}
  renderJobs();if(state.selected)await loadHistory();else renderDetail();
  renderHandlers();$('#connection').textContent=health.status==='UP'?'服务已就绪':'启动中';$('#connection').className='online';
  $('#updated').textContent='最近同步 '+new Date().toLocaleTimeString('zh-CN',{hour12:false});showError('');
 }catch(e){showError('同步失败，当前数据可能已过期。'+e.message);$('#connection').textContent='连接异常';$('#connection').className='';}
 finally{state.loading=false;$('#refresh').disabled=false;}
}
function fillParameters(name){
 const p=presets[name];$('#form').elements.parameters.value=JSON.stringify(p?.parameters||{},null,2);
 $('#parameter-help').textContent=p?.help||'请按照自定义处理器的约定填写参数。';
}
function openEditor(job=null,handler=null){
 if(!state.handlers.length){toast('处理器尚未加载，请检查连接后重试。');return;}
 state.editId=job?.id||null;const form=$('#form');form.reset();
 $('#handler-select').innerHTML=state.handlers.map(h=>'<option value="'+esc(h)+'">'+esc(h)+'</option>').join('');
 form.elements.name.value=job?.name||'';
 form.elements.handlerName.value=job?.handlerName||handler||state.handlers.find(h=>h==='log')||state.handlers[0];
 form.elements.timezone.value=job?.timezone||Intl.DateTimeFormat().resolvedOptions().timeZone||'UTC';
 form.elements.cronExpression.value=job?.cronExpression||'*/10 * * * * *';form.elements.enabled.checked=job?job.enabled:true;
 fillParameters(form.elements.handlerName.value);if(job)form.elements.parameters.value=JSON.stringify(job.parameters,null,2);
 $('#editor-title').textContent=job?'编辑任务':'创建任务';$('#form-error').hidden=true;$('#editor').showModal();form.elements.name.focus();
}
async function mutate(action){
 if(state.busy)return;const job=selected();if(!job)return;
 state.busy=true;renderDetail();let error;
 try{
  if(action==='trigger'){await api('/api/v1/jobs/'+job.id+'/trigger',{method:'POST'});state.historyPage=0;toast('已接受执行请求，结果将在执行轨迹中更新。');}
  else{await api('/api/v1/jobs/'+job.id+'/'+(job.enabled?'disable':'enable'),{method:'POST'});toast(job.enabled?'已暂停未来调度，已排队的执行仍会继续。':'已启用自动调度。');}
 }catch(e){error=e.message;}
 finally{state.busy=false;await refresh();if(error)showError(error);}
}
async function updateExecution(){
 const id=state.executionId;if(!id||!$('#execution-dialog').open)return;
 try{
  const e=await api('/api/v1/executions/'+id);if(id!==state.executionId)return;
  $('#execution-detail').innerHTML=badge(e.status)+'<p class="id-text">'+e.id+'</p><dl class="exec-data">'+[['触发方式',e.triggerType==='MANUAL'?'手动触发':'定时调度'],['执行耗时',e.durationMs==null?'—':e.durationMs+' ms'],['计划时间',date(e.scheduledAt)],['开始时间',date(e.startedAt)],['结束时间',date(e.finishedAt)],['创建时间',date(e.createdAt)]].map(([k,v])=>'<div><dt>'+k+'</dt><dd>'+esc(v)+'</dd></div>').join('')+'</dl><h3>执行结果</h3><pre>'+esc(e.result??'尚无结果')+'</pre>'+(e.errorMessage?'<h3>错误信息</h3><pre>'+esc(e.errorMessage)+'</pre>':'');
 }catch(e){if(id===state.executionId)$('#execution-detail').textContent=e.message;}
}
document.addEventListener('click',async event=>{
 const b=event.target.closest('button');if(!b)return;
 if(b.dataset.job){state.selected=b.dataset.job;state.historyPage=0;state.history=[];renderJobs();renderDetail();try{await loadHistory();}catch(e){showError(e.message);}}
 if(b.dataset.action){
  const a=b.dataset.action;if(a==='edit')openEditor(selected());
  else if(a.startsWith('history-')){state.historyPage+=a==='history-next'?1:-1;try{await loadHistory();}catch(e){showError(e.message);}}
  else await mutate(a);
 }
 if(b.dataset.execution){state.executionId=b.dataset.execution;$('#execution-detail').textContent='正在读取执行详情…';$('#execution-dialog').showModal();await updateExecution();}
 if(b.dataset.handler)openEditor(null,b.dataset.handler);
 if(b.dataset.cron)$('#form').elements.cronExpression.value=b.dataset.cron;
 if(b.classList.contains('close')&&!state.busy)$('#editor').close();
 if(b.dataset.view){
  const view=b.dataset.view;['jobs','handlers','guide'].forEach(v=>$('#'+v+'-view').hidden=v!==view);
  document.querySelectorAll('nav button').forEach(button=>button.classList.toggle('active',button.dataset.view===view));
  const labels={jobs:['任务管理','任务控制台','安排每一次执行，看见每一步进展。'],handlers:['处理器','处理器目录','用简单的接口，连接你的业务。'],guide:['运行原理','从计划到结果','沿着一次执行，理解 TaskManager 的工作方式。']};
  $('#breadcrumb').textContent=labels[view][0];$('#title').textContent=labels[view][1]+'。';$('#subtitle').textContent=labels[view][2];
 }
});
$('#create').onclick=()=>openEditor();$('#refresh').onclick=refresh;
$('#search').oninput=renderJobs;$('#filter').onchange=renderJobs;
$('#prev').onclick=()=>{if(state.loading)return;state.page--;refresh();};
$('#next').onclick=()=>{if(state.loading)return;state.page++;refresh();};
$('#handler-select').onchange=e=>fillParameters(e.target.value);
$('#close-execution').onclick=()=>{$('#execution-dialog').close();state.executionId=null;};
$('#editor').addEventListener('cancel',e=>{if(state.busy)e.preventDefault();});
$('#form').onsubmit=async event=>{
 event.preventDefault();if(state.busy)return;
 const form=event.currentTarget;$('#form-error').hidden=true;
 try{
  let parameters;try{parameters=JSON.parse(form.elements.parameters.value);}catch{throw new Error('参数不是有效的 JSON，请检查引号、逗号和括号。');}
  if(!parameters||Array.isArray(parameters)||typeof parameters!=='object')throw new Error('执行参数必须是 JSON 对象。');
  const body={name:form.elements.name.value.trim(),handlerName:form.elements.handlerName.value,timezone:form.elements.timezone.value.trim(),cronExpression:form.elements.cronExpression.value.trim(),parameters,enabled:form.elements.enabled.checked};
  state.busy=true;$('#save').disabled=true;
  const job=await api('/api/v1/jobs'+(state.editId?'/'+state.editId:''),{method:state.editId?'PUT':'POST',body:JSON.stringify(body)});
  $('#editor').close();state.page=0;state.selected=job.id;state.historyPage=0;toast(state.editId?'任务已更新。':'任务已创建。');
 }catch(e){$('#form-error').textContent=e.message;$('#form-error').hidden=false;}
 finally{state.busy=false;$('#save').disabled=false;await refresh();}
};
refresh();
setInterval(()=>{if(!document.hidden&&!$('#editor').open){refresh();updateExecution();}},5000);

