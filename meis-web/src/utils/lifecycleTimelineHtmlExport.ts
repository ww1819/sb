/** AST-LC-TIMELINE-01：自包含交互历程图 HTML（可滚可拖、点节点看详情） */

import { escapeHtml, formatExportDate } from '@/utils/excelHtmlExport'
import type { LifecycleTimelineDomain } from '@/utils/lifecycleTimelineDomain'
import { lifecycleDomainLabel } from '@/utils/lifecycleTimelineDomain'
import { lifecycleExportBasename } from '@/utils/lifecycleTimelineExport'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'

export type TimelineExportPoint = {
  id: string
  x: number
  y: number
  color: string
  hollow: boolean
  icon: string | null
  cat: string
  badge: string
  name: string
  detail: Record<string, string>
}

export type TimelineExportSnapshot = {
  domain: LifecycleTimelineDomain
  labelW: number
  headH: number
  canvasW: number
  canvasH: number
  rows: {
    key: string
    subLabel: string
    majorLabel: string
    y: number
    bg: string
    fg: string
    border: string
    majorEnd: boolean
    pair?: { okLabel: string; failLabel: string }
  }[]
  majors: { key: string; label: string; y: number; h: number; bg: string; border: string }[]
  ticks: {
    key: string
    xLeft: number
    width: number
    showTime: boolean
    day: string
    time: string
    label: string
  }[]
  points: TimelineExportPoint[]
  lines: { d: string; dash: string | null; color: string; wide?: boolean }[]
  colEdges: number[]
}

function formatTime(v: unknown): string {
  if (v == null || v === '') return '—'
  return formatDisplayDateTime(v)
}

export function sanitizeNodeDetail(raw: Record<string, unknown>): Record<string, string> {
  const pick = (keys: string[], label: string) => {
    for (const k of keys) {
      const v = raw[k]
      if (v != null && String(v).trim() !== '') return [label, String(v)] as const
    }
    return null
  }
  const rows: [string, string][] = []
  const add = (item: readonly [string, string] | null) => {
    if (item) rows.push([item[0], item[1]])
  }
  add(pick(['occurred_at'], '发生时间'))
  if (rows.length) rows[0] = ['发生时间', formatTime(rows[0][1])]
  add(pick(['_majorLabel'], '大阶段'))
  add(pick(['_subLabel', 'stageLabel', 'stage'], '阶段'))
  add(pick(['resultLabel', 'result'], '结果'))
  add(pick(['title'], '摘要'))
  add(pick(['bizNo'], '单号'))
  add(pick(['chainNo', 'chain_no'], '采购过程编号'))
  add(pick(['slotNo', 'slot_no'], '台份编号'))
  add(pick(['serialNumber', 'serial_number'], '序列号'))
  add(pick(['attemptNo'], '轮次'))
  const linkRaw = raw.linkType || raw.link_type
  if (linkRaw != null && String(linkRaw).trim() !== '') {
    add(['关联方式', resolveCodedLabel({ dictType: 'lifecycle_link_type', value: linkRaw }) || String(linkRaw)] as const)
  }
  const chRaw = raw.channel || raw.client
  if (chRaw != null && String(chRaw).trim() !== '') {
    add(['途径', resolveCodedLabel({ dictType: 'execution_channel', value: chRaw }) || String(chRaw)] as const)
  }
  add(pick(['operator_name', 'operatorName', 'updated_by_name', 'created_by_name'], '操作人'))
  const out: Record<string, string> = {}
  for (const [k, v] of rows) out[k] = v
  if (raw.attemptNo != null && out['轮次'] && !String(out['轮次']).includes('第')) {
    out['轮次'] = `第${raw.attemptNo}次`
  }
  return out
}

