/** AST-LC-TIMELINE-01：历程时间轴导出 Excel + PDF */

import { downloadExcelHtml, escapeHtml, formatExportDate } from '@/utils/excelHtmlExport'
import type { LifecycleTimelineDomain } from '@/utils/lifecycleTimelineDomain'
import { lifecycleDomainLabel } from '@/utils/lifecycleTimelineDomain'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'

function linkTypeText(n: Record<string, unknown>) {
  const raw = n.linkType || n.link_type
  if (raw == null || raw === '') return ''
  return resolveCodedLabel({ dictType: 'lifecycle_link_type', value: raw }) || String(raw)
}

function channelText(n: Record<string, unknown>) {
  const raw = n.channel || n.client
  if (raw == null || raw === '') return ''
  return resolveCodedLabel({ dictType: 'execution_channel', value: raw }) || String(raw)
}

function cell(v: unknown): string {
  if (v == null || v === '') return '—'
  return escapeHtml(String(v).replace('T', ' ').slice(0, 32))
}

function formatTime(v: unknown): string {
  if (v == null || v === '') return '—'
  return formatDisplayDateTime(v)
}

export function lifecycleExportBasename(deviceCode: string, domain: LifecycleTimelineDomain): string {
  const code = (deviceCode || 'device').replace(/[\\/:*?"<>|]/g, '_')
  return `历程_${code}_${formatExportDate()}_${domain === 'hospital' ? '院内' : '采购'}`
}

export function exportLifecycleExcel(opts: {
  deviceCode: string
  deviceName: string
  domain: LifecycleTimelineDomain
  nodes: Record<string, unknown>[]
}) {
  const title = lifecycleDomainLabel(opts.domain)
  const rows = opts.nodes
    .slice()
    .sort((a, b) => String(a.occurred_at || '').localeCompare(String(b.occurred_at || '')))
  const head = [
    '发生时间',
    '阶段',
    '结果',
    '摘要',
    '单号',
    '采购过程编号',
    '台份编号',
    '轮次',
    '关联方式',
    '途径',
    '操作人'
  ]
  const body = rows
    .map((n) => {
      const cols = [
        formatTime(n.occurred_at),
        n.stageLabel || n.stage || '',
        n.resultLabel || n.result || '',
        n.title || '',
        n.bizNo || '',
        n.chainNo || n.chain_no || '',
        n.slotNo || n.slot_no || '',
        n.attemptNo != null ? `第${n.attemptNo}次` : '',
        linkTypeText(n),
        channelText(n),
        n.operator_name || n.operatorName || n.updated_by_name || ''
      ]
      return `<tr>${cols.map((c) => `<td>${cell(c)}</td>`).join('')}</tr>`
    })
    .join('')
  const meta = `<p><b>${escapeHtml(title)}</b></p>
<p>设备编码：${escapeHtml(opts.deviceCode || '—')}　设备名称：${escapeHtml(opts.deviceName || '—')}　导出时间：${escapeHtml(formatTime(new Date().toISOString()))}　事件数：${rows.length}</p>`
  const table = `${meta}<table><thead><tr>${head.map((h) => `<th>${h}</th>`).join('')}</tr></thead><tbody>${body}</tbody></table>`
  downloadExcelHtml(table, lifecycleExportBasename(opts.deviceCode, opts.domain))
}

export async function exportLifecyclePdf(opts: {
  deviceCode: string
  deviceName: string
  domain: LifecycleTimelineDomain
  nodes: Record<string, unknown>[]
  captureEl: HTMLElement | null
}) {
  const { default: html2canvas } = await import('html2canvas')
  const { jsPDF } = await import('jspdf')
  const base = lifecycleExportBasename(opts.deviceCode, opts.domain)
  const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' })
  const pageW = pdf.internal.pageSize.getWidth()
  const pageH = pdf.internal.pageSize.getHeight()
  const margin = 8

  if (opts.captureEl) {
    const canvas = await html2canvas(opts.captureEl, {
      scale: 2,
      useCORS: true,
      backgroundColor: '#ffffff',
      logging: false
    })
    const img = canvas.toDataURL('image/jpeg', 0.92)
    const maxW = pageW - margin * 2
    const maxH = pageH - margin * 2 - 12
    const ratio = Math.min(maxW / canvas.width, maxH / canvas.height)
    const w = canvas.width * ratio
    const h = canvas.height * ratio
    pdf.setFontSize(11)
    pdf.text(
      `${lifecycleDomainLabel(opts.domain)}  ${opts.deviceCode || ''} ${opts.deviceName || ''}`.slice(0, 80),
      margin,
      6
    )
    pdf.addImage(img, 'JPEG', margin, 10, w, h)
  } else {
    pdf.setFontSize(12)
    pdf.text('（无时间轴可视区域可截取）', margin, 20)
  }

  // 第二页起：明细表（用临时 DOM + html2canvas，避免 jspdf 中文字体问题）
  const rows = opts.nodes
    .slice()
    .sort((a, b) => String(a.occurred_at || '').localeCompare(String(b.occurred_at || '')))
  const host = document.createElement('div')
  host.style.cssText =
    'position:fixed;left:-10000px;top:0;width:1100px;background:#fff;padding:16px;font:12px/1.4 sans-serif;color:#111'
  const head = ['发生时间', '阶段', '结果', '摘要', '单号', '采购过程编号', '台份编号', '轮次']
  const trs = rows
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
      return `<tr>${cols.map((c) => `<td style="border:1px solid #ccc;padding:4px 6px">${escapeHtml(c)}</td>`).join('')}</tr>`
    })
    .join('')
  host.innerHTML = `<div style="font-weight:600;margin-bottom:8px">${escapeHtml(lifecycleDomainLabel(opts.domain))} · 事件明细（${rows.length}）</div>
<div style="margin-bottom:8px">设备：${escapeHtml(opts.deviceCode || '—')} ${escapeHtml(opts.deviceName || '')}</div>
<table style="border-collapse:collapse;width:100%"><thead><tr>${head
    .map((h) => `<th style="border:1px solid #ccc;padding:4px 6px;background:#f3f4f6">${h}</th>`)
    .join('')}</tr></thead><tbody>${trs}</tbody></table>`
  document.body.appendChild(host)
  try {
    const tableCanvas = await html2canvas(host, { scale: 2, backgroundColor: '#ffffff', logging: false })
    const img = tableCanvas.toDataURL('image/jpeg', 0.92)
    const maxW = pageW - margin * 2
    const maxH = pageH - margin * 2
    let remainH = tableCanvas.height
    let srcY = 0
    const sliceH = Math.floor((maxH / maxW) * tableCanvas.width)
    while (remainH > 0) {
      pdf.addPage()
      const sh = Math.min(sliceH, remainH)
      const slice = document.createElement('canvas')
      slice.width = tableCanvas.width
      slice.height = sh
      const ctx = slice.getContext('2d')
      if (ctx) {
        ctx.fillStyle = '#ffffff'
        ctx.fillRect(0, 0, slice.width, slice.height)
        ctx.drawImage(tableCanvas, 0, srcY, tableCanvas.width, sh, 0, 0, tableCanvas.width, sh)
      }
      const sliceImg = slice.toDataURL('image/jpeg', 0.92)
      const w = maxW
      const h = (sh / tableCanvas.width) * maxW
      pdf.addImage(sliceImg, 'JPEG', margin, margin, w, h)
      srcY += sh
      remainH -= sh
    }
  } finally {
    document.body.removeChild(host)
  }

  pdf.save(`${base}.pdf`)
}