export function buildInteractiveTimelineHtml(opts: {
  deviceCode: string
  deviceName: string
  domain: LifecycleTimelineDomain
  snapshot: TimelineExportSnapshot
  nodes: Record<string, unknown>[]
}): string {
  const title = lifecycleDomainLabel(opts.domain)
  const dataJson = JSON.stringify(opts.snapshot).replace(/</g, '\\u003c')
  const tableRows = opts.nodes
    .slice()
    .sort((a, b) => String(a.occurred_at || '').localeCompare(String(b.occurred_at || '')))
    .map((n) => {
      const cols = [
        formatTime(n.occurred_at),
        String(n.stageLabel || n.stage || ''),
        String(n.resultLabel || n.result || ''),
        String(n.title || ''),
        String(n.bizNo || ''),
        String(n.chainNo || n.chain_no || ''),
        String(n.slotNo || n.slot_no || ''),
        n.attemptNo != null ? `第${n.attemptNo}次` : ''
      ]
      return `<tr>${cols.map((c) => `<td>${escapeHtml(c)}</td>`).join('')}</tr>`
    })
    .join('')

  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>${escapeHtml(title)} · ${escapeHtml(opts.deviceCode || '')}</title>
<style>
:root{--ink:#1a1d23;--muted:#64748b;--line:#e2e8f0;--panel:#fff;--bg:#f8fafc;--accent:#2f6fed;--label-w:${opts.snapshot.labelW}px;--head-h:${opts.snapshot.headH}px}
*{box-sizing:border-box}
body{margin:0;font:13px/1.5 "Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;color:var(--ink);background:var(--bg)}
header{padding:14px 18px;background:var(--panel);border-bottom:1px solid var(--line);position:sticky;top:0;z-index:20}
header h1{margin:0 0 4px;font-size:18px;font-weight:650}
header p{margin:0;color:var(--muted);font-size:12px}
.hint{margin:8px 18px 0;color:var(--muted);font-size:12px}
.board{margin:10px 18px 18px;background:var(--panel);border:1px solid var(--line);border-radius:10px;overflow:hidden;height:min(72vh,760px);display:flex;flex-direction:column}
.ft{position:relative;flex:1;min-height:0;overflow:hidden;background:#fff;user-select:none;cursor:grab}
.ft.is-drag{cursor:grabbing}
.corner{position:absolute;left:0;top:0;width:var(--label-w);height:var(--head-h);z-index:5;background:#f8fafc;border-right:1px solid var(--line);border-bottom:1px solid var(--line);display:grid;grid-template-columns:68px 1fr 84px 40px 40px 40px 40px;font-size:11px;font-weight:600;color:#475569}
.corner span{display:flex;align-items:center;justify-content:center;border-right:1px solid #eef2f7;padding:4px}
.top{position:absolute;left:var(--label-w);top:0;right:0;height:var(--head-h);overflow:hidden;z-index:4;background:#fff;border-bottom:1px solid var(--line)}
.top-inner{position:relative;height:100%;will-change:transform}
.tick{position:absolute;top:0;bottom:0;border-right:1px solid #eef2f7;padding:6px 4px;text-align:center;font-size:11px;color:#334155}
.tick .d{display:block;font-weight:600}
.tick .t{display:block;color:var(--muted);font-size:10px}
.left{position:absolute;left:0;top:var(--head-h);bottom:0;width:var(--label-w);overflow:hidden;z-index:4;background:#fff;border-right:1px solid var(--line)}
.left-inner{position:relative;will-change:transform}
.major{position:absolute;left:0;width:68px;display:flex;align-items:center;justify-content:center;writing-mode:vertical-rl;transform:rotate(180deg);font-size:12px;font-weight:700;border-bottom:1px solid var(--line)}
.row{position:absolute;left:68px;right:0;height:52px;display:grid;grid-template-columns:1fr 84px 40px 40px 40px 40px;border-bottom:1px solid #eef2f7;font-size:12px}
.row .sub{display:flex;align-items:center;padding:0 8px;font-weight:600;border-right:1px solid #eef2f7}
.row .cell{display:flex;align-items:center;justify-content:center;border-right:1px solid #eef2f7;color:#94a3b8;font-size:10px}
.chart{position:absolute;left:var(--label-w);top:var(--head-h);right:0;bottom:0;overflow:hidden;z-index:1;background:
  linear-gradient(#f1f5f9 1px,transparent 1px) 0 0/100% 52px,
  #fff}
.chart-inner{position:relative;will-change:transform}
.grid-v{position:absolute;top:0;bottom:0;width:0;border-left:1px solid #eef2f7}
svg.lines{position:absolute;left:0;top:0;overflow:visible;pointer-events:none}
.node{position:absolute;width:18px;height:18px;margin:-9px 0 0 -9px;border-radius:50%;border:2px solid;display:flex;align-items:center;justify-content:center;font-size:9px;font-weight:700;background:#fff;cursor:pointer;z-index:2}
.node .nm{position:absolute;left:14px;top:-2px;white-space:nowrap;font-size:11px;color:#334155;pointer-events:none;max-width:120px;overflow:hidden;text-overflow:ellipsis}
.node.is-on{box-shadow:0 0 0 3px rgba(47,111,237,.25)}
.detail{position:absolute;right:12px;top:calc(var(--head-h) + 12px);width:280px;max-height:calc(100% - var(--head-h) - 24px);overflow:auto;background:rgba(15,23,42,.92);color:#fff;border-radius:10px;padding:12px 14px;z-index:8;display:none;box-shadow:0 12px 30px rgba(0,0,0,.25)}
.detail.show{display:block}
.detail h3{margin:0 0 8px;font-size:13px}
.detail .kv{display:grid;grid-template-columns:72px 1fr;gap:4px 8px;font-size:12px}
.detail .k{color:#94a3b8}
.detail .v{word-break:break-all}
.detail .x{position:absolute;right:8px;top:6px;border:0;background:transparent;color:#cbd5e1;cursor:pointer;font-size:16px}
section.table{margin:0 18px 24px;background:var(--panel);border:1px solid var(--line);border-radius:10px;overflow:auto}
section.table h2{margin:0;padding:12px 14px;font-size:14px;border-bottom:1px solid var(--line)}
table{width:100%;border-collapse:collapse;font-size:12px}
th,td{border-bottom:1px solid var(--line);padding:6px 8px;text-align:left;white-space:nowrap}
th{background:#f8fafc;position:sticky;top:0}
</style>
</head>
<body>
<header>
  <h1>${escapeHtml(title)}</h1>
  <p>设备编码：${escapeHtml(opts.deviceCode || '—')}　设备名称：${escapeHtml(opts.deviceName || '—')}　导出：${escapeHtml(formatExportDate())}　事件：${opts.nodes.length}</p>
</header>
<p class="hint">在图表空白处按住拖拽平移；滚轮上下滚动；点击节点查看详情。本文件可离线用浏览器打开。</p>
<div class="board" id="board">
  <div class="ft" id="ft">
    <div class="corner"><span>${opts.domain === 'hospital' ? '事件' : '大阶段'}</span><span>${opts.domain === 'hospital' ? '阶段' : '细分域'}</span><span>结果</span><span>挂起</span><span>继续</span>${opts.domain === 'hospital' ? '' : '<span>结束</span><span>作废</span>'}</div>
    <div class="top"><div class="top-inner" id="topInner"></div></div>
    <div class="left"><div class="left-inner" id="leftInner"></div></div>
    <div class="chart" id="chart"><div class="chart-inner" id="chartInner"></div></div>
    <aside class="detail" id="detail"><button class="x" id="detailClose" type="button" aria-label="关闭">×</button><h3 id="detailTitle">节点详情</h3><div class="kv" id="detailKv"></div></aside>
  </div>
</div>
<section class="table">
  <h2>事件明细</h2>
  <table>
    <thead><tr><th>发生时间</th><th>阶段</th><th>结果</th><th>摘要</th><th>单号</th><th>采购过程编号</th><th>台份编号</th><th>轮次</th></tr></thead>
    <tbody>${tableRows}</tbody>
  </table>
</section>
<script>
const DATA = ${dataJson};
(function(){
  var sl=0, st=0, dragging=false, sx=0, sy=0, s0=0, t0=0;
  var ft=document.getElementById('ft');
  var topInner=document.getElementById('topInner');
  var leftInner=document.getElementById('leftInner');
  var chartInner=document.getElementById('chartInner');
  var detail=document.getElementById('detail');
  var detailKv=document.getElementById('detailKv');
  var detailTitle=document.getElementById('detailTitle');
  var maxX=Math.max(0, DATA.canvasW - (ft.clientWidth - DATA.labelW));
  var maxY=Math.max(0, DATA.canvasH - (ft.clientHeight - DATA.headH));

  function apply(){
    maxX=Math.max(0, DATA.canvasW - (ft.clientWidth - DATA.labelW));
    maxY=Math.max(0, DATA.canvasH - (ft.clientHeight - DATA.headH));
    sl=Math.max(0, Math.min(maxX, sl));
    st=Math.max(0, Math.min(maxY, st));
    topInner.style.transform='translateX('+(-sl)+'px)';
    leftInner.style.transform='translateY('+(-st)+'px)';
    chartInner.style.transform='translate('+(-sl)+'px,'+(-st)+'px)';
  }

  function render(){
    topInner.style.width=DATA.canvasW+'px';
    leftInner.style.height=DATA.canvasH+'px';
    chartInner.style.width=DATA.canvasW+'px';
    chartInner.style.height=DATA.canvasH+'px';

    topInner.innerHTML = DATA.ticks.map(function(t){
      var lab = t.showTime ? ('<span class="d">'+esc(t.day)+'</span><span class="t">'+esc(t.time)+'</span>') : esc(t.label||t.day||'');
      return '<div class="tick" style="left:'+t.xLeft+'px;width:'+t.width+'px">'+lab+'</div>';
    }).join('');

    leftInner.innerHTML =
      DATA.majors.map(function(m){
        return '<div class="major" style="top:'+m.y+'px;height:'+m.h+'px;background:'+m.bg+';border-color:'+m.border+';color:'+m.border+'">'+esc(m.label)+'</div>';
      }).join('') +
      DATA.rows.map(function(r){
        return '<div class="row" style="top:'+r.y+'px;background:'+r.bg+'"><div class="sub" style="color:'+r.fg+'">'+esc(r.subLabel)+'</div><div class="cell">结果</div><div class="cell">挂起</div><div class="cell">继续</div><div class="cell">结束</div><div class="cell">作废</div></div>';
      }).join('');

    var grids = (DATA.colEdges||[]).map(function(x){
      return '<div class="grid-v" style="left:'+x+'px;height:'+DATA.canvasH+'px"></div>';
    }).join('');
    var lines = '<svg class="lines" width="'+DATA.canvasW+'" height="'+DATA.canvasH+'">' +
      (DATA.lines||[]).map(function(l){
        return '<path d="'+escAttr(l.d)+'" fill="none" stroke="'+escAttr(l.color)+'" stroke-width="'+(l.wide?2.4:1.6)+'" '+(l.dash?('stroke-dasharray="'+escAttr(l.dash)+'"'):'')+' />';
      }).join('') + '</svg>';
    var nodes = DATA.points.map(function(p,i){
      var bg = p.hollow ? '#fff' : p.color;
      return '<div class="node" data-i="'+i+'" style="left:'+p.x+'px;top:'+p.y+'px;border-color:'+escAttr(p.color)+';background:'+escAttr(bg)+';color:'+escAttr(p.color)+'">'+(p.badge?esc(p.badge):'')+'<span class="nm">'+esc(p.name||'')+'</span></div>';
    }).join('');
    chartInner.innerHTML = grids + lines + nodes;

    Array.prototype.forEach.call(chartInner.querySelectorAll('.node'), function(el){
      el.addEventListener('click', function(ev){
        ev.stopPropagation();
        var i = +el.getAttribute('data-i');
        showDetail(DATA.points[i], el);
      });
    });
    apply();
  }

  function showDetail(p, el){
    Array.prototype.forEach.call(chartInner.querySelectorAll('.node'), function(n){ n.classList.remove('is-on'); });
    if (el) el.classList.add('is-on');
    detailTitle.textContent = (p && p.name) ? p.name : '节点详情';
    var d = (p && p.detail) || {};
    detailKv.innerHTML = Object.keys(d).map(function(k){
      return '<div class="k">'+esc(k)+'</div><div class="v">'+esc(d[k])+'</div>';
    }).join('') || '<div class="v">无详情</div>';
    detail.classList.add('show');
  }

  function esc(s){ return String(s==null?'':s).replace(/[&<>"']/g, function(c){ return ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]); }); }
  function escAttr(s){ return esc(s).replace(/\\n/g,' '); }

  ft.addEventListener('wheel', function(e){
    e.preventDefault();
    if (Math.abs(e.deltaX) > Math.abs(e.deltaY) || e.shiftKey) sl += e.deltaX || e.deltaY;
    else st += e.deltaY;
    apply();
  }, { passive:false });

  ft.addEventListener('pointerdown', function(e){
    if (e.target.closest && e.target.closest('.node')) return;
    if (e.target.closest && e.target.closest('.detail')) return;
    dragging=true; ft.classList.add('is-drag');
    sx=e.clientX; sy=e.clientY; s0=sl; t0=st;
    ft.setPointerCapture(e.pointerId);
  });
  ft.addEventListener('pointermove', function(e){
    if(!dragging) return;
    sl = s0 - (e.clientX - sx);
    st = t0 - (e.clientY - sy);
    apply();
  });
  function endDrag(e){ dragging=false; ft.classList.remove('is-drag'); try{ ft.releasePointerCapture(e.pointerId); }catch(_){ } }
  ft.addEventListener('pointerup', endDrag);
  ft.addEventListener('pointercancel', endDrag);
  document.getElementById('detailClose').addEventListener('click', function(){ detail.classList.remove('show'); });
  window.addEventListener('resize', apply);
  render();
})();
</script>
</body>
</html>`
}

export function downloadInteractiveTimelineHtml(opts: {
  deviceCode: string
  deviceName: string
  domain: LifecycleTimelineDomain
  snapshot: TimelineExportSnapshot
  nodes: Record<string, unknown>[]
}) {
  const html = buildInteractiveTimelineHtml(opts)
  const blob = new Blob([html], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${lifecycleExportBasename(opts.deviceCode, opts.domain)}.html`
  a.click()
  URL.revokeObjectURL(url)
}
