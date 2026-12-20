<template>
  <Teleport to="body" :disabled="!chartFullscreen">
  <div ref="rootRef" class="ft" :class="{ 'is-fs': chartFullscreen }" v-loading="loading">
    <el-empty v-if="!loading && !layout.points.length" :description="emptyText" :image-size="64" />
    <template v-else>
      <div class="ft-legend">
        <span><i class="dot ok"></i>通过/完成</span>
        <span><i class="dot run"></i>进行中</span>
        <span><i class="dot fail"></i>失败</span>
        <span><i class="dot abort"></i>中断/强制结束</span>
        <span><i class="hollow suspend"></i>挂起/暂停</span>
        <span><i class="hollow resume"></i>恢复</span>
        <span><i class="hollow rollback"></i>回跳/重做</span>
        <span><i class="ln solid ok"></i>正常接续</span>
        <span><i class="ln dash fail"></i>失败</span>
        <span><i class="ln dash abort"></i>中断</span>
        <span><i class="ln dot suspend"></i>挂起</span>
        <span><i class="ln dash rollback"></i>回跳/重组</span>
        <span v-if="domain === 'hospital' || showPurchaseCrossDash"><i class="ln dot ref"></i>引用关联</span>
        <span v-else><i class="ln solid ok"></i>新链实线接续</span>
        <span><i class="ln dash instant"></i>瞬时回落</span>
        <span class="hint" title="继续表示该步正在推进，不是挂起、结束或作废">继续表示正在推进</span>
        <label class="ft-split-tog" :title="instantFallbackSplit ? '当前：撤回/打回与回草稿分列显示' : '当前：撤回/打回与回草稿同列上下（虚线竖向）'">
          <input type="checkbox" v-model="instantFallbackSplit" @change="persistInstantSplit" />
          瞬时回落分列
        </label>
        <label
          v-if="domain !== 'hospital'"
          class="ft-split-tog"
          title="关闭后隐藏没有事件的采购环节行"
        >
          <input type="checkbox" v-model="showEmptyPurchaseLanes" @change="persistPurchaseEmptyLanes" />
          显示空泳道
        </label>
        <label
          v-if="domain !== 'hospital'"
          class="ft-split-tog"
          title="默认关闭。打开后显示申请分叉、重组、再招、再验的跨段虚线"
        >
          <input type="checkbox" v-model="showPurchaseCrossDash" @change="persistPurchaseCrossDash" />
          显示跨段关联虚线
        </label>
        <button type="button" class="ft-fs-btn" :title="chartFullscreen ? '退出全屏（Esc）' : '全屏查看'" @click="toggleChartFullscreen">
          {{ chartFullscreen ? '退出全屏' : '全屏' }}
        </button>
        <template v-if="domain === 'hospital'">
          <el-radio-group v-model="hospitalViewMode" size="small" class="ft-hosp-mode" @change="persistHospitalView">
            <el-radio-button value="timeline">时间轴</el-radio-button>
            <el-radio-button value="diary">日记矩阵</el-radio-button>
          </el-radio-group>
          <label
            v-if="hospitalViewMode === 'timeline'"
            class="ft-split-tog"
            title="关闭后隐藏没有事件的运维、流转等行"
          >
            <input type="checkbox" v-model="showEmptyHospitalLanes" @change="persistHospitalEmptyLanes" />
            显示空泳道
          </label>
          <el-popover placement="bottom-start" :width="220" trigger="click">
            <template #reference>
              <el-button size="small" class="ft-event-pick">事件筛选</el-button>
            </template>
            <div class="ft-event-pick-body">
              <div class="ft-event-pick-title">显示事件</div>
              <el-checkbox-group v-model="enabledHospitalEvents" @change="persistHospitalEvents">
                <el-checkbox v-for="ev in HOSPITAL_EVENT_OPTIONS" :key="ev.key" :label="ev.key">
                  {{ ev.label }}
                </el-checkbox>
              </el-checkbox-group>
              <div class="ft-event-pick-actions">
                <el-button link type="primary" size="small" @click="enableAllHospitalEvents">全选</el-button>
                <el-button link size="small" @click="resetHospitalEventsDefault">默认</el-button>
              </div>
            </div>
          </el-popover>
        </template>
        <span class="hint">{{
          domain === 'hospital'
            ? '悬停摘要卡可点「查看更多」· 点击节点才弹完整详情 · 底栏拖滑块'
            : '单击节点只选中 · 点单号查看单据 · 悬停或单击连线看关系 · 底栏拖滑块'
        }}</span>
      </div>

      <!-- AST-LC-UX-CONCUR-01：院内日记矩阵（纵日 × 横类型） -->
      <div v-if="isHospitalDiary" class="ft-diary">
        <el-empty v-if="!diaryDays.length" description="暂无可按日展示的院内事件" :image-size="56" />
        <div v-else class="ft-diary-scroll">
          <table class="ft-diary-table">
            <thead>
              <tr>
                <th class="ft-diary-day">日期</th>
                <th v-for="col in diaryCols" :key="col.key" :style="{ color: col.fg }">{{ col.label }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="day in diaryDays" :key="day.day">
                <th class="ft-diary-day">{{ day.day }}</th>
                <td v-for="col in diaryCols" :key="day.day + col.key">
                  <button
                    v-for="ev in day.byKey[col.key] || []"
                    :key="String(ev.id || ev.nodeKey || ev.bizNo)"
                    type="button"
                    class="ft-diary-chip"
                    :style="{ borderColor: col.border, color: col.fg, background: col.bg }"
                    :title="String(ev.title || ev.bizNo || '')"
                    @click="onDiaryPick(ev)"
                  >
                    {{ diaryChipLabel(ev) }}
                  </button>
                  <span v-if="!(day.byKey[col.key] || []).length" class="ft-diary-blank">—</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- 四象限冻结；自绘横条挂图表视口底（非页面底）；空白处可拖拽 -->
      <div v-else class="ft-viewport" :class="{ 'is-hosp': domain === 'hospital' }">
        <div class="ft-main">
          <div class="ft-freeze-corner">
            <div class="ft-corner-major">{{ domain === 'hospital' ? '事件' : '大阶段' }}</div>
            <div class="ft-corner-sub">{{ domain === 'hospital' ? '阶段' : '细分域' }}</div>
            <div class="ft-corner-res">结果</div>
            <div class="ft-corner-suspend">挂起</div>
            <div class="ft-corner-cont" title="推进中，非断点">继续</div>
            <div v-if="domain !== 'hospital'" class="ft-corner-end">结束</div>
            <div v-if="domain !== 'hospital'" class="ft-corner-void">作废</div>
            <small>图表底横拖 · 已冻结</small>
          </div>

          <div class="ft-freeze-top" @wheel="onTopWheel">
            <div class="ft-freeze-top-inner" :style="topInnerStyle">
              <span
                v-for="(t, ti) in layout.ticks"
                :key="t.key"
                class="ft-tick"
                :class="{
                  'is-dt': t.showTime,
                  'is-aim': aim?.colIdx === ti,
                  'is-instant-from': t.instantTone === 'from',
                  'is-instant-to': t.instantTone === 'to'
                }"
                :style="{ left: t.xLeft + 'px', width: (t.width || layout.colW) + 'px' }"
                @mouseenter="aimAtCol(ti)"
              >
                <template v-if="t.showTime">
                  <span class="ft-tick-d">{{ t.day }}</span>
                  <span class="ft-tick-t">{{ t.time }}</span>
                </template>
                <template v-else>{{ t.label }}</template>
              </span>
            </div>
          </div>

          <div class="ft-freeze-left" @wheel="onLeftWheel">
            <div class="ft-freeze-left-inner" :style="leftInnerStyle">
              <div
                v-for="m in layout.majors"
                :key="'mj-' + m.key"
                class="ft-major-band"
                :style="{
                  top: m.y + 'px',
                  height: m.h + 'px',
                  background: m.bg,
                  borderColor: m.border,
                  color: m.border
                }"
              >
                <span class="ft-major-text">{{ m.label }}</span>
              </div>
              <div
                v-for="row in layout.rows"
                :key="row.key"
                class="ft-row"
                :class="{ 'is-aim': aim?.rowKey === row.key }"
                :style="{ height: (layout.rowH || rowH) + 'px' }"
              >
                <div class="ft-major-slot"></div>
                <div
                  class="ft-sub"
                  :class="{ 'is-aim': aim?.rowKey === row.key }"
                  :style="{ background: row.bg, color: row.fg }"
                >
                  {{ row.subLabel }}
                </div>
                <div
                  v-if="domain === 'hospital' && !hospitalRowSupportsResult(row.key)"
                  class="ft-out ft-out-res blank"
                  title="本阶段无结果语义"
                />
                <div
                  v-else-if="row.pair"
                  class="ft-out ft-out-res ft-out-res-pair"
                  title="阶段结果（左异常 / 右正向结局）"
                >
                  <span
                    class="ft-pair-cell fail"
                    :class="{ on: pairSideLit(row.key, true), dim: !pairSideLit(row.key, true) }"
                    :title="row.pair.failLabel"
                  >{{ row.pair.failLabel }}</span>
                  <span
                    class="ft-pair-cell ok"
                    :class="{ on: pairSideLit(row.key, false), dim: !pairSideLit(row.key, false) }"
                    :title="row.pair.okLabel"
                  >{{ row.pair.okLabel }}</span>
                </div>
                <div
                  v-else-if="isProgressOnlyRow(row.key)"
                  class="ft-out ft-out-res ft-out-res-empty"
                  title="会签前/中无二元结果，推进看「继续」列"
                >
                  —
                </div>
                <div v-else class="ft-out ft-out-res" :title="resultChipTitle(row.key)">
                  <span
                    class="ft-out-chip pass"
                    :class="{ on: rowOutcomeLit(row.key, 'pass') }"
                  >{{ resultChipLabel(row.key) }}</span>
                </div>
                <div
                  class="ft-out ft-out-suspend"
                  :class="{
                    on: rowOutcomeLit(row.key, 'suspend'),
                    blank: !canSuspendOnRow(row.key)
                  }"
                  :title="!canSuspendOnRow(row.key) ? '本阶段无挂起语义' : '挂起（可恢复）'"
                >
                  <template v-if="canSuspendOnRow(row.key)">挂起</template>
                </div>
                <div
                  class="ft-out ft-out-cont"
                  :class="{
                    on: rowOutcomeLit(row.key, 'continue'),
                    blank: !canContinueOnRow(row.key)
                  }"
                  :title="!canContinueOnRow(row.key) ? '本阶段无继续语义' : '继续（推进，非断点）'"
                >
                  <template v-if="canContinueOnRow(row.key)">继续</template>
                </div>
                <div
                  v-if="domain !== 'hospital'"
                  class="ft-out ft-out-end"
                  :class="{
                    on: rowOutcomeLit(row.key, 'ended'),
                    blank: !canEndOnRow(row.key)
                  }"
                  :title="!canEndOnRow(row.key) ? '本阶段无结束语义' : '结束（上级命令/不可抗力）'"
                >
                  <template v-if="canEndOnRow(row.key)">结束</template>
                </div>
                <div
                  v-if="domain !== 'hospital'"
                  class="ft-out ft-out-void"
                  :class="{
                    on: rowOutcomeLit(row.key, 'voided'),
                    blank: !canVoidOnRow(row.key)
                  }"
                  :title="!canVoidOnRow(row.key) ? '本阶段无作废语义' : '作废（录入异常/人为）'"
                >
                  <template v-if="canVoidOnRow(row.key)">作废</template>
                </div>
              </div>
            </div>
          </div>

          <div
            class="ft-scroll-viewport"
            :class="{ dragging: panning }"
            ref="viewportRef"
            @scroll="onScroll"
            @wheel="onContentWheel"
            @pointerdown="onPanStart"
            @mousemove="onCanvasMove"
            @mouseleave="onCanvasLeave"
          >
            <div class="ft-scroll" :style="scrollStyle">
              <svg
                class="ft-svg"
                :width="layout.canvasW"
                :height="layout.canvasH"
                :viewBox="'0 0 ' + layout.canvasW + ' ' + layout.canvasH"
              >
                <defs>
                  <marker
                    v-for="c in markerColors"
                    :key="'arr-' + c.id"
                    :id="'ft-arr-' + c.id"
                    viewBox="0 0 10 10"
                    refX="9"
                    refY="5"
                    markerWidth="7"
                    markerHeight="7"
                    markerUnits="userSpaceOnUse"
                    orient="auto"
                  >
                    <path d="M0,1 L9,5 L0,9 Z" :fill="c.color" />
                  </marker>
                </defs>
                <rect
                  v-for="(row, i) in layout.rows"
                  :key="'bg-' + row.key"
                  :x="0"
                  :y="row.y"
                  :width="layout.canvasW"
                  :height="layout.rowH || rowH"
                  :fill="i % 2 === 0 ? '#fff' : '#f8fafc'"
                />
                <line
                  v-for="(row, i) in layout.rows"
                  :key="'hl-' + i"
                  :x1="0"
                  :y1="row.y + (layout.rowH || rowH)"
                  :x2="layout.canvasW"
                  :y2="row.y + (layout.rowH || rowH)"
                  stroke="#e2e8f0"
                  stroke-width="1"
                />
                <!-- 列分隔线画在日期两侧（列边），不穿过日期中心 -->
                <line
                  v-for="(x, i) in layout.colEdges"
                  :key="'vg-' + i"
                  :x1="x"
                  :y1="0"
                  :x2="x"
                  :y2="layout.canvasH"
                  stroke="#e2e8f0"
                  stroke-width="1"
                />
                <!-- AST-LC-UX-GRAN-01：院内维修/借调持续条 -->
                <rect
                  v-for="(sp, i) in layout.spans"
                  :key="'sp-' + i"
                  :x="sp.x"
                  :y="sp.y"
                  :width="sp.w"
                  :height="sp.h"
                  :rx="sp.rx"
                  :fill="sp.fill"
                  :fill-opacity="sp.opacity"
                  :stroke="sp.stroke"
                  stroke-width="1"
                />
                  <path
                    v-for="(ln, i) in layout.lines"
                    :key="'ln-hit-' + i"
                    class="ft-line-hit"
                    :d="ln.d"
                    fill="none"
                    stroke="transparent"
                    stroke-width="14"
                    @mouseenter="onLineEnter(ln, $event)"
                    @mouseleave="onLineLeave"
                    @click.stop="onLinePick(ln)"
                  />
                  <path
                  v-for="(ln, i) in layout.lines"
                  :key="'ln-' + i"
                  :d="ln.d"
                  :stroke="ln.color"
                  :stroke-dasharray="ln.dash || undefined"
                  :stroke-width="ln.id === selectedEdgeId ? (ln.rollback ? 3.2 : 2.8) : ln.rollback ? 2.4 : ln.wide ? 2 : 1.6"
                  fill="none"
                  :marker-end="'url(#ft-arr-' + ln.marker + ')'"
                  :opacity="lineOpacity(ln)"
                  pointer-events="none"
                />
                <g
                  v-for="p in layout.points"
                  :key="p.id"
                  class="ft-node"
                  :class="{
                    hl: p.id === highlightId || p.id === selectedId || edgeEndpoint(p.id) || aim?.colIdx === p._colIdx,
                    dim: nodeDimmed(p)
                  }"
                  @click="onPick(p)"
                  @mouseenter="onNodeEnter(p, p._colIdx)"
                >
                  <circle :cx="p.x" :cy="p.y" r="13" :fill="p.color" fill-opacity="0.18" />
                  <circle
                    :cx="p.x"
                    :cy="p.y"
                    :r="p.id === highlightId || p.id === selectedId || edgeEndpoint(p.id) ? 9 : 8"
                    :fill="p.hollow ? '#fff' : p.color"
                    :stroke="p.hollow ? p.color : '#fff'"
                    :stroke-width="p.hollow ? 2.2 : 2"
                  />
                  <template v-if="p.icon === 'pause'">
                    <rect :x="p.x - 3.5" :y="p.y - 3.5" width="2" height="7" :fill="p.color" />
                    <rect :x="p.x + 1.5" :y="p.y - 3.5" width="2" height="7" :fill="p.color" />
                  </template>
                  <polygon
                    v-else-if="p.icon === 'play'"
                    :points="playPoints(p)"
                    :fill="p.color"
                  />
                  <text
                    v-else-if="p.icon === 'rollback'"
                    :x="p.x"
                    :y="p.y + 4"
                    text-anchor="middle"
                    font-size="12"
                    font-weight="700"
                    :fill="p.color"
                  >↺</text>
                  <g v-else-if="p.icon === 'fail'" stroke="#ffffff" stroke-width="1.8" stroke-linecap="round">
                    <line :x1="p.x - 3.2" :y1="p.y - 3.2" :x2="p.x + 3.2" :y2="p.y + 3.2" />
                    <line :x1="p.x + 3.2" :y1="p.y - 3.2" :x2="p.x - 3.2" :y2="p.y + 3.2" />
                  </g>
                  <rect
                    v-else-if="p.icon === 'abort'"
                    :x="p.x - 3.2"
                    :y="p.y - 3.2"
                    width="6.4"
                    height="6.4"
                    rx="0.8"
                    fill="#ffffff"
                  />
                  <text :x="p.x" :y="p.y - 14" text-anchor="middle" class="ft-name" fill="#1a1d23">
                    {{ p.name }}
                  </text>
                  <text
                    v-if="p.badge"
                    :x="p.x"
                    :y="p.y + 22"
                    text-anchor="middle"
                    class="ft-date"
                    :fill="p.color"
                  >{{ p.badge }}</text>
                </g>
                <!-- 列悬停瞄准镜：竖=时点列，横=所处域（画在节点之上） -->
                <g v-if="aim" class="ft-aim" pointer-events="none">
                  <rect
                    :x="aim.xLeft"
                    y="0"
                    :width="aim.colW || layout.colW"
                    :height="layout.canvasH"
                    fill="rgba(47,111,237,0.06)"
                  />
                  <line
                    :x1="aim.x"
                    y1="0"
                    :x2="aim.x"
                    :y2="layout.canvasH"
                    stroke="#2f6fed"
                    stroke-width="1.5"
                    stroke-dasharray="4 3"
                    opacity="0.85"
                  />
                  <line
                    x1="0"
                    :y1="aim.y"
                    :x2="layout.canvasW"
                    :y2="aim.y"
                    stroke="#2f6fed"
                    stroke-width="1.5"
                    stroke-dasharray="4 3"
                    opacity="0.85"
                  />
                  <circle :cx="aim.x" :cy="aim.y" r="16" fill="none" stroke="#2f6fed" stroke-width="2" opacity="0.9" />
                  <circle :cx="aim.x" :cy="aim.y" r="3" fill="#2f6fed" />
                </g>
              </svg>
              <div
                v-if="edgeAim"
                class="ft-edge-card"
                :style="{ left: edgeAim.x + 'px', top: edgeAim.y + 'px' }"
                @pointerdown.stop
              >
                <div class="ft-edge-card__title">{{ edgeAim.label }}</div>
                <div>起点 {{ edgeAim.fromTitle }}</div>
                <div>终点 {{ edgeAim.toTitle }}</div>
                <div v-if="edgeAim.chain">历程链 {{ edgeAim.chain }}</div>
              </div>
              <!-- 悬停摘要卡：闭合漫画气泡尾挂在卡上；侧向错开准星 -->
              <div
                v-if="aim"
                ref="aimCardRef"
                class="ft-aim-card"
                :class="{ 'is-expanded': aimExpanded }"
                :style="{
                  left: aim.cardX + 'px',
                  top: aim.cardY + 'px',
                  width: (aim.cardW || 268) + 'px',
                  minHeight: aim.bodyH + 'px'
                }"
                @pointerdown.stop
                @pointermove.stop
                @mousemove.stop
                @pointerenter="onAimCardEnter"
                @pointerleave="onAimCardLeave"
              >
                <!-- 一体对白气泡：圆角窗+角上粗三角尾同一路径（对齐截图） -->
                <svg
                  class="ft-aim-card__bubble"
                  :width="aim.bubbleW"
                  :height="aim.bubbleH"
                  :style="{ left: -aim.bubblePad + 'px', top: -aim.bubblePad + 'px' }"
                  aria-hidden="true"
                >
                  <path
                    :d="aim.bubbleD"
                    fill="rgba(15, 23, 42, 0.96)"
                    stroke="rgba(148, 163, 184, 0.65)"
                    stroke-width="1.25"
                    stroke-linejoin="round"
                  />
                </svg>
                <div class="ft-aim-card__time">{{ aim.time }}</div>
                <div class="ft-aim-card__stage">
                  <span class="ft-aim-card__major">{{ aim.major }}</span>
                  <span class="ft-aim-card__sep">/</span>
                  <span class="ft-aim-card__sub" :style="{ color: aim.subFg }">{{ aim.sub }}</span>
                </div>
                <div class="ft-aim-card__title">{{ aim.title }}</div>
                <div class="ft-aim-card__grid">
                  <span class="k">结果</span>
                  <span class="v" :style="{ color: aim.resultFg }">{{ aim.result }}</span>
                  <span v-if="aim.bizNo" class="k">单号</span>
                  <button
                    v-if="aim.bizNo && inspectMode"
                    type="button"
                    class="v mono ft-aim-link"
                    @click.stop="openAimDoc"
                  >{{ aim.bizNo }}</button>
                  <span v-else-if="aim.bizNo" class="v mono">{{ aim.bizNo }}</span>
                  <span v-if="aim.attempt" class="k">轮次</span><span v-if="aim.attempt" class="v">{{ aim.attempt }}</span>
                  <span v-if="aim.chain" class="k">采购过程</span>
                  <button
                    v-if="aim.chain && inspectMode"
                    type="button"
                    class="v mono ft-aim-link"
                    @click.stop="focusAimChain"
                  >{{ aim.chain }}</button>
                  <span v-else-if="aim.chain" class="v mono">{{ aim.chain }}</span>
                  <span v-if="aim.slotNo" class="k">台份编号</span>
                  <button
                    v-if="aim.slotNo && inspectMode"
                    type="button"
                    class="v mono ft-aim-link"
                    @click.stop="locateAimSlot"
                  >{{ aim.slotNo }}</button>
                  <span v-else-if="aim.slotNo" class="v mono">{{ aim.slotNo }}</span>
                  <span v-if="aim.serial" class="k">序列号</span><span v-if="aim.serial" class="v mono">{{ aim.serial }}</span>
                </div>
                <div v-if="aimExpanded" class="ft-aim-card__grid ft-aim-card__extra">
                  <span v-if="aim.channel" class="k">途径</span><span v-if="aim.channel" class="v">{{ aim.channel }}</span>
                  <span v-if="aim.operator" class="k">操作人</span><span v-if="aim.operator" class="v">{{ aim.operator }}</span>
                  <span v-if="aim.eventType" class="k">事件</span><span v-if="aim.eventType" class="v">{{ aim.eventType }}</span>
                  <span v-if="aim.refTable" class="k">单据表</span><span v-if="aim.refTable" class="v mono">{{ aim.refTable }}</span>
                </div>
                <div class="ft-aim-card__actions">
                  <button type="button" class="ft-aim-card__more" @click.stop="toggleAimMore">
                    {{ aimExpanded ? '收起' : '查看更多' }}
                  </button>
                  <button
                    v-if="inspectMode"
                    type="button"
                    class="ft-aim-card__more"
                    @click.stop="openAimDoc"
                  >查看单据</button>
                  <span class="ft-aim-card__hint">{{ inspectMode ? '点击节点只选中' : '点击节点 → 完整详情弹窗' }}</span>
                </div>
              </div>
            </div>
          </div>

          <!-- 点击后更大浮动详情 -->
          <div v-if="detailOpen && selected" class="ft-pop" @pointerdown.stop>
            <div class="ft-pop__head">
              <div class="ft-pop__title">{{ selected.title || selected.stageLabel || '节点详情' }}</div>
              <button type="button" class="ft-pop__close" aria-label="关闭" @click="closeDetail">×</button>
            </div>
            <div class="ft-pop__body">
              <div v-for="row in detailRows" :key="row.k" class="ft-pop__row">
                <span class="k">{{ row.k }}</span>
                <span class="v" :class="{ mono: row.mono }">{{ row.v }}</span>
              </div>
            </div>
            <div class="ft-pop__foot">已同步选中；有单据时将尝试下钻打开</div>
          </div>
        </div>

        <!-- 图表视口底常显横条（箭头所指位置；非页面/弹窗底） -->
        <div class="ft-hbar-row">
          <div class="ft-hbar-corner">左右拖</div>
          <div
            class="ft-hbar-track"
            ref="hbarTrackRef"
            role="scrollbar"
            aria-orientation="horizontal"
            :aria-valuenow="Math.round(scrollLeft)"
            @pointerdown="onTrackPointerDown"
          >
            <div
              class="ft-hbar-thumb"
              :style="thumbStyle"
              @pointerdown.stop="onThumbPointerDown"
            ></div>
          </div>
        </div>
      </div>
      <div v-if="inspectMode" class="ft-dock">
        <div class="ft-dock__block">
          <div class="ft-dock__head">本设备采购单据</div>
          <div class="ft-dock__types">
            <button
              v-for="tp in docTypes"
              :key="tp.key"
              type="button"
              class="ft-dock__type"
              :class="{ 'is-on': docTypeKey === tp.key }"
              @click="docTypeKey = tp.key"
            >{{ tp.label }} {{ tp.count }}</button>
          </div>
          <div v-if="!visibleDocs.length" class="ft-dock__empty">本类型暂无单据</div>
          <button
            v-for="doc in visibleDocs"
            :key="doc.key"
            type="button"
            class="ft-dock__doc"
            :class="{ 'is-on': selectedDocKey === doc.key }"
            @click="locateDoc(doc)"
          >
            <span class="mono">{{ doc.caption }}</span>
            <span class="muted">{{ doc.typeLabel }} · {{ doc.latestStage }}</span>
          </button>
          <div v-if="selectedDoc && selectedDoc.nodes.length > 1" class="ft-dock__nodes">
            <span class="muted">同单节点</span>
            <button
              v-for="n in selectedDoc.nodes"
              :key="String(n.nodeKey || n.id)"
              type="button"
              class="ft-dock__chip"
              @click="locateNode(n)"
            >{{ nodeChip(n) }}</button>
          </div>
          <button
            v-if="selectedDoc"
            type="button"
            class="ft-dock__open"
            @click="openDocRow(selectedDoc.latest)"
          >查看单据</button>
        </div>
        <div class="ft-dock__block">
          <div class="ft-dock__head">当前选中</div>
          <div v-if="selectedEdge" class="ft-dock__edge">
            <div>{{ selectedEdge.label }}</div>
            <div>起点 {{ selectedEdge.fromTitle }}</div>
            <div>终点 {{ selectedEdge.toTitle }}</div>
            <div v-if="selectedEdge.chainNo">历程链 {{ selectedEdge.chainNo }}</div>
          </div>
          <div v-else-if="selected" class="ft-dock__edge">
            <div>{{ selected.title || selected.stageLabel || '节点' }}</div>
            <div v-if="selected.bizNo" class="mono">{{ selected.bizNo }}</div>
            <div class="muted">{{ selected.stageLabel || '' }} · {{ selected.chainNo || selected.chain_no || '' }}</div>
            <button type="button" class="ft-dock__open" @click="openDocRow(selected)">查看单据</button>
            <div v-for="(item, idx) in selectedItems" :key="idx" class="ft-dock__item">
              {{ itemCaption(item) }}
              <span class="muted">{{ slotCaption(item) }}</span>
              <button
                v-if="firstSlotNo(item)"
                type="button"
                class="ft-dock__chip"
                @click="emit('locate-slot', firstSlotNo(item), firstSlotChain(item))"
              >定位台份</button>
            </div>
          </div>
          <div v-else class="ft-dock__empty">请选择节点、连线或单据</div>
        </div>
      </div>
    </template>
  </div>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'
import { purchaseOverlayStroke } from '@/utils/purchaseTimelineOverlay'
import {
  fanThenParallel,
  corridorLongSpanRoutes,
  detourLaterCrossings,
  polylinePath,
  separateParallelTracks,
  type PurchasePolyRoute
} from '@/utils/purchaseTimelineRoute'

export type FreezeEvent = Record<string, unknown>

type SubDef = {
  key: string
  major: string
  majorLabel: string
  label: string
  bg: string
  fg: string
  border: string
  /** 同层左右格：左=异常旁路，右=正常推进（非上下分行） */
  pair?: { okLabel: string; failLabel: string }
}

type CatKey = 'ok' | 'fail' | 'abort' | 'suspend' | 'resume' | 'rollback' | 'default'

/** 展示层状态：先细分图示/连线；不强制改后端 result 字典（由 resolveCat 映射） */
const CAT_CONFIG: Record<
  CatKey,
  {
    color: string
    label: string
    hollow: boolean
    icon: string | null
    /** null=实线；否则为 stroke-dasharray */
    lineDash: string | null
    lineWide?: boolean
  }
> = {
  ok: { color: '#1a7f4b', label: '通过/完成', hollow: false, icon: null, lineDash: null },
  default: { color: '#2f6fed', label: '进行中', hollow: false, icon: null, lineDash: null },
  fail: { color: '#c0392b', label: '失败', hollow: false, icon: 'fail', lineDash: '6 3' },
  abort: { color: '#7f1d1d', label: '中断/强制结束', hollow: false, icon: 'abort', lineDash: '2.5 2', lineWide: true },
  suspend: { color: '#b86e00', label: '挂起/暂停', hollow: true, icon: 'pause', lineDash: '1.5 3.5' },
  resume: { color: '#0f766e', label: '恢复', hollow: true, icon: 'play', lineDash: null },
  rollback: { color: '#6b5b95', label: '回跳/重做', hollow: true, icon: 'rollback', lineDash: '8 3 2 3', lineWide: true }
}

const markerColors = Object.entries(CAT_CONFIG).map(([id, c]) => ({ id, color: c.color }))

export type FreezeEdge = {
  fromKey?: string
  toKey?: string
  edgeType?: string
  label?: string
}

const props = withDefaults(
  defineProps<{
    events?: FreezeEvent[] | null
    /** 引用关联边：ref_apply / restart_*（申请引用与前序节点重开） */
    edges?: FreezeEdge[] | null
    loading?: boolean
    emptyText?: string
    highlightId?: string
    /** AST-LC-TIMELINE-02：采购轴 / 院内轴 */
    domain?: 'purchase' | 'hospital'
    /** AST-LC-UX-HOSP-FLOW-01：院内流转链 flow:{deviceId} */
    deviceId?: string
    /** AST-LC-PUR-OBLIQUE-01 / SPREAD-01：flat 平面时间轴；oblique 斜视错位 */
    layoutMode?: 'flat' | 'oblique'
  }>(),
  {
    events: () => [],
    edges: () => [],
    loading: false,
    emptyText: '暂无采购历程时间点',
    highlightId: '',
    domain: 'purchase',
    deviceId: '',
    layoutMode: 'flat'
  }
)

const emit = defineEmits<{
  (e: 'select', row: FreezeEvent): void
  (e: 'open-doc', row: FreezeEvent): void
  (e: 'locate-slot', slotNo: string, chainNo: string): void
  (e: 'locate-node', nodeKey: string): void
}>()

const inspectMode = computed(() => props.domain !== 'hospital')

const rootRef = ref<HTMLElement | null>(null)
const viewportRef = ref<HTMLElement | null>(null)
const hbarTrackRef = ref<HTMLElement | null>(null)
const scrollLeft = ref(0)
const scrollTop = ref(0)
const trackW = ref(0)
const panning = ref(false)
let panMoved = false
let suppressClick = false

/** 瞬时回落分列：开=撤回/打回与草稿各占一列；关=同列上下（默认） */
const INSTANT_SPLIT_KEY = 'meis.ft.instantFallbackSplit'
const instantFallbackSplit = ref(
  typeof localStorage !== 'undefined' && localStorage.getItem(INSTANT_SPLIT_KEY) === '1'
)

/** AST-LC-UX-HOSP-VIEW-01：院内事件选择器（须早于 localStorage 读取） */
const HOSPITAL_EVENT_OPTIONS = [
  { key: 'flow', label: '流转' },
  { key: 'repair', label: '维修' },
  { key: 'ops', label: '运维' },
  { key: 'deploy', label: '调配' },
  { key: 'qc', label: '质控' },
  { key: 'dispose', label: '处置' },
  { key: 'warranty', label: '质保' }
] as const
const HOSPITAL_EVENT_KEYS = HOSPITAL_EVENT_OPTIONS.map((e) => e.key)

/** AST-LC-UX-CONCUR-01：院内 时间轴 | 日记矩阵；默认折叠空泳道 */
const HOSP_VIEW_KEY = 'meis.ft.hospitalViewMode'
const HOSP_EMPTY_KEY = 'meis.ft.showEmptyHospitalLanes'
const PUR_EMPTY_KEY = 'meis.ft.showEmptyPurchaseLanes'
const PUR_CROSS_DASH_KEY = 'meis.ft.showPurchaseCrossDash'
const HOSP_EVENTS_KEY = 'meis.ft.hospitalEvents'
function loadHospitalEvents(): string[] {
  if (typeof localStorage === 'undefined') return [...HOSPITAL_EVENT_KEYS]
  try {
    const raw = localStorage.getItem(HOSP_EVENTS_KEY)
    if (!raw) return [...HOSPITAL_EVENT_KEYS]
    const parsed = JSON.parse(raw)
    if (!Array.isArray(parsed) || !parsed.length) return [...HOSPITAL_EVENT_KEYS]
    const ok = parsed.filter((k: string) => (HOSPITAL_EVENT_KEYS as string[]).includes(k))
    return ok.length ? ok : [...HOSPITAL_EVENT_KEYS]
  } catch {
    return [...HOSPITAL_EVENT_KEYS]
  }
}
const enabledHospitalEvents = ref<string[]>(loadHospitalEvents())
function persistHospitalEvents() {
  if (typeof localStorage === 'undefined') return
  localStorage.setItem(HOSP_EVENTS_KEY, JSON.stringify(enabledHospitalEvents.value))
}
function enableAllHospitalEvents() {
  enabledHospitalEvents.value = [...HOSPITAL_EVENT_KEYS]
  persistHospitalEvents()
}
function resetHospitalEventsDefault() {
  enableAllHospitalEvents()
}
/** AST-LC-UX-HOSP-VIEW-01：仅维修行有挂起/继续语义 */
function hospitalRowSupportsBreakpoint(rowKey: string) {
  return String(rowKey || '').startsWith('rep_')
}
/** AST-LC-UX-HOSP-RES-01：院内结果列仅这些行有语义 */
const HOSPITAL_RESULT_ROW_KEYS = new Set([
  'use_maintain',
  'use_inspect',
  'use_pm',
  'use_metrology',
  'rep_verified',
  'use_scrap'
])
function hospitalRowSupportsResult(rowKey: string) {
  return HOSPITAL_RESULT_ROW_KEYS.has(String(rowKey || ''))
}
const hospitalViewMode = ref<'timeline' | 'diary'>(
  typeof localStorage !== 'undefined' && localStorage.getItem(HOSP_VIEW_KEY) === 'diary'
    ? 'diary'
    : 'timeline'
)
const showEmptyHospitalLanes = ref(
  typeof localStorage !== 'undefined' && localStorage.getItem(HOSP_EMPTY_KEY) === '1'
)
const showEmptyPurchaseLanes = ref(
  typeof localStorage !== 'undefined' && localStorage.getItem(PUR_EMPTY_KEY) === '1'
)
/** AST-LC-PUR-OVERLAY-01：采购轴跨段虚线，默认关闭 */
const showPurchaseCrossDash = ref(
  typeof localStorage !== 'undefined' && localStorage.getItem(PUR_CROSS_DASH_KEY) === '1'
)
const chartFullscreen = ref(false)
const isHospitalDiary = computed(
  () => props.domain === 'hospital' && hospitalViewMode.value === 'diary'
)
function persistHospitalView() {
  try {
    localStorage.setItem(HOSP_VIEW_KEY, hospitalViewMode.value)
  } catch {
    /* ignore */
  }
}
function persistHospitalEmptyLanes() {
  try {
    localStorage.setItem(HOSP_EMPTY_KEY, showEmptyHospitalLanes.value ? '1' : '0')
  } catch {
    /* ignore */
  }
}
function persistPurchaseEmptyLanes() {
  try {
    localStorage.setItem(PUR_EMPTY_KEY, showEmptyPurchaseLanes.value ? '1' : '0')
  } catch {
    /* ignore */
  }
}
function persistPurchaseCrossDash() {
  try {
    localStorage.setItem(PUR_CROSS_DASH_KEY, showPurchaseCrossDash.value ? '1' : '0')
  } catch {
    /* ignore */
  }
}
function isBrowserFullscreen() {
  return typeof document !== 'undefined' && document.fullscreenElement === rootRef.value
}
async function toggleChartFullscreen() {
  const leaving = isBrowserFullscreen() || chartFullscreen.value
  if (leaving) {
    if (document.fullscreenElement) {
      try {
        await document.exitFullscreen()
      } catch {
        /* 浏览器拒绝退出时仍走 CSS 还原 */
      }
    }
    chartFullscreen.value = false
  } else {
    chartFullscreen.value = true
    await nextTick()
    const el = rootRef.value
    if (el?.requestFullscreen) {
      try {
        await el.requestFullscreen()
      } catch {
        /* 嵌入页/权限不足时保留 Teleport + CSS 铺满视口 */
      }
    }
  }
  nextTick(bindTrackRo)
}
function onFullscreenChange() {
  if (document.fullscreenElement === rootRef.value) {
    chartFullscreen.value = true
  } else if (!document.fullscreenElement && chartFullscreen.value) {
    chartFullscreen.value = false
  }
  nextTick(bindTrackRo)
}
function onChartFsKey(ev: KeyboardEvent) {
  if (ev.key === 'Escape' && chartFullscreen.value) {
    ev.preventDefault()
    ev.stopPropagation()
    ev.stopImmediatePropagation()
    if (document.fullscreenElement) void document.exitFullscreen()
    chartFullscreen.value = false
    nextTick(bindTrackRo)
  }
}
function persistInstantSplit() {
  try {
    localStorage.setItem(INSTANT_SPLIT_KEY, instantFallbackSplit.value ? '1' : '0')
  } catch {
    /* ignore */
  }
}

type AimState = {
  nodeId: string
  colIdx: number
  rowKey: string
  x: number
  y: number
  xLeft: number
  colW: number
  time: string
  major: string
  sub: string
  /** 与左侧细分域字色统一 */
  subFg: string
  title: string
  result: string
  resultFg: string
  bizNo: string
  chain: string
  slotNo: string
  serial: string
  attempt: string
  channel: string
  operator: string
  eventType: string
  refTable: string
  cardX: number
  cardY: number
  cardW: number
  /** 卡片内容区高度（须盖住「查看更多」等底部操作） */
  bodyH: number
  /** 一体对白气泡 path（圆角窗 + 角上粗三角尾） */
  bubblePad: number
  bubbleW: number
  bubbleH: number
  bubbleD: string
}

const aim = ref<AimState | null>(null)
const aimCardRef = ref<HTMLElement | null>(null)
const aimExpanded = ref(false)
const aimCardHover = ref(false)
const detailOpen = ref(false)
const AIM_CARD_W = 268
/** 含底部「查看更多」行，须被黑色气泡完全覆盖 */
const AIM_CARD_H = 208
const AIM_CARD_H_EXP = 292
/** 与节点纵向拉开，气泡尾不与准星竖线重合 */
const AIM_GAP = 40
/** 横向侧移，强制斜指（避免气泡尾贴准星虚线） */
const AIM_SIDE = 56
/** 一体气泡角上粗三角尾长度（截图式短粗喙） */
const AIM_BEAK_LEN = 36
/** 喙在角两侧的根宽 */
const AIM_BEAK_BASE = 22
/** 圆角 */
const AIM_BUBBLE_R = 8
/** SVG 外扩容纳喙 */
const AIM_BUBBLE_PAD = 48
/** 节点相对表头/底边的最小可视边距（不够则自动滚） */
const AIM_VIEW_EDGE = 100
type BubbleCorner = 'tl' | 'tr' | 'bl' | 'br'

function playPoints(p: { x: number; y: number }) {
  return `${p.x - 3},${p.y - 4} ${p.x + 4},${p.y} ${p.x - 3},${p.y + 4}`
}

function strField(r: FreezeEvent, ...keys: string[]) {
  for (const k of keys) {
    const v = r[k]
    if (v != null && String(v).trim() !== '') return String(v)
  }
  return ''
}

function channelText(v: unknown) {
  const raw = v == null ? '' : String(v).trim()
  if (!raw) return ''
  return resolveCodedLabel({ dictType: 'execution_channel', value: raw }) || raw
}

/** 取距节点最近的角（用于一体气泡喙） */
function nearestBubbleCorner(
  nx: number,
  ny: number,
  cardX: number,
  cardY: number,
  cardW: number,
  cardH: number
): { corner: BubbleCorner; x: number; y: number } {
  const list: { corner: BubbleCorner; x: number; y: number }[] = [
    { corner: 'tl', x: cardX, y: cardY },
    { corner: 'tr', x: cardX + cardW, y: cardY },
    { corner: 'bl', x: cardX, y: cardY + cardH },
    { corner: 'br', x: cardX + cardW, y: cardY + cardH }
  ]
  let best = list[0]
  let bestD = Infinity
  for (const c of list) {
    const d = (c.x - nx) * (c.x - nx) + (c.y - ny) * (c.y - ny)
    if (d < bestD) {
      bestD = d
      best = c
    }
  }
  return best
}

/**
 * 截图式一体对白：圆角矩形 + 指定角伸出粗三角喙，单 path 闭合描边。
 * ox/oy 为矩形在 SVG 中的原点；tip 为喙尖（可在矩形外）。
 */
function unifiedBubblePath(
  ox: number,
  oy: number,
  w: number,
  h: number,
  r: number,
  corner: BubbleCorner,
  tipX: number,
  tipY: number,
  base: number
) {
  const rr = Math.min(r, w / 4, h / 4)
  const b = Math.min(base, w * 0.35, h * 0.35)
  // 逆时针：顶边 → 右边 → 底边 → 左边；在对应角插入喙
  if (corner === 'bl') {
    // 左下角喙（截图形态）
    return (
      `M${ox + rr},${oy}` +
      ` L${ox + w - rr},${oy}` +
      ` Q${ox + w},${oy} ${ox + w},${oy + rr}` +
      ` L${ox + w},${oy + h - rr}` +
      ` Q${ox + w},${oy + h} ${ox + w - rr},${oy + h}` +
      ` L${ox + b},${oy + h}` +
      ` L${tipX},${tipY}` +
      ` L${ox},${oy + h - b}` +
      ` L${ox},${oy + rr}` +
      ` Q${ox},${oy} ${ox + rr},${oy} Z`
    )
  }
  if (corner === 'br') {
    return (
      `M${ox + rr},${oy}` +
      ` L${ox + w - rr},${oy}` +
      ` Q${ox + w},${oy} ${ox + w},${oy + rr}` +
      ` L${ox + w},${oy + h - b}` +
      ` L${tipX},${tipY}` +
      ` L${ox + w - b},${oy + h}` +
      ` L${ox + rr},${oy + h}` +
      ` Q${ox},${oy + h} ${ox},${oy + h - rr}` +
      ` L${ox},${oy + rr}` +
      ` Q${ox},${oy} ${ox + rr},${oy} Z`
    )
  }
  if (corner === 'tl') {
    return (
      `M${ox + b},${oy}` +
      ` L${ox + w - rr},${oy}` +
      ` Q${ox + w},${oy} ${ox + w},${oy + rr}` +
      ` L${ox + w},${oy + h - rr}` +
      ` Q${ox + w},${oy + h} ${ox + w - rr},${oy + h}` +
      ` L${ox + rr},${oy + h}` +
      ` Q${ox},${oy + h} ${ox},${oy + h - rr}` +
      ` L${ox},${oy + b}` +
      ` L${tipX},${tipY}` +
      ` L${ox + b},${oy}` +
      ` Z`
    )
  }
  // tr
  return (
    `M${ox + rr},${oy}` +
    ` L${ox + w - b},${oy}` +
    ` L${tipX},${tipY}` +
    ` L${ox + w},${oy + b}` +
    ` L${ox + w},${oy + h - rr}` +
    ` Q${ox + w},${oy + h} ${ox + w - rr},${oy + h}` +
    ` L${ox + rr},${oy + h}` +
    ` Q${ox},${oy + h} ${ox},${oy + h - rr}` +
    ` L${ox},${oy + rr}` +
    ` Q${ox},${oy} ${ox + rr},${oy} Z`
  )
}

/** 色值与白混合，得到浅于字体的域填充色 */
function mixWhite(hex: string, t: number) {
  const n = hex.replace('#', '')
  if (n.length !== 6) return hex
  const r = parseInt(n.slice(0, 2), 16)
  const g = parseInt(n.slice(2, 4), 16)
  const b = parseInt(n.slice(4, 6), 16)
  const m = (v: number) => Math.round(v + (255 - v) * t)
  return `#${[m(r), m(g), m(b)].map((x) => x.toString(16).padStart(2, '0')).join('')}`
}

const LANE_STATUS_RANK: Record<CatKey | 'idle', number> = {
  abort: 6,
  fail: 5,
  suspend: 4,
  rollback: 3,
  default: 2,
  resume: 1,
  ok: 0,
  idle: -1
}

/** 细分域按泳道事件状态着色：字色=状态色，填充浅于字色 */
function laneStatusStyle(cat: CatKey | 'idle') {
  if (cat === 'idle') {
    return { fg: '#94a3b8', bg: '#f1f5f9', border: '#cbd5e1' }
  }
  const fg = CAT_CONFIG[cat].color
  return { fg, bg: mixWhite(fg, 0.88), border: fg }
}

/**
 * 节点贴近视口顶/底/左右时加大边距滚入，保证气泡尾尖可见。
 */
function ensureNodeComfortable(nx: number, ny: number) {
  const el = viewportRef.value
  if (!el) return
  const vH = el.clientHeight
  const vW = viewW()
  let top = el.scrollTop
  let left = scrollLeft.value
  let changed = false
  if (ny - top < AIM_VIEW_EDGE) {
    top = Math.max(0, ny - AIM_VIEW_EDGE)
    changed = true
  } else if (top + vH - ny < AIM_VIEW_EDGE) {
    top = Math.min(maxScrollY(), ny + AIM_VIEW_EDGE - vH)
    changed = true
  }
  const hEdge = Math.min(72, AIM_VIEW_EDGE)
  if (nx - left < hEdge) {
    left = Math.max(0, nx - hEdge)
    changed = true
  } else if (left + vW - nx < hEdge) {
    left = Math.min(maxScrollX(), nx + hEdge - vW)
    changed = true
  }
  if (!changed) return
  setScrollTop(top)
  setScrollLeft(left)
}

/**
 * 当前视野若完全没有节点（常见于「早日期列 × 晚阶段行」错位），
 * 优先横向对齐到当前纵带内的节点，避免大片空白。
 */
let alignBlankTimer: ReturnType<typeof setTimeout> | null = null
function scheduleAlignBlankViewport() {
  if (alignBlankTimer) clearTimeout(alignBlankTimer)
  alignBlankTimer = setTimeout(() => {
    alignBlankTimer = null
    alignBlankViewport()
  }, 80)
}

function alignBlankViewport() {
  const pts = layout.value.points
  if (!pts.length || !viewportRef.value) return
  const vLeft = scrollLeft.value
  const vTop = scrollTop.value
  const vW = viewW()
  const vH = viewportRef.value.clientHeight || 360
  const m = 12
  const hasVisible = pts.some(
    (p) => p.x >= vLeft - m && p.x <= vLeft + vW + m && p.y >= vTop - m && p.y <= vTop + vH + m
  )
  if (hasVisible) return

  // 当前纵带（用户滚到的阶段）内若有节点 → 只横移对齐
  const inBand = pts.filter((p) => p.y >= vTop - m && p.y <= vTop + vH + m)
  if (inBand.length) {
    const cx = vLeft + vW / 2
    let best = inBand[0]
    let bestD = Infinity
    for (const p of inBand) {
      const d = Math.abs(p.x - cx)
      if (d < bestD) {
        bestD = d
        best = p
      }
    }
    setScrollLeft(best.x - vW * 0.35)
    return
  }

  // 纵带也无节点 → 滚到最近节点
  const cx = vLeft + vW / 2
  const cy = vTop + vH / 2
  let best = pts[0]
  let bestD = Infinity
  for (const p of pts) {
    const d = (p.x - cx) * (p.x - cx) + (p.y - cy) * (p.y - cy)
    if (d < bestD) {
      bestD = d
      best = p
    }
  }
  setScrollLeft(best.x - vW * 0.35)
  setScrollTop(best.y - vH * 0.4)
}

/**
 * 卡片夹入可视区；贴四边时按剩余空间翻转方位（上/下/左/右），尾从最近角伸出。
 */
function aimCardWidth() {
  const hostW = viewW()
  if (hostW >= AIM_CARD_W + 72) return AIM_CARD_W
  return Math.max(196, hostW - 28)
}

function placeAimCard(nx: number, ny: number, cardH = AIM_CARD_H) {
  const cardW = aimCardWidth()
  const canvasW = layout.value.canvasW
  const canvasH = layout.value.canvasH
  const vLeft = scrollLeft.value
  const vTop = scrollTop.value
  const vW = viewW()
  const vH = viewportRef.value?.clientHeight || 360
  const vRight = vLeft + vW
  const vBottom = vTop + vH
  const pad = 10
  const minX = Math.max(pad, vLeft + pad)
  const maxX = Math.max(minX, Math.min(canvasW, vRight) - cardW - pad)
  const edgePad = Math.min(28, AIM_VIEW_EDGE / 3)
  const minY = Math.max(pad, vTop + edgePad)
  const maxY = Math.max(minY, Math.min(canvasH, vBottom) - cardH - edgePad)

  const spaceAbove = ny - vTop
  const spaceBelow = vBottom - ny
  const spaceLeft = nx - vLeft
  const spaceRight = vRight - nx
  // 贴四边：哪侧空间够就把卡放到哪侧，避免卡出视野或挡住节点
  const needH = cardH + AIM_GAP + edgePad
  const needW = cardW * 0.55 + AIM_SIDE
  let placeBelow = spaceBelow >= needH || spaceBelow >= spaceAbove
  if (spaceAbove < AIM_VIEW_EDGE * 0.55 && spaceBelow >= spaceAbove) placeBelow = true
  if (spaceBelow < AIM_VIEW_EDGE * 0.55 && spaceAbove > spaceBelow) placeBelow = false
  let placeRight = spaceRight >= needW || spaceRight >= spaceLeft
  if (spaceLeft < 96 && spaceRight >= spaceLeft) placeRight = true
  if (spaceRight < 96 && spaceLeft > spaceRight) placeRight = false

  let cardY = placeBelow ? ny + AIM_GAP : ny - AIM_GAP - cardH
  let cardX = placeRight ? nx + AIM_SIDE - cardW * 0.22 : nx - cardW - AIM_SIDE + cardW * 0.22
  // 兜底：禁止卡心与节点列准星重合
  if (Math.abs(cardX + cardW / 2 - nx) < AIM_SIDE * 0.45) {
    cardX = placeRight ? nx + 36 : nx - cardW - 36
  }
  cardY = Math.min(Math.max(cardY, minY), maxY)
  cardX = Math.min(Math.max(cardX, minX), maxX)

  // 一体气泡：最近角伸出短粗喙，始终朝向节点（节点在区外时亦指向其方位）
  const nearest = nearestBubbleCorner(nx, ny, cardX, cardY, cardW, cardH)
  const dx = nx - nearest.x
  const dy = ny - nearest.y
  const len = Math.hypot(dx, dy) || 1
  const ux = dx / len
  const uy = dy / len
  // 节点在视口外时略加长喙，方位更易辨
  const nodeOut =
    nx < vLeft - 4 || nx > vRight + 4 || ny < vTop - 4 || ny > vBottom + 4
  const beakLen = nodeOut ? AIM_BEAK_LEN + 14 : AIM_BEAK_LEN
  const padSvg = AIM_BUBBLE_PAD
  const ox = padSvg
  const oy = padSvg
  const tipX = +(ox + (nearest.x - cardX) + ux * beakLen).toFixed(1)
  const tipY = +(oy + (nearest.y - cardY) + uy * beakLen).toFixed(1)
  const bubbleD = unifiedBubblePath(
    ox,
    oy,
    cardW,
    cardH,
    AIM_BUBBLE_R,
    nearest.corner,
    tipX,
    tipY,
    AIM_BEAK_BASE
  )

  return {
    cardX,
    cardY,
    cardW,
    bodyH: cardH,
    bubblePad: padSvg,
    bubbleW: cardW + padSvg * 2,
    bubbleH: cardH + padSvg * 2,
    bubbleD
  }
}

/** 按实际 DOM 高度重绘气泡，保证「查看更多」等落在黑色区域内 */
function syncAimBubbleToContent() {
  const el = aimCardRef.value
  const a = aim.value
  if (!el || !a) return
  const h = Math.ceil(el.getBoundingClientRect().height)
  if (!Number.isFinite(h) || h < 80) return
  if (Math.abs(h - a.bodyH) <= 1) return
  const padSvg = AIM_BUBBLE_PAD
  const cardW = a.cardW || aimCardWidth()
  const nearest = nearestBubbleCorner(a.x, a.y, a.cardX, a.cardY, cardW, h)
  const dx = a.x - nearest.x
  const dy = a.y - nearest.y
  const len = Math.hypot(dx, dy) || 1
  const ux = dx / len
  const uy = dy / len
  const vLeft = scrollLeft.value
  const vTop = scrollTop.value
  const vW = viewW()
  const vH = viewportRef.value?.clientHeight || 360
  const nodeOut =
    a.x < vLeft - 4 || a.x > vLeft + vW + 4 || a.y < vTop - 4 || a.y > vTop + vH + 4
  const beakLen = nodeOut ? AIM_BEAK_LEN + 14 : AIM_BEAK_LEN
  const tipX = +(padSvg + (nearest.x - a.cardX) + ux * beakLen).toFixed(1)
  const tipY = +(padSvg + (nearest.y - a.cardY) + uy * beakLen).toFixed(1)
  const bubbleD = unifiedBubblePath(
    padSvg,
    padSvg,
    cardW,
    h,
    AIM_BUBBLE_R,
    nearest.corner,
    tipX,
    tipY,
    AIM_BEAK_BASE
  )
  aim.value = {
    ...a,
    bodyH: h,
    cardW,
    bubblePad: padSvg,
    bubbleW: cardW + padSvg * 2,
    bubbleH: h + padSvg * 2,
    bubbleD
  }
}

function setAimFromPoint(
  p: { x: number; y: number; id: string; raw: FreezeEvent; cat?: CatKey; badge?: string },
  colIdx: number,
  keepExpanded = false
) {
  const tick = layout.value.ticks[colIdx]
  if (!tick) return
  const r = p.raw
  const cat = CAT_CONFIG[(p.cat || resolveCat(r)) as CatKey]
  const resultCore = strField(r, 'resultLabel', 'result') || '—'
  const attempt =
    r.attemptNo != null && r.attemptNo !== ''
      ? `第${r.attemptNo}次`
      : p.badge
        ? String(p.badge)
        : ''
  if (!keepExpanded) aimExpanded.value = false
  const cardH = aimExpanded.value ? AIM_CARD_H_EXP : AIM_CARD_H
  // 节点贴表头/底边时先滚出边距，再算卡位与闭合尾
  ensureNodeComfortable(p.x, p.y)
  const place = placeAimCard(p.x, p.y, cardH)
  const subKey = String(r._subKey || '')
  const rowStyle = layout.value.rows.find((row) => row.key === subKey)
  const catKey = (p.cat || resolveCat(r)) as CatKey
  const subFg = rowStyle?.fg || laneStatusStyle(catKey).fg
  aim.value = {
    nodeId: p.id,
    colIdx,
    rowKey: subKey,
    x: p.x,
    y: p.y,
    xLeft: tick.xLeft,
    colW: Number((tick as { width?: number }).width) || layout.value.colW || colWDay,
    time: formatTime(r.occurred_at),
    major: strField(r, '_majorLabel') || '—',
    sub: strField(r, '_subLabel', 'stageLabel') || '—',
    subFg,
    title: strField(r, 'title', 'stageLabel') || '节点',
    result: `${resultCore} · ${cat.label}`,
    resultFg: cat.color,
    bizNo: strField(r, 'bizNo'),
    chain: strField(r, 'chainNo', 'chain_no'),
    slotNo: strField(r, 'slotNo', 'slot_no'),
    serial: strField(r, 'serialNumber', 'serial_number'),
    attempt,
    channel: channelText(strField(r, 'channel', 'client', 'operate_channel', 'operateChannel')),
    operator: strField(
      r,
      'operatorName',
      'operator_name',
      'created_by_name',
      'updated_by_name',
      'actorName'
    ),
    eventType: strField(r, 'eventType', 'event_type', 'code'),
    refTable: strField(r, 'refTable', 'ref_table'),
    ...place
  }
  nextTick(() => syncAimBubbleToContent())
}

function pointsInCol(colIdx: number) {
  return layout.value.points.filter((p) => p._colIdx === colIdx)
}

function aimAtCol(colIdx: number, preferY?: number) {
  if (aimCardHover.value) return
  const pts = pointsInCol(colIdx).sort((a, b) => a._t - b._t || a.y - b.y)
  if (!pts.length) {
    aim.value = null
    aimExpanded.value = false
    return
  }
  let p = pts[0]
  if (preferY != null && pts.length > 1) {
    p = pts.reduce((best, cur) =>
      Math.abs(cur.y - preferY) < Math.abs(best.y - preferY) ? cur : best
    )
  }
  // 同列移动时保留展开态（同节点）
  const keep = aim.value?.colIdx === colIdx && aim.value?.rowKey === String(p.raw._subKey || '') && aimExpanded.value
  setAimFromPoint(p, colIdx, keep)
}

function onNodeEnter(
  p: { x: number; y: number; id: string; raw: FreezeEvent; cat: CatKey; badge: string },
  colIdx: number
) {
  if (aimCardHover.value) return
  setAimFromPoint(p, colIdx)
}

/** 仅 elementsFromPoint 判定是否在黑卡上（去掉宽松几何兜底，避免移出后仍锁死） */
function isOverAimCardStrict(clientX: number, clientY: number) {
  if (!aim.value) return false
  try {
    const stack = document.elementsFromPoint(clientX, clientY) || []
    return stack.some((el) => (el as Element).closest?.('.ft-aim-card'))
  } catch {
    return false
  }
}

function reaimAtClient(clientX: number, clientY: number) {
  const host = viewportRef.value
  if (!host) return
  const rect = host.getBoundingClientRect()
  if (
    clientX < rect.left ||
    clientX > rect.right ||
    clientY < rect.top ||
    clientY > rect.bottom
  ) {
    aim.value = null
    aimExpanded.value = false
    return
  }
  const x = clientX - rect.left + scrollLeft.value
  const y = clientY - rect.top + scrollTop.value
  const edges = layout.value.colEdges || []
  let idx = -1
  for (let i = 0; i < edges.length - 1; i++) {
    if (x >= edges[i] && x < edges[i + 1]) {
      idx = i
      break
    }
  }
  if (idx < 0) {
    aim.value = null
    aimExpanded.value = false
    return
  }
  aimAtCol(idx, y)
}

function onAimCardEnter() {
  // 进入黑卡：锁定当前列/节点，卡内移动不换列
  aimCardHover.value = true
}

function onAimCardLeave(ev: PointerEvent) {
  const to = ev.relatedTarget as Element | null
  if (to?.closest?.('.ft-aim-card')) return
  aimCardHover.value = false
  // 移出黑卡后立刻按当前位置重新瞄准，避免「已出卡仍不切换」
  reaimAtClient(ev.clientX, ev.clientY)
}

function toggleAimMore() {
  if (!aim.value) return
  aimCardHover.value = true
  aimExpanded.value = !aimExpanded.value
  const rowKey = aim.value.rowKey
  const p =
    pointsInCol(aim.value.colIdx).find((pt) => String(pt.raw._subKey || '') === rowKey) ||
    pointsInCol(aim.value.colIdx)[0]
  if (!p) return
  setAimFromPoint(p, aim.value.colIdx, true)
}

/** 在画布上按鼠标 X 落列，瞄准该列节点 */
function onCanvasMove(ev: MouseEvent) {
  if (panning.value) return
  const overCard = isOverAimCardStrict(ev.clientX, ev.clientY)
  if (overCard) {
    aimCardHover.value = true
    return
  }
  // 已不在黑卡上：解除锁定并允许换列
  if (aimCardHover.value) aimCardHover.value = false
  reaimAtClient(ev.clientX, ev.clientY)
}

function onCanvasLeave(ev: MouseEvent) {
  if (panning.value) return
  const to = ev.relatedTarget as Element | null
  if (to?.closest?.('.ft-aim-card') || isOverAimCardStrict(ev.clientX, ev.clientY)) {
    aimCardHover.value = true
    return
  }
  aimCardHover.value = false
  aim.value = null
  aimExpanded.value = false
}

function viewW() {
  return viewportRef.value?.clientWidth || trackW.value || 1
}

function maxScrollX() {
  return Math.max(0, layout.value.canvasW - viewW())
}

function maxScrollY() {
  return Math.max(0, layout.value.canvasH - (viewportRef.value?.clientHeight || 0))
}

function setScrollLeft(next: number) {
  scrollLeft.value = Math.min(maxScrollX(), Math.max(0, next))
}

function setScrollTop(next: number) {
  const y = Math.min(maxScrollY(), Math.max(0, next))
  scrollTop.value = y
  if (viewportRef.value) viewportRef.value.scrollTop = y
}

const thumbStyle = computed(() => {
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const tw = Math.max(trackW.value, 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const left = maxX > 0 ? Math.round((scrollLeft.value / maxX) * travel) : 0
  return { width: `${thumbW}px`, transform: `translateX(${left}px)` }
})

function measureTrack() {
  trackW.value = hbarTrackRef.value?.clientWidth || 0
}

function onTrackPointerDown(ev: PointerEvent) {
  const track = hbarTrackRef.value
  if (!track) return
  const rect = track.getBoundingClientRect()
  const tw = rect.width
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const clickX = ev.clientX - rect.left
  setScrollLeft(travel > 0 ? ((clickX - thumbW / 2) / travel) * maxX : 0)
}

function onThumbPointerDown(ev: PointerEvent) {
  const track = hbarTrackRef.value
  if (!track) return
  ev.preventDefault()
  const startX = ev.clientX
  const startLeft = scrollLeft.value
  const rect = track.getBoundingClientRect()
  const tw = rect.width
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const onMove = (e: PointerEvent) => {
    if (travel <= 0 || maxX <= 0) return
    setScrollLeft(startLeft + ((e.clientX - startX) / travel) * maxX)
  }
  const onUp = () => {
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
  }
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
}

let trackRo: ResizeObserver | null = null
function bindTrackRo() {
  trackRo?.disconnect()
  if (typeof ResizeObserver === 'undefined') {
    measureTrack()
    return
  }
  trackRo = new ResizeObserver(() => measureTrack())
  if (hbarTrackRef.value) trackRo.observe(hbarTrackRef.value)
  if (viewportRef.value) trackRo.observe(viewportRef.value)
  measureTrack()
}
function getExportSnapshot() {
  const L = layout.value
  return {
    domain: props.domain,
    labelW: 460,
    headH: 44,
    canvasW: L.canvasW,
    canvasH: L.canvasH,
    rows: L.rows.map((r) => ({
      key: r.key,
      subLabel: r.subLabel,
      majorLabel: r.majorLabel,
      y: r.y,
      bg: r.bg,
      fg: r.fg,
      border: r.border,
      majorEnd: r.majorEnd,
      pair: r.pair
    })),
    majors: L.majors.map((m) => ({
      key: m.key,
      label: m.label,
      y: m.y,
      h: m.h,
      bg: m.bg,
      border: m.border
    })),
    ticks: L.ticks.map((t) => ({
      key: t.key,
      xLeft: t.xLeft,
      width: t.width || L.colW,
      showTime: !!t.showTime,
      day: t.day || '',
      time: t.time || '',
      label: t.label || ''
    })),
    points: L.points.map((p) => ({
      id: p.id,
      x: p.x,
      y: p.y,
      color: p.color,
      hollow: !!p.hollow,
      icon: p.icon,
      cat: p.cat,
      badge: p.badge || '',
      name: p.name || '',
      detail: (() => {
        const raw = p.raw as Record<string, unknown>
        const out: Record<string, string> = {}
        const put = (k: string, v: unknown) => {
          if (v == null || String(v).trim() === '') return
          out[k] = String(v)
        }
        put('发生时间', String(raw.occurred_at || '').replace('T', ' ').slice(0, 19))
        put(props.domain === 'hospital' ? '事件' : '大阶段', raw._majorLabel)
        put(props.domain === 'hospital' ? '阶段' : '细分域', raw._subLabel || raw.stageLabel)
        put('结果', raw.resultLabel || raw.result)
        put('摘要', raw.title)
        put('单号', raw.bizNo)
        put('采购过程编号', raw.chainNo || raw.chain_no)
        put('台份编号', raw.slotNo || raw.slot_no)
        put('序列号', raw.serialNumber || raw.serial_number)
        if (raw.attemptNo != null) put('轮次', `第${raw.attemptNo}次`)
        put(
          '关联方式',
          resolveCodedLabel({ dictType: 'lifecycle_link_type', value: raw.linkType || raw.link_type }) ||
            raw.linkType ||
            raw.link_type
        )
        put('途径', channelText(raw.channel || raw.client))
        put('操作人', raw.operator_name || raw.operatorName || raw.updated_by_name)
        return out
      })()
    })),
    lines: L.lines.map((ln) => ({
      d: ln.d,
      dash: ln.dash,
      color: ln.color,
      wide: !!ln.wide
    })),
    colEdges: L.colEdges || []
  }
}

defineExpose({
  getRootEl: () => rootRef.value,
  getExportSnapshot,
  toggleChartFullscreen
})

onMounted(() => {
  nextTick(bindTrackRo)
  document.addEventListener('fullscreenchange', onFullscreenChange)
  document.addEventListener('keydown', onChartFsKey, true)
})
onBeforeUnmount(() => {
  trackRo?.disconnect()
  trackRo = null
  if (alignBlankTimer) {
    clearTimeout(alignBlankTimer)
    alignBlankTimer = null
  }
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  document.removeEventListener('keydown', onChartFsKey, true)
  if (document.fullscreenElement === rootRef.value) void document.exitFullscreen()
})

/** 空白处左键拖拽平移；点在节点上保留点击下钻 */
function onPanStart(ev: PointerEvent) {
  if (ev.button !== 0) return
  const t = ev.target as Element | null
  if (t?.closest?.('.ft-node') || t?.closest?.('.ft-line-hit') || t?.closest?.('.ft-aim-card') || t?.closest?.('.ft-pop')) return
  const startX = ev.clientX
  const startY = ev.clientY
  const startLeft = scrollLeft.value
  const startTop = scrollTop.value
  panMoved = false
  panning.value = true
  const onMove = (e: PointerEvent) => {
    const dx = e.clientX - startX
    const dy = e.clientY - startY
    if (!panMoved && Math.abs(dx) + Math.abs(dy) < 4) return
    panMoved = true
    suppressClick = true
    setScrollLeft(startLeft - dx)
    setScrollTop(startTop - dy)
  }
  const onUp = () => {
    panning.value = false
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
    if (panMoved) {
      // 拖拽结束吞掉紧随的 click，避免误下钻
      suppressClick = true
      window.setTimeout(() => {
        suppressClick = false
        panMoved = false
      }, 0)
      scheduleAlignBlankViewport()
    }
  }
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
}
const selected = ref<FreezeEvent | null>(null)
const selectedId = ref('')
const selectedEdgeId = ref('')
const selectedChain = ref('')
const selectedDocKey = ref('')
const docTypeKey = ref('all')
const edgeAim = ref<{
  x: number
  y: number
  label: string
  fromTitle: string
  toTitle: string
  chain: string
} | null>(null)
const rowH = 52
const padL = 56
const padR = 56
const colWDay = 108
const colWTime = 128

/** 业务失败（流标/驳回/未通过等） */
const FAIL = new Set([
  'failed_bid',
  'rejected',
  'repacked',
  'returned',
  'withdrawn',
  'fail',
  'failed',
  'unqualified',
  'ng'
])
/** 中断/强制结束/作废（与失败分开展示） */
const ABORT = new Set([
  'cancelled',
  'voided',
  'void',
  'aborted',
  'abort',
  'terminated',
  'force_stop',
  'ended',
  'end'
])
const SUSPEND = new Set(['suspend', 'suspended', 'paused', 'pause'])
const RESUME = new Set(['resume', 'resumed'])
const ROLLBACK = new Set(['rollback', 'reopen', 'repack', 'repacked'])
const OK = new Set([
  'passed',
  'approved',
  'completed',
  'closed',
  'formal',
  'verified',
  'submitted',
  'accepted',
  'backfill',
  'converted',
  'awarded',
  'continue',
  'continued',
  'qualified',
  'pass',
  'ok',
  'success'
])

/** 对齐 HTML SUB_STAGES：有采购节点时展示完整细分泳道 */
const SUB_DEFS: SubDef[] = [
  { key: 'apply_draft', major: 'apply', majorLabel: '①申请域', label: '草稿', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  {
    key: 'apply_submit',
    major: 'apply',
    majorLabel: '①申请域',
    label: '提交',
    bg: '#f5f8ff',
    fg: '#2f6fed',
    border: '#2f6fed',
    pair: { okLabel: '已提交', failLabel: '撤回' }
  },
  {
    key: 'apply_accept',
    major: 'apply',
    majorLabel: '①申请域',
    label: '受理',
    bg: '#f5f8ff',
    fg: '#2f6fed',
    border: '#2f6fed',
    pair: { okLabel: '已受理', failLabel: '打回' }
  },
  { key: 'apply_cs_pre', major: 'apply', majorLabel: '①申请域', label: '会签前', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'apply_cs_ing', major: 'apply', majorLabel: '①申请域', label: '会签中', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  {
    key: 'apply_cs_done',
    major: 'apply',
    majorLabel: '①申请域',
    label: '会签完成',
    bg: '#f5f8ff',
    fg: '#2f6fed',
    border: '#2f6fed',
    pair: { okLabel: '通过', failLabel: '不通过' }
  },
  { key: 'apply_confirm', major: 'apply', majorLabel: '①申请域', label: '申请确认', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  /* ①″预算：拆开来源/核验/占用，挂起不进域名 */
  { key: 'budget_source', major: 'budget', majorLabel: '①″预算', label: '来源', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' },
  { key: 'budget_verify', major: 'budget', majorLabel: '①″预算', label: '核验', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' },
  { key: 'budget_occupy', major: 'budget', majorLabel: '①″预算', label: '占用', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' },
  /* ①′前端 */
  { key: 'front_research', major: 'front', majorLabel: '①′前端', label: '需求调研', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_engineer', major: 'front', majorLabel: '①′前端', label: '工程师选型', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_argue', major: 'front', majorLabel: '①′前端', label: '论证', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_meeting', major: 'front', majorLabel: '①′前端', label: '上会', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_submit', major: 'front', majorLabel: '①′前端', label: '需求提报', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  /* ②议价：挂起进断点列 */
  { key: 'bargain_meet', major: 'bargain', majorLabel: '②议价', label: '议价开会', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  {
    key: 'bargain_review',
    major: 'bargain',
    majorLabel: '②议价',
    label: '议价审核',
    bg: '#fffaf0',
    fg: '#b86e00',
    border: '#b86e00',
    pair: { okLabel: '通过', failLabel: '不通过' }
  },
  { key: 'bargain_close', major: 'bargain', majorLabel: '②议价', label: '办结', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  /* ③组包 */
  { key: 'pack_doc', major: 'pack', majorLabel: '③组包', label: '组包单', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'pack_repack', major: 'pack', majorLabel: '③组包', label: '重组', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'pack_check', major: 'pack', majorLabel: '③组包', label: '自查', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'pack_lock', major: 'pack', majorLabel: '③组包', label: '锁定', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  /* ④采购方式 */
  { key: 'method_head', major: 'method', majorLabel: '④采购方式', label: '标包头', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_file', major: 'method', majorLabel: '④采购方式', label: '立案', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_case', major: 'method', majorLabel: '④采购方式', label: '情形', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_notice', major: 'method', majorLabel: '④采购方式', label: '公示', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_prequal', major: 'method', majorLabel: '④采购方式', label: '预审', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_selfcheck', major: 'method', majorLabel: '④采购方式', label: '自查', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_publish', major: 'method', majorLabel: '④采购方式', label: '发布', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_clarify', major: 'method', majorLabel: '④采购方式', label: '澄清答疑', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_bid_pre', major: 'method', majorLabel: '④采购方式', label: '招标前', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_bidding', major: 'method', majorLabel: '④采购方式', label: '招标中', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_bid_done', major: 'method', majorLabel: '④采购方式', label: '招标完成', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_negotiate', major: 'method', majorLabel: '④采购方式', label: '谈判', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_open', major: 'method', majorLabel: '④采购方式', label: '开标', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_eval', major: 'method', majorLabel: '④采购方式', label: '评标', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  {
    key: 'method_award',
    major: 'method',
    majorLabel: '④采购方式',
    label: '定标',
    bg: '#f8f5fc',
    fg: '#6b5b95',
    border: '#6b5b95',
    pair: { okLabel: '定标', failLabel: '流标' }
  },
  /* ⑤合同 */
  { key: 'con_draft', major: 'contract', majorLabel: '⑤合同', label: '合同草案', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_check', major: 'contract', majorLabel: '⑤合同', label: '合同自查', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_sign', major: 'contract', majorLabel: '⑤合同', label: '送签', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_seal', major: 'contract', majorLabel: '⑤合同', label: '盖章', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_effect', major: 'contract', majorLabel: '⑤合同', label: '生效', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_pay', major: 'contract', majorLabel: '⑤合同', label: '付款', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  /* ⑥验收：到货/安装/试运行为持续态三行（AST-LC-DURATION-01） */
  { key: 'acc_arrive_pre', major: 'accept', majorLabel: '⑥验收', label: '到货初验前', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_arrive_ing', major: 'accept', majorLabel: '⑥验收', label: '到货初验中', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_arrive_done', major: 'accept', majorLabel: '⑥验收', label: '到货初验完成', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_unpack', major: 'accept', majorLabel: '⑥验收', label: '开箱', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_install_pre', major: 'accept', majorLabel: '⑥验收', label: '安装前', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_install_ing', major: 'accept', majorLabel: '⑥验收', label: '安装中', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_install_done', major: 'accept', majorLabel: '⑥验收', label: '安装完成', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_trial_pre', major: 'accept', majorLabel: '⑥验收', label: '试运行前', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_trial_ing', major: 'accept', majorLabel: '⑥验收', label: '试运行中', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_trial_done', major: 'accept', majorLabel: '⑥验收', label: '试运行完成', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_train', major: 'accept', majorLabel: '⑥验收', label: '培训', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_close', major: 'accept', majorLabel: '⑥验收', label: '终验', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  /* ⑦预台账 */
  { key: 'led_pre', major: 'ledger', majorLabel: '⑦预台账', label: '预台账', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'led_card', major: 'ledger', majorLabel: '⑦预台账', label: '卡片', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'led_capital', major: 'ledger', majorLabel: '⑦预台账', label: '转资', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  {
    key: 'led_convert',
    major: 'ledger',
    majorLabel: '⑦预台账',
    label: '转正',
    bg: '#f8f5fc',
    fg: '#6b5b95',
    border: '#6b5b95',
    pair: { okLabel: '通过', failLabel: '退回' }
  },
  { key: 'led_entry', major: 'ledger', majorLabel: '⑦预台账', label: '入库完成', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' }
]

/** AST-LC-UX-HOSP-FLOW-01：院内事件/阶段（无序号；维修独立；流转五类） */
const HOSPITAL_SUB_DEFS: SubDef[] = [
  { key: 'flow_inbound', major: 'flow', majorLabel: '流转', label: '入库', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'flow_outbound', major: 'flow', majorLabel: '流转', label: '出库', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'flow_transfer', major: 'flow', majorLabel: '流转', label: '调拨', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'flow_return', major: 'flow', majorLabel: '流转', label: '退库', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'flow_goods_return', major: 'flow', majorLabel: '流转', label: '退货', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'rep_reported', major: 'repair', majorLabel: '维修', label: '报修中', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'rep_dispatch', major: 'repair', majorLabel: '维修', label: '待派单', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'rep_accept', major: 'repair', majorLabel: '维修', label: '待接单', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'rep_pending', major: 'repair', majorLabel: '维修', label: '待处理', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'rep_repairing', major: 'repair', majorLabel: '维修', label: '维修中', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'rep_verify_wait', major: 'repair', majorLabel: '维修', label: '维修完成待验收', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  {
    key: 'rep_verified',
    major: 'repair',
    majorLabel: '维修',
    label: '维修验收',
    bg: '#fff7ed',
    fg: '#c2410c',
    border: '#c2410c',
    pair: { okLabel: '通过', failLabel: '不通过' }
  },
  {
    key: 'use_maintain',
    major: 'ops',
    majorLabel: '运维',
    label: '保养',
    bg: '#fff7ed',
    fg: '#c2410c',
    border: '#c2410c',
    pair: { okLabel: '合格', failLabel: '不合格' }
  },
  {
    key: 'use_inspect',
    major: 'ops',
    majorLabel: '运维',
    label: '巡检',
    bg: '#fff7ed',
    fg: '#c2410c',
    border: '#c2410c',
    pair: { okLabel: '合格', failLabel: '不合格' }
  },
  {
    key: 'use_pm',
    major: 'ops',
    majorLabel: '运维',
    label: 'PM',
    bg: '#fff7ed',
    fg: '#c2410c',
    border: '#c2410c',
    pair: { okLabel: '合格', failLabel: '不合格' }
  },
  {
    key: 'use_metrology',
    major: 'ops',
    majorLabel: '运维',
    label: '计量',
    bg: '#fff7ed',
    fg: '#c2410c',
    border: '#c2410c',
    pair: { okLabel: '合格', failLabel: '不合格' }
  },
  { key: 'use_other', major: 'ops', majorLabel: '运维', label: '其他使用期', bg: '#fff7ed', fg: '#c2410c', border: '#c2410c' },
  { key: 'use_loan', major: 'deploy', majorLabel: '调配', label: '借调', bg: '#f0fdf4', fg: '#15803d', border: '#15803d' },
  { key: 'use_inventory', major: 'deploy', majorLabel: '调配', label: '盘点', bg: '#f0fdf4', fg: '#15803d', border: '#15803d' },
  { key: 'use_ownership', major: 'deploy', majorLabel: '调配', label: '归属变更', bg: '#f0fdf4', fg: '#15803d', border: '#15803d' },
  { key: 'use_adverse', major: 'qc', majorLabel: '质控', label: '不良事件', bg: '#fef2f2', fg: '#b91c1c', border: '#b91c1c' },
  {
    key: 'use_scrap',
    major: 'dispose',
    majorLabel: '处置',
    label: '报废',
    bg: '#fafafa',
    fg: '#525252',
    border: '#525252',
    pair: { okLabel: '通过', failLabel: '驳回' }
  },
  { key: 'war_start', major: 'warranty', majorLabel: '质保', label: '质保启动', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' }
]

const HOSPITAL_FLOW_SUB_KEYS = new Set([
  'flow_inbound',
  'flow_outbound',
  'flow_transfer',
  'flow_return',
  'flow_goods_return',
  'led_entry',
  'led_outbound',
  'led_receive'
])

/** AST-LC-UX-CHART-01：院内仅 flow/own/repair/loan 连线 */
function hospitalChainAllowsLink(chainKey: string) {
  const c = String(chainKey || '')
  return c.startsWith('flow:') || c.startsWith('own:') || c.startsWith('repair:') || c.startsWith('loan:')
}
function hospitalConnectChain(n: FreezeEvent, chain: string) {
  const c = String(chain || '')
  if (hospitalChainAllowsLink(c)) return c
  const id = String(n.nodeKey || n.refId || n.id || n.bizNo || '')
  return 'solo:' + (id || `${n.occurred_at || ''}:${n.stage || ''}`)
}

/** wo_status / laneKey → 院内维修泳道 */
const REPAIR_STATUS_LANE: Record<string, string> = {
  reported: 'rep_reported',
  dispatching: 'rep_dispatch',
  pending_accept: 'rep_accept',
  accepted: 'rep_pending',
  repairing: 'rep_repairing',
  pending_verify: 'rep_verify_wait',
  verify_rejected: 'rep_verify_wait',
  verified: 'rep_verified',
  closed: 'rep_verified',
  completed: 'rep_verified',
  suspended: 'rep_repairing'
}

const PURCHASE_SUB_DEFS = SUB_DEFS

function activeSubDefs(): SubDef[] {
  return props.domain === 'hospital' ? HOSPITAL_SUB_DEFS : PURCHASE_SUB_DEFS
}

function activeSubByKey(): Record<string, SubDef> {
  return Object.fromEntries(activeSubDefs().map((s) => [s.key, s])) as Record<string, SubDef>
}

function activeMajorOrder(): string[] {
  return [...new Set(activeSubDefs().map((s) => s.major))]
}

/** 内容区仅纵滚；横移由底栏自绘滑块 + transform 负责 */
function onScroll() {
  scrollTop.value = viewportRef.value?.scrollTop || 0
  scheduleAlignBlankViewport()
}

/** 冻结顶轴滚轮 → 横移 */
function onTopWheel(ev: WheelEvent) {
  const dx = Math.abs(ev.deltaX) > Math.abs(ev.deltaY) ? ev.deltaX : ev.deltaY
  if (!dx) return
  ev.preventDefault()
  setScrollLeft(scrollLeft.value + dx)
  scheduleAlignBlankViewport()
}

/** 内容区：触控板横滑 / Shift+滚轮 → 横移；纵滚交给原生 */
function onContentWheel(ev: WheelEvent) {
  const dx = ev.deltaX || (ev.shiftKey ? ev.deltaY : 0)
  if (!dx) return
  ev.preventDefault()
  setScrollLeft(scrollLeft.value + dx)
  scheduleAlignBlankViewport()
}

/** 冻结左侧域滚轮 → 纵滚 */
function onLeftWheel(ev: WheelEvent) {
  const el = viewportRef.value
  if (!el) return
  const dy = Math.abs(ev.deltaY) > Math.abs(ev.deltaX) ? ev.deltaY : ev.deltaX
  if (!dy) return
  ev.preventDefault()
  el.scrollTop += dy
  scheduleAlignBlankViewport()
}

function onPick(p: { id: string; raw: FreezeEvent }) {
  if (suppressClick || panMoved) return
  selected.value = p.raw
  selectedId.value = p.id
  selectedEdgeId.value = ''
  selectedChain.value = String(p.raw.chainNo || p.raw.chain_no || '')
  selectedDocKey.value = docKeyOfEvent(p.raw)
  detailOpen.value = !inspectMode.value
  emit('select', p.raw)
}

type TimelineLine = {
  id: string
  d: string
  dash: string | null
  color: string
  marker: string
  rollback: boolean
  wide: boolean
  fromId: string
  toId: string
  fromTitle: string
  toTitle: string
  chainNo: string
  edgeType: string
  label: string
}

function lineOpacity(ln: TimelineLine) {
  if (!inspectMode.value) return 0.9
  if (selectedEdgeId.value) return ln.id === selectedEdgeId.value ? 1 : 0.16
  if (selectedId.value) return ln.fromId === selectedId.value || ln.toId === selectedId.value ? 1 : 0.18
  if (selectedChain.value) return !ln.chainNo || ln.chainNo === selectedChain.value ? 0.95 : 0.16
  return 0.9
}

function edgeEndpoint(id: string) {
  if (!selectedEdgeId.value) return false
  const ln = layout.value.lines.find((x) => x.id === selectedEdgeId.value)
  return !!ln && (ln.fromId === id || ln.toId === id)
}

function nodeDimmed(p: { id: string; raw: FreezeEvent }) {
  if (!inspectMode.value) return false
  if (selectedEdgeId.value) {
    const ln = layout.value.lines.find((x) => x.id === selectedEdgeId.value)
    return !!ln && p.id !== ln.fromId && p.id !== ln.toId
  }
  if (selectedChain.value && !selectedId.value) {
    const chain = String(p.raw.chainNo || p.raw.chain_no || '')
    return !!chain && chain !== selectedChain.value
  }
  return false
}

function onLineEnter(ln: TimelineLine, ev: MouseEvent) {
  if (!inspectMode.value) return
  const host = viewportRef.value
  if (!host) return
  const rect = host.getBoundingClientRect()
  edgeAim.value = {
    x: ev.clientX - rect.left + 12,
    y: ev.clientY - rect.top + 12,
    label: ln.label,
    fromTitle: ln.fromTitle,
    toTitle: ln.toTitle,
    chain: ln.chainNo
  }
}

function onLineLeave() {
  edgeAim.value = null
}

function onLinePick(ln: TimelineLine) {
  if (!inspectMode.value || suppressClick || panMoved) return
  selectedEdgeId.value = ln.id
  selectedId.value = ''
  selected.value = null
  selectedChain.value = ln.chainNo
  detailOpen.value = false
  edgeAim.value = {
    x: 16,
    y: 16,
    label: ln.label,
    fromTitle: ln.fromTitle,
    toTitle: ln.toTitle,
    chain: ln.chainNo
  }
}

const DOC_TYPE_LABEL: Record<string, string> = {
  purchase_plan: '采购申请',
  purchase_plan_item: '议价/招标明细',
  purchase_front_stage: '前期阶段',
  purchase_package: '组包',
  purchase_bid: '标包',
  purchase_project: '采购项目',
  purchase_contract: '合同',
  contract_payment: '付款',
  purchase_acceptance: '验收',
  purchase_pre_device: '预台账',
  device_entry: '入库',
  purchase_biz_attempt: '招标轮次',
  purchase_biz_chain: '采购过程'
}

function originTableOf(row: FreezeEvent) {
  return String(row.originTable || row.origin_table || row.refTable || row.ref_table || '')
}

function originIdOf(row: FreezeEvent) {
  return String(row.originId || row.origin_id || row.refId || row.ref_id || '')
}

function docKeyOfEvent(row: FreezeEvent) {
  const table = originTableOf(row)
  const id = originIdOf(row)
  if (table && id && table !== 'sys_doc_change_log') return table + ':' + id
  const no = String(row.bizNo || '')
  if (no) return 'no:' + no
  return String(row.nodeKey || '')
}

function docTypeOf(row: FreezeEvent) {
  const table = originTableOf(row)
  if (table && table !== 'sys_doc_change_log') return table
  return 'other'
}

function docCaptionOf(row: FreezeEvent) {
  const no = String(row.bizNo || '').trim()
  const name = String(row.docName || row.doc_name || '').trim()
  if (no && name && name !== no && !name.includes(no)) return `${no} ${name}`
  const title = String(row.title || '').trim()
  if (no && title && !title.includes(no)) return `${no} ${title}`
  return no || name || title || '—'
}

const purchaseDocs = computed(() => {
  const groups = new Map<
    string,
    { key: string; type: string; typeLabel: string; caption: string; latest: FreezeEvent; latestStage: string; nodes: FreezeEvent[] }
  >()
  for (const ev of props.events || []) {
    const type = docTypeOf(ev)
    if (!DOC_TYPE_LABEL[type]) continue
    const key = docKeyOfEvent(ev)
    if (!key) continue
    const hit = groups.get(key)
    if (!hit) {
      groups.set(key, {
        key,
        type,
        typeLabel: DOC_TYPE_LABEL[type] || '其他单据',
        caption: docCaptionOf(ev),
        latest: ev,
        latestStage: String(ev.stageLabel || ev.stage || ''),
        nodes: [ev]
      })
      continue
    }
    hit.nodes.push(ev)
    const prev = String(hit.latest.occurred_at || '')
    const next = String(ev.occurred_at || '')
    if (next >= prev) {
      hit.latest = ev
      hit.latestStage = String(ev.stageLabel || ev.stage || '')
      if (!hit.caption.includes(' ') || hit.caption === String(ev.bizNo || '')) {
        hit.caption = docCaptionOf(ev)
      }
    }
  }
  return [...groups.values()]
})

const docTypes = computed(() => {
  const counts = new Map<string, number>()
  for (const doc of purchaseDocs.value) counts.set(doc.type, (counts.get(doc.type) || 0) + 1)
  const rows = [{ key: 'all', label: '全部', count: purchaseDocs.value.length }]
  for (const [key, count] of counts) {
    rows.push({ key, label: DOC_TYPE_LABEL[key] || '其他单据', count })
  }
  return rows
})

const visibleDocs = computed(() =>
  docTypeKey.value === 'all' ? purchaseDocs.value : purchaseDocs.value.filter((d) => d.type === docTypeKey.value)
)

const selectedDoc = computed(() => purchaseDocs.value.find((d) => d.key === selectedDocKey.value) || null)

const selectedEdge = computed(() => layout.value.lines.find((ln) => ln.id === selectedEdgeId.value) || null)

const selectedItems = computed(() => {
  const items = selected.value?.items
  return Array.isArray(items) ? (items as Record<string, unknown>[]) : []
})

function itemCaption(row: Record<string, unknown>) {
  const no = String(row.item_no || '').trim()
  const name = String(row.item_name || '').trim()
  if (no && name) return `${no} ${name}`
  return no || name || '—'
}

function itemSlots(row: Record<string, unknown>) {
  return Array.isArray(row.slots) ? (row.slots as Record<string, unknown>[]) : []
}

function firstSlotNo(row: Record<string, unknown>) {
  const hit = itemSlots(row)[0]
  return hit?.slot_no ? String(hit.slot_no) : ''
}

function firstSlotChain(row: Record<string, unknown>) {
  const hit = itemSlots(row)[0]
  return hit?.chain_no ? String(hit.chain_no) : ''
}

function slotCaption(row: Record<string, unknown>) {
  const nos = itemSlots(row).map((s) => String(s.slot_no || '')).filter(Boolean)
  return nos.length ? nos.join('、') : '—'
}

function nodeChip(row: FreezeEvent) {
  return String(row.stageLabel || row.title || row.bizNo || '节点')
}

function scrollNodeIntoView(key: string) {
  const hit = layout.value.points.find((p) => p.id === key)
  if (!hit) return
  const vp = viewportRef.value
  const vw = vp?.clientWidth || 400
  const vh = vp?.clientHeight || 240
  setScrollLeft(Math.max(0, hit.x - vw / 2))
  const top = Math.max(0, hit.y - vh / 2)
  scrollTop.value = top
  if (vp) vp.scrollTop = top
}

function locateNode(row: FreezeEvent) {
  const key = String(row.nodeKey || '')
  selected.value = row
  selectedId.value = key
  selectedEdgeId.value = ''
  selectedDocKey.value = docKeyOfEvent(row)
  emit('select', row)
  if (key) {
    emit('locate-node', key)
    nextTick(() => scrollNodeIntoView(key))
  }
}

function locateDoc(doc: { key: string; latest: FreezeEvent }) {
  selectedDocKey.value = doc.key
  locateNode(doc.latest)
}

function openDocRow(row: FreezeEvent | null) {
  if (!row) return
  emit('open-doc', row)
}

function aimPoint() {
  if (!aim.value) return null
  return (
    layout.value.points.find((p) => p.id === aim.value?.nodeId) ||
    layout.value.points.find((p) => p._colIdx === aim.value?.colIdx && String(p.raw._subKey || '') === aim.value?.rowKey) ||
    null
  )
}

function openAimDoc() {
  const p = aimPoint()
  if (p) openDocRow(p.raw)
}

function focusAimChain() {
  const p = aimPoint()
  if (!p) return
  selectedChain.value = String(p.raw.chainNo || p.raw.chain_no || '')
  selectedId.value = ''
  selected.value = null
  selectedEdgeId.value = ''
}

function locateAimSlot() {
  const p = aimPoint()
  if (!p) return
  const slotNo = String(p.raw.slotNo || p.raw.slot_no || '')
  const chainNo = String(p.raw.chainNo || p.raw.chain_no || '')
  if (slotNo) emit('locate-slot', slotNo, chainNo)
}

function closeDetail() {
  detailOpen.value = false
}

const detailRows = computed(() => {
  const r = selected.value
  if (!r) return [] as { k: string; v: string; mono?: boolean }[]
  const cat = CAT_CONFIG[resolveCat(r)]
  const majorK = props.domain === 'hospital' ? '事件' : '大阶段'
  const subK = props.domain === 'hospital' ? '阶段' : '细分域'
  const rows: { k: string; v: string; mono?: boolean }[] = [
    { k: '发生时间', v: formatTime(r.occurred_at) },
    { k: majorK, v: strField(r, '_majorLabel') || '—' },
    { k: subK, v: strField(r, '_subLabel', 'stageLabel') || '—' },
    { k: '摘要', v: strField(r, 'title') || '—' },
    { k: '结果', v: `${strField(r, 'resultLabel', 'result') || '—'} · ${cat.label}` },
    { k: '业务单号', v: strField(r, 'bizNo') || '—', mono: true },
    {
      k: '轮次',
      v: r.attemptNo != null && r.attemptNo !== '' ? `第${r.attemptNo}次` : '—'
    },
    { k: '采购过程', v: strField(r, 'chainNo', 'chain_no') || '—', mono: true },
    { k: '台份编号', v: strField(r, 'slotNo', 'slot_no') || '—', mono: true },
    { k: '序列号', v: strField(r, 'serialNumber', 'serial_number') || '—', mono: true },
    { k: '采购过程名称', v: strField(r, 'chainTitle', 'chain_title', 'chainName') || '—' },
    {
      k: '操作途径',
      v: channelText(strField(r, 'channel', 'client', 'operate_channel', 'operateChannel')) || '—'
    },
    {
      k: '操作人',
      v:
        strField(
          r,
          'operatorName',
          'operator_name',
          'created_by_name',
          'updated_by_name',
          'actorName'
        ) || '—'
    },
    { k: '事件类型', v: strField(r, 'eventType', 'event_type', 'code') || '—' },
    {
      k: '关联方式',
      v:
        resolveCodedLabel({
          dictType: 'lifecycle_link_type',
          value: r.linkType || r.link_type
        }) ||
        strField(r, 'linkType', 'link_type') ||
        '—'
    },
    { k: '单据表', v: strField(r, 'refTable', 'ref_table') || '—', mono: true },
    { k: '单据ID', v: strField(r, 'refId', 'ref_id') || '—', mono: true }
  ]
  const always = new Set(['发生时间', majorK, subK, '摘要', '结果'])
  return rows.filter((x) => always.has(x.k) || (x.v && x.v !== '—'))
})

function formatTime(v: unknown) {
  if (v == null || v === '') return '—'
  const s = formatDisplayDateTime(v)
  return s === '—' ? '—' : s.slice(0, 16)
}

function dayOf(v: unknown) {
  const s = formatDisplayDateTime(v)
  if (s === '—') {
    const raw = String(v || '')
    return raw.length >= 10 ? raw.slice(0, 10) : raw || '—'
  }
  return s.slice(0, 10)
}

function timeOf(v: unknown) {
  const s = formatDisplayDateTime(v)
  if (s === '—') return ''
  if (s.length >= 19) return s.slice(11, 19)
  if (s.length >= 16) return s.slice(11, 16)
  return ''
}

function dateTimeOf(v: unknown) {
  const d = dayOf(v)
  const t = timeOf(v)
  return t ? `${d} ${t}` : d
}

function ts(v: unknown) {
  const t = Date.parse(String(v || ''))
  return Number.isFinite(t) ? t : NaN
}

function resolveCat(n: FreezeEvent): CatKey {
  const result = String(n.result || '').toLowerCase()
  const title = String(n.title || '')
  const label = String(n.resultLabel || '')
  const blob = title + label
  const eventType = String(n.eventType || n.event_type || n.code || '').toLowerCase()
  if (SUSPEND.has(result) || SUSPEND.has(eventType) || /挂起|暂停/.test(blob)) return 'suspend'
  if (RESUME.has(result) || RESUME.has(eventType) || /恢复/.test(blob)) return 'resume'
  if (
    ROLLBACK.has(result) ||
    ROLLBACK.has(eventType) ||
    result === 'repacked' ||
    /回跳|重组|重做|重新组包/.test(blob)
  ) {
    return 'rollback'
  }
  if (
    ABORT.has(result) ||
    ABORT.has(eventType) ||
    /作废|叫停|中断|强制结束|强制终止|终止|(^|[^签])结束/.test(blob)
  ) {
    return 'abort'
  }
  if (FAIL.has(result) || /流标|废标|未通过|失败|驳回/.test(blob)) return 'fail'
  if (OK.has(result)) return 'ok'
  if (['in_progress', 'pending', 'draft', 'planning', 'discovered'].includes(result)) return 'default'
  return 'ok'
}

const SUB_PHASE_LABEL: Record<string, string> = {
  internal: '院内',
  external: '院外',
  waiting_parts: '等配件',
  high_apply: '高额',
  loan: '在借',
  loan_submit: '提交',
  loan_approve: '审过',
  loan_lend: '借出',
  loan_return_submit: '还申',
  loan_return_approve: '还过'
}

function shortName(n: FreezeEvent): string {
  const phase = String(n.phase || '')
  const sub = String(n.subPhase || '')
  if (phase === 'related' || sub === 'high_apply') return '高额'
  if (phase === 'segment' && SUB_PHASE_LABEL[sub]) return SUB_PHASE_LABEL[sub]
  if (phase === 'milestone' && SUB_PHASE_LABEL[sub]) return SUB_PHASE_LABEL[sub]
  const t = String(n.title || n.stageLabel || n._subLabel || '节点')
  return t.length > 8 ? t.slice(0, 7) + '…' : t
}

/** 同层旁路 / 旧码兼容：后端分 stage，前端并入同一泳道行 */
const SUB_ROW_ALIAS: Record<string, string> = {
  apply_withdraw: 'apply_submit',
  apply_return: 'apply_accept',
  apply_countersign: 'apply_cs_ing',
  apply_final: 'apply_cs_done',
  apply_approval: 'apply_cs_done',
  apply_approve: 'apply_cs_done',
  apply_suspend: 'apply_cs_ing',
  /* 旧混态行名 → 新纯名行 */
  budget_flow: 'budget_source',
  bargain_lock: 'bargain_close',
  method_prep: 'method_case',
  con_pay_legacy: 'con_pay',
  /* 持续态旧单行 → 完成行 */
  acc_arrive: 'acc_arrive_done',
  acc_install: 'acc_install_done',
  acc_trial: 'acc_trial_done'
}

function isPairFailSide(n: FreezeEvent, rowKey: string) {
  const stage = String(n.stage || '')
  const title = String(n.title || '')
  const result = String(n.result || '').toLowerCase()
  const eventType = String(n.eventType || n.event_type || n.code || '').toLowerCase()
  if (rowKey === 'apply_submit') {
    // stage/result/事件优先；「撤回后再提交」含「撤回」字但属提交侧
    if (
      stage === 'apply_submit' ||
      result === 'submitted' ||
      eventType === 'submit' ||
      eventType === 'resubmit'
    ) {
      return false
    }
    if (stage === 'apply_withdraw' || result === 'withdrawn' || eventType === 'withdraw') {
      return true
    }
    if (/提交/.test(title)) return false
    return /撤回/.test(title)
  }
  if (rowKey === 'apply_accept') {
    if (stage === 'apply_accept' || result === 'accepted' || eventType === 'accept') {
      return false
    }
    if (
      stage === 'apply_return' ||
      result === 'returned' ||
      eventType === 'return' ||
      eventType === 'plan_return'
    ) {
      return true
    }
    if (/受理/.test(title) && !/打回|退回/.test(title)) return false
    return /打回|退回/.test(title)
  }
  if (rowKey === 'apply_cs_done' || rowKey === 'bargain_review') {
    if (result === 'passed' || result === 'approved' || eventType === 'approve' || eventType === 'audit_complete') {
      return false
    }
    if (result === 'rejected' || eventType === 'reject' || /不通过|未通过/.test(title)) return true
    return false
  }
  if (rowKey === 'method_award') {
    if (FAIL.has(result) || /流标|废标|未通过|失败/.test(title + result)) return true
    if (result === 'awarded' || result === 'passed' || /定标|中标/.test(title)) return false
    return /流标|废标/.test(title)
  }
  if (rowKey === 'led_convert') {
    if (result === 'returned' || /退回|驳回|不通过/.test(title)) return true
    return false
  }
  // AST-LC-UX-HOSP-RES-01：运维合格/不合格；维修验收；报废审批
  if (
    rowKey === 'use_maintain' ||
    rowKey === 'use_inspect' ||
    rowKey === 'use_pm' ||
    rowKey === 'use_metrology' ||
    rowKey === 'rep_verified' ||
    rowKey === 'use_scrap'
  ) {
    if (FAIL.has(result) || /不合格|不通过|驳回|失败|未通过/.test(title)) return true
    return false
  }
  return false
}

function pairPartLabel(rowKey: string, n: FreezeEvent) {
  const def = activeSubByKey()[rowKey]
  if (!def?.pair) return def?.label || rowKey
  return isPairFailSide(n, rowKey) ? def.pair.failLabel : def.pair.okLabel
}

/** 并列态：仅当前瞄准节点所属侧点亮，其余关闭 */
function pairSideLit(rowKey: string, failSide: boolean) {
  const a = aim.value
  if (!a || a.rowKey !== rowKey) return false
  const p = layout.value.points.find(
    (pt) => pt._colIdx === a.colIdx && String(pt.raw._subKey || '') === rowKey
  )
  if (!p) return false
  const isFail = p.raw._pairFail === true
  return failSide ? isFail : !isFail
}

/** 推进中行：结果列不强制「通过」单灯，推进看继续列 */
function isProgressOnlyRow(rowKey: string) {
  return (
    rowKey === 'apply_cs_pre' ||
    rowKey === 'apply_cs_ing' ||
    rowKey === 'bargain_meet' ||
    rowKey === 'method_bid_pre' ||
    rowKey === 'method_bidding' ||
    rowKey === 'method_negotiate' ||
    rowKey === 'method_publish' ||
    rowKey === 'method_clarify' ||
    rowKey === 'con_sign' ||
    rowKey === 'con_seal' ||
    rowKey === 'acc_arrive_pre' ||
    rowKey === 'acc_arrive_ing' ||
    rowKey === 'acc_install_pre' ||
    rowKey === 'acc_install_ing' ||
    rowKey === 'acc_trial_pre' ||
    rowKey === 'acc_trial_ing'
  )
}

/** AST-LC-UX-PUR-BP-01：采购挂起可亮（含事件实际落点） */
const PURCHASE_SUSPEND_ROWS = new Set([
  'apply_cs_pre',
  'apply_cs_ing',
  'apply_cs_done',
  'bargain_meet',
  'bargain_review',
  'pack_lock',
  'method_bid_pre',
  'method_bidding',
  'method_negotiate',
  'method_publish',
  'method_clarify',
  'con_draft',
  'con_check',
  'con_sign',
  'con_seal',
  'con_effect',
  'acc_arrive_pre',
  'acc_arrive_ing',
  'acc_install_pre',
  'acc_install_ing',
  'acc_trial_pre',
  'acc_trial_ing'
])
const PURCHASE_END_ROWS = new Set(['apply_cs_pre', 'apply_cs_ing', 'apply_cs_done'])
const PURCHASE_VOID_ROWS = new Set([
  'apply_cs_pre',
  'apply_cs_ing',
  'apply_cs_done',
  'pack_doc',
  'con_draft'
])

/** 挂起：申请域仅会签进度；其他大阶段按可挂起落点 */
function canSuspendOnRow(rowKey: string) {
  // AST-LC-UX-HOSP-VIEW-01：院内仅维修行可亮挂起
  if (props.domain === 'hospital') return hospitalRowSupportsBreakpoint(rowKey)
  return PURCHASE_SUSPEND_ROWS.has(rowKey)
}

/** 继续：仅持续态前/中（推进，非断点） */
function canContinueOnRow(rowKey: string) {
  // AST-LC-UX-HOSP-VIEW-01：院内仅维修行可亮继续
  if (props.domain === 'hospital') return hospitalRowSupportsBreakpoint(rowKey)
  return isProgressOnlyRow(rowKey)
}

/** 结束：申请域落在会签进度行 */
function canEndOnRow(rowKey: string) {
  if (props.domain === 'hospital') return false
  return PURCHASE_END_ROWS.has(rowKey)
}

/** 作废：会签进度 + 组包单 + 合同草案（作废实际落点） */
function canVoidOnRow(rowKey: string) {
  if (props.domain === 'hospital') return false
  return PURCHASE_VOID_ROWS.has(rowKey)
}

function resultChipLabel(rowKey: string) {
  if (rowKey === 'apply_confirm') return '已确认'
  if (rowKey === 'apply_draft') return '草稿'
  return '通过'
}

function resultChipTitle(rowKey: string) {
  if (rowKey === 'apply_confirm') return '申请确认固化'
  if (rowKey === 'apply_draft') return '草稿态'
  return '阶段结果（通过）'
}

/** 左冻结：结果 | 挂起 | 继续 | 结束 | 作废；瞄准列×该细分行点亮 */
function rowOutcomeLit(
  rowKey: string,
  kind: 'pass' | 'suspend' | 'continue' | 'ended' | 'voided'
) {
  const a = aim.value
  if (!a || a.rowKey !== rowKey) return false
  const pts = layout.value.points.filter(
    (pt) => pt._colIdx === a.colIdx && String(pt.raw._subKey || '') === rowKey
  )
  if (!pts.length) return false
  const blobOf = (p: (typeof pts)[0]) =>
    String(p.raw.result || '') +
    String(p.raw.eventType || p.raw.event_type || '') +
    String(p.raw.title || '') +
    String(p.name || '')
  const hasVoid = pts.some((p) => /voided|void|作废/i.test(blobOf(p)))
  const hasEnd = pts.some(
    (p) => /ended|^end$|结束/i.test(blobOf(p)) && !/voided|作废/i.test(blobOf(p))
  )
  const hasSuspend = pts.some((p) => p.cat === 'suspend' || /suspend|挂起/i.test(blobOf(p)))
  const hasContinue = pts.some((p) => {
    const b = blobOf(p)
    return (
      (/continue|继续/i.test(b) || String(p.raw.result || '') === 'continue') &&
      !/suspend|挂起|voided|作废|ended|结束/i.test(b)
    )
  })
  const hasPass = pts.some((p) => {
    const b = blobOf(p)
    if (rowKey === 'apply_confirm') {
      return (
        (p.cat === 'ok' || /passed|confirm|确认/i.test(b)) &&
        !/voided|作废|ended|结束|挂起|suspend/i.test(b)
      )
    }
    return (
      (p.cat === 'ok' || p.cat === 'resume' || /passed|通过|恢复|draft|草稿/i.test(b)) &&
      !/voided|作废|ended|结束|挂起|suspend|continue|继续/i.test(b)
    )
  })
  // 互斥优先：作废 > 结束 > 挂起 > 继续 > 通过
  if (kind === 'voided') return canVoidOnRow(rowKey) && hasVoid
  if (kind === 'ended') return canEndOnRow(rowKey) && hasEnd && !hasVoid
  if (kind === 'suspend') {
    return canSuspendOnRow(rowKey) && hasSuspend && !hasVoid && !hasEnd
  }
  if (kind === 'continue') {
    return canContinueOnRow(rowKey) && hasContinue && !hasVoid && !hasEnd && !hasSuspend
  }
  if (kind === 'pass') {
    if (isProgressOnlyRow(rowKey)) return false
    return hasPass && !hasVoid && !hasEnd && !hasSuspend && !hasContinue
  }
  return false
}

function docKeyOf(e: FreezeEvent) {
  const no = String(e.bizNo || '')
  if (no) return 'no:' + no
  const table = String(e.refTable || '')
  const id = String(e.refId || '')
  if (table && id) return table + ':' + id
  return String(e._chain || '_orphan')
}

function isPurchaseProcessChain(ck: string) {
  return !!ck && !ck.includes(':')
}

function chainDepth(ck: string, originOf: Map<string, string>) {
  let depth = 0
  let cur = ck
  const seen = new Set<string>()
  while (originOf.get(cur) && !seen.has(cur)) {
    seen.add(cur)
    cur = originOf.get(cur) as string
    depth += 1
  }
  return depth
}

/** 撤回/打回 → 紧随草稿：瞬时回落对 */
function isInstantFallbackTrigger(e: FreezeEvent) {
  const stage = String(e.stage || '')
  const sub = String(e._subKey || '')
  const et = String(e.eventType || e.event_type || e.code || '').toLowerCase()
  if (stage === 'apply_withdraw' || et === 'withdraw') return true
  if (stage === 'apply_return' || et === 'return' || et === 'plan_return') return true
  if (sub === 'apply_submit' && e._pairFail === true) return true
  if (sub === 'apply_accept' && e._pairFail === true) return true
  return false
}

function isInstantFallbackDraft(e: FreezeEvent) {
  const stage = String(e.stage || '')
  const sub = String(e._subKey || '')
  const et = String(e.eventType || e.event_type || e.code || '').toLowerCase()
  return stage === 'apply_draft' || sub === 'apply_draft' || et === 'draft' || et === 'created'
}

function resolveSubKey(n: FreezeEvent): string {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  const title = String(n.title || '')
  const result = String(n.result || '')
  const cat = resolveCat(n)
  if (SUB_ROW_ALIAS[stage]) return SUB_ROW_ALIAS[stage]
  // 后端已按 HTML 细分码投影时直接落行
  if (props.domain === 'hospital') return resolveHospitalSubKey(n)

  if (activeSubByKey()[stage]) return stage

  if (
    stage === 'budget' ||
    stage === 'budget_source' ||
    stage === 'budget_verify' ||
    stage === 'budget_occupy' ||
    /预算|核验|占用|来源/.test(title)
  ) {
    if (stage === 'budget_source' || stage === 'budget_verify' || stage === 'budget_occupy') return stage
    if (/核验|校验/.test(title)) return 'budget_verify'
    if (/占用|冻结/.test(title)) return 'budget_occupy'
    return 'budget_source'
  }
  if (stage === 'demand_research' || (no.startsWith('FS-') && title.includes('调研'))) return 'front_research'
  if (stage === 'engineer_review') return 'front_engineer'
  if (stage === 'meeting' || /上会/.test(title)) return 'front_meeting'
  if (stage === 'argumentation' || /论证/.test(title)) return 'front_argue'
  if (stage === 'demand_submit') return 'front_submit'
  if (table === 'purchase_front_stage') {
    if (stage === 'demand_research' || /调研/.test(title)) return 'front_research'
    if (stage === 'engineer_review' || /工程师/.test(title)) return 'front_engineer'
    if (stage === 'meeting' || /上会/.test(title)) return 'front_meeting'
    if (stage === 'argumentation' || /论证/.test(title)) return 'front_argue'
    if (stage === 'demand_submit' || /提报/.test(title)) return 'front_submit'
    return 'front_research'
  }
  if (stage === 'bargain' || no.startsWith('OR-') || table.includes('bargain')) {
    // 挂起/恢复：仍落在议价审核行，断点列点亮挂起（不再用混态域名）
    if (cat === 'suspend' || cat === 'resume' || /挂起|恢复/.test(title)) return 'bargain_review'
    if (FAIL.has(result) || /未通过|不通过|审核/.test(title)) return 'bargain_review'
    if (/办结|锁定|lock/i.test(title) || result === 'completed' || result === 'closed') return 'bargain_close'
    return 'bargain_meet'
  }
  if (stage === 'project' || stage === 'pack' || no.startsWith('PKG-') || table === 'purchase_package') {
    if (/重组|repack/i.test(title) || result === 'repacked') return 'pack_repack'
    if (/锁|锁定/.test(title)) return 'pack_lock'
    if (/自查/.test(title)) return 'pack_check'
    return 'pack_doc'
  }
  if (
    stage === 'method_bid_pre' ||
    stage === 'method_bid_done' ||
    stage === 'method_bidding' ||
    stage === 'bidding' ||
    no.startsWith('BD-') ||
    no.startsWith('BID-') ||
    table.includes('bidding') ||
    table === 'purchase_bid'
  ) {
    if (stage === 'method_bid_pre') return 'method_bid_pre'
    if (stage === 'method_bid_done') return 'method_bid_done'
    if (stage === 'method_bidding') return 'method_bidding'
    const blob = String(n.resultLabel || title) + result
    if (FAIL.has(result) || /流标|废标|定标|中标|未通过/.test(blob)) return 'method_award'
    if (/开标/.test(title)) return 'method_open'
    if (/评标/.test(title)) return 'method_eval'
    if (/澄清|答疑/.test(title)) return 'method_clarify'
    if (/发布|公告/.test(title)) return 'method_publish'
    if (/谈判/.test(title)) return 'method_negotiate'
    if (/立案|标包/.test(title)) return /立案/.test(title) ? 'method_file' : 'method_head'
    if (/情形/.test(title)) return 'method_case'
    if (/公示/.test(title)) return 'method_notice'
    if (/预审/.test(title)) return 'method_prequal'
    if (/自查/.test(title)) return 'method_selfcheck'
    if (/招标前|bid_pre|进入招标/.test(title + result)) return 'method_bid_pre'
    if (/招标完成|bid_done|招标收口/.test(title + result)) return 'method_bid_done'
    if (cat === 'suspend' || /挂起|恢复/.test(title)) return 'method_bidding'
    if (/招标中|bidding|投标/.test(title)) return 'method_bidding'
    return 'method_bidding'
  }
  if (stage === 'contract' || no.startsWith('CT-') || table === 'purchase_contract') {
    if (/付款|payment/i.test(title)) return 'con_pay'
    // FILL-02：挂起/恢复按备注锚点落到当前落实行（断点列点亮，不进独立域名）
    if (cat === 'suspend' || cat === 'resume' || /挂起|恢复/.test(title)) {
      if (/生效/.test(title)) return 'con_effect'
      if (/盖章|用印/.test(title)) return 'con_seal'
      if (/送签/.test(title)) return 'con_sign'
      if (/自查/.test(title)) return 'con_check'
      return 'con_draft'
    }
    if (/生效|生效日/.test(title)) return 'con_effect'
    if (/盖章|用印/.test(title)) return 'con_seal'
    if (/签/.test(title)) return 'con_sign'
    if (/自查/.test(title)) return 'con_check'
    return 'con_draft'
  }
  if (stage === 'payment' || no.startsWith('PAY-') || table === 'contract_payment') return 'con_pay'
  if (
    stage.startsWith('acc_') ||
    stage === 'acceptance' ||
    no.startsWith('AC-') ||
    table === 'purchase_acceptance'
  ) {
    if (stage === 'acc_arrive_pre' || stage === 'acc_arrive_ing' || stage === 'acc_arrive_done') return stage
    if (stage === 'acc_install_pre' || stage === 'acc_install_ing' || stage === 'acc_install_done') return stage
    if (stage === 'acc_trial_pre' || stage === 'acc_trial_ing' || stage === 'acc_trial_done') return stage
    if (/开箱/.test(title)) return 'acc_unpack'
    if (/培训/.test(title)) return 'acc_train'
    // 持续态：前 → 中 → 完成（须先于笼统「到货/安装/试运行」）
    if (/到货|ARRIVE|初验/.test(title + no)) {
      if (/初验前|到货前|arrive_pre/.test(title + result)) return 'acc_arrive_pre'
      if (/初验中|到货中|arrive_ing|进行中/.test(title + result) && !/完成|合格|不合格|失败/.test(title)) {
        return 'acc_arrive_ing'
      }
      return 'acc_arrive_done'
    }
    if (/试运行|试车/.test(title)) {
      if (/试运行前|trial_pre/.test(title + result)) return 'acc_trial_pre'
      if (/试运行中|trial_ing/.test(title + result) && !/完成|合格|不合格|失败/.test(title)) {
        return 'acc_trial_ing'
      }
      return 'acc_trial_done'
    }
    if (/安装/.test(title)) {
      if (/安装前|install_pre/.test(title + result)) return 'acc_install_pre'
      if (/安装中|install_ing/.test(title + result) && !/完成|合格|不合格|失败/.test(title)) {
        return 'acc_install_ing'
      }
      return 'acc_install_done'
    }
    // 兼容旧 key
    if (stage === 'acc_arrive' || stage === 'acc_install' || stage === 'acc_trial') {
      return stage === 'acc_arrive' ? 'acc_arrive_done' : stage === 'acc_install' ? 'acc_install_done' : 'acc_trial_done'
    }
    return 'acc_close'
  }
  if (stage === 'pre_device' || no.startsWith('PD-') || table === 'purchase_pre_device') {
    if (/转正|convert/i.test(title)) return 'led_convert'
    if (/卡片|资产卡/.test(title)) return 'led_card'
    if (/转资|资本化/.test(title)) return 'led_capital'
    return 'led_pre'
  }
  if (stage === 'entry' || no.startsWith('EN-') || table === 'device_entry') return 'led_entry'
  if (stage === 'apply_cs_pre' || /会签前/.test(title)) return 'apply_cs_pre'
  if (stage === 'apply_cs_ing' || stage === 'apply_countersign') return 'apply_cs_ing'
  if (stage === 'apply_cs_done' || stage === 'apply_final' || stage === 'apply_approval' || stage === 'apply_approve') {
    if (/挂起|恢复/.test(title) || result === 'suspend' || result === 'resume') return 'apply_cs_ing'
    if (/会签前/.test(title)) return 'apply_cs_pre'
    if (/会签中/.test(title) || (/会签/.test(title) && !/完成|通过|不通过|审核|批复/.test(title))) {
      return 'apply_cs_ing'
    }
    return 'apply_cs_done'
  }
  if (stage === 'apply_suspend') return 'apply_cs_ing'
  if (/会签/.test(title) && !/审核|批复|完成|通过|不通过/.test(title)) return 'apply_cs_ing'
  if (/批复|审核完成|整单不通过|会签完成|会签通过/.test(title)) return 'apply_cs_done'
  if (stage === 'apply' || table === 'purchase_plan' || table === 'sys_doc_change_log') {
    if (/确认/.test(title) || result === 'confirm') return 'apply_confirm'
    if (/打回|退回/.test(title) || result === 'returned') return 'apply_accept'
    if (/受理/.test(title) || result === 'accepted') return 'apply_accept'
    if (/撤回/.test(title) || result === 'withdrawn') return 'apply_submit'
    if (/提交/.test(title) || result === 'submitted') return 'apply_submit'
    if (/草稿|创建/.test(title) || result === 'draft') return 'apply_draft'
    if (/挂起|恢复/.test(title) || result === 'suspend' || result === 'resume') return 'apply_cs_ing'
    if (/会签前/.test(title)) return 'apply_cs_pre'
    if (/会签中/.test(title) || /会签/.test(title)) return 'apply_cs_ing'
    if (
      result === 'approved' ||
      result === 'passed' ||
      result === 'rejected' ||
      result === 'ended' ||
      result === 'voided' ||
      /作废|结束|审核|批复|不通过/.test(title)
    ) {
      return 'apply_cs_done'
    }
    return 'apply_confirm'
  }
  if (no.startsWith('PP-')) return 'apply_confirm'
  const fallback: Record<string, string> = {
    apply: 'apply_confirm',
    front: 'front_research',
    bargain: 'bargain_meet',
    pack: 'pack_doc',
    method: 'method_bidding',
    contract: 'con_draft',
    accept: 'acc_close',
    ledger: 'led_pre',
    budget: 'budget_source'
  }
  return fallback[stage] || 'apply_confirm'
}

function resolveHospitalSubKey(n: FreezeEvent): string {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  const title = String(n.title || '')
  if (stage === 'entry' || no.startsWith('EN-') || table === 'device_entry') return 'flow_inbound'
  // 领用并入出库（AST-LC-UX-HOSP-FLOW-01）
  if (stage === 'issue' || no.startsWith('OB-') || table === 'device_outbound') return 'flow_outbound'
  if (stage === 'transfer' || table === 'asset_transfer' || /调拨/.test(title)) return 'flow_transfer'
  if (stage === 'stock_return' || table === 'device_return' || (/退库/.test(title) && !/退货/.test(title))) {
    return 'flow_return'
  }
  if (stage === 'goods_return' || table === 'device_goods_return' || /退货/.test(title)) {
    return 'flow_goods_return'
  }
  if (stage === 'ownership' || table === 'device_ownership_period' || /归属/.test(title)) {
    return 'use_ownership'
  }
  if (stage === 'warranty' || /质保/.test(title)) return 'war_start'
  if (stage === 'repair' || table.includes('repair')) {
    const lane = String(n.laneKey || n.lane_key || '')
    if (lane.startsWith('rep_')) return lane
    const phase = String(n.phase || '')
    if (phase === 'segment' || phase === 'related' || String(n.subPhase || '') === 'high_apply') {
      return 'rep_repairing'
    }
    const st = String(n.woStatus || n.wo_status || n.result || '')
    return REPAIR_STATUS_LANE[st] || 'rep_repairing'
  }
  if (stage === 'maintain' || table.includes('maintenance')) return 'use_maintain'
  if (stage === 'inspect' || table.includes('inspect')) return 'use_inspect'
  if (stage === 'pm') return 'use_pm'
  if (stage === 'metrology' || table.includes('metrology')) return 'use_metrology'
  if (stage === 'loan' || table.includes('loan') || table.includes('shared_device_return')) return 'use_loan'
  if (stage === 'inventory' || table.includes('inventory')) return 'use_inventory'
  if (stage === 'adverse' || table.includes('adverse')) return 'use_adverse'
  if (stage === 'scrap' || table.includes('scrap')) return 'use_scrap'
  if (stage === 'in_use') return 'use_other'
  return 'use_other'
}

function isMetaNoise(n: FreezeEvent) {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  // 链/关联元数据不是业务时间线节点
  if (stage === 'link' || table === 'purchase_biz_chain' || table === 'device_lifecycle_link') return true
  if (table === 'purchase_biz_attempt' && !n.title && !n.bizNo) return true

  const hospitalOnly =
    [
      'repair',
      'maintain',
      'inspect',
      'pm',
      'metrology',
      'loan',
      'inventory',
      'adverse',
      'scrap',
      'in_use',
      'issue',
      'warranty',
      'transfer',
      'stock_return',
      'goods_return',
      'ownership'
    ].includes(stage) ||
    table === 'device_outbound' ||
    table === 'asset_transfer' ||
    table === 'device_return' ||
    table === 'device_goods_return' ||
    table === 'device_ownership_period' ||
    no.startsWith('OB-')

  const isEntry = stage === 'entry' || table === 'device_entry' || no.startsWith('EN-')

  if (props.domain === 'hospital') {
    // 院内轴：仅入院后（含入库锚点）；采购过程节点剔除
    if (isEntry || hospitalOnly) return false
    return true
  }
  // 采购轴：剔除院内运维/出库/质保（入库完成保留为交接）
  if (!isEntry && hospitalOnly) return true
  return false
}

function majorIndexOf(subKey: string) {
  const def = activeSubByKey()[subKey]
  if (!def) return 0
  const i = activeMajorOrder().indexOf(def.major)
  return i < 0 ? 0 : i
}

/** 端点缩进，箭头尖露在节点圆外，表示传递方向 */
const FLOW_START_CLEAR = 9
const FLOW_END_CLEAR = 13

function trimAlong(x1: number, y1: number, x2: number, y2: number, clear: number, fromStart: boolean) {
  const dx = x2 - x1
  const dy = y2 - y1
  const len = Math.hypot(dx, dy) || 1
  const t = Math.min(clear, len * 0.42) / len
  if (fromStart) return { x: x1 + dx * t, y: y1 + dy * t }
  return { x: x2 - dx * t, y: y2 - dy * t }
}

function orthoPath(x1: number, y1: number, x2: number, y2: number) {
  return roundedElbowPath(x1, y1, x2, y2, false)
}

/**
 * 瞬时回落错位肘形（对齐草图）：
 * 上一节点偏左、下一节点偏右；从左圆右侧出 → 中间竖段 → 从右圆左侧入。
 * 竖段在两节点之间，箭头进入下一节点左侧（禁止绕到下一节点右侧再接入）。
 */
function staggerElbowPath(x1: number, y1: number, x2: number, y2: number) {
  const dy = y2 - y1
  const dx = x2 - x1
  if (Math.abs(dy) < 1) {
    const s = trimAlong(x1, y1, x2, y2, FLOW_START_CLEAR, true)
    const e = trimAlong(x1, y1, x2, y2, FLOW_END_CLEAR, false)
    return `M ${s.x} ${s.y} L ${e.x} ${e.y}`
  }
  const nodeR = 9
  // 无水平错位时略推开，保证肘形可见
  let ax = x1
  let bx = x2
  if (Math.abs(dx) < 28) {
    ax = x1 - 22
    bx = x2 + 22
  }
  const outward = bx >= ax ? 1 : -1
  const s = { x: ax + outward * (nodeR + 2), y: y1 }
  const e = { x: bx - outward * (nodeR + 2), y: y2 }
  const midX = (ax + bx) / 2
  const run1 = Math.abs(midX - s.x)
  const run2 = Math.abs(e.x - midX)
  const r = Math.max(6, Math.min(12, run1 * 0.4, run2 * 0.4, Math.abs(dy) * 0.28))
  const sy = dy > 0 ? 1 : -1
  const sx1 = midX >= s.x ? 1 : -1
  const sx2 = e.x >= midX ? 1 : -1
  return (
    `M ${s.x} ${s.y}` +
    ` L ${midX - sx1 * r} ${s.y}` +
    ` Q ${midX} ${s.y} ${midX} ${s.y + sy * r}` +
    ` L ${midX} ${e.y - sy * r}` +
    ` Q ${midX} ${e.y} ${midX + sx2 * r} ${e.y}` +
    ` L ${e.x} ${e.y}`
  )
}

/**
 * 肘形连线（横→纵→横），拐弯圆角。
 * compress=true：瞬时回落走 staggerElbowPath（错位肘）。
 */
function roundedElbowPath(x1: number, y1: number, x2: number, y2: number, compress: boolean) {
  const dy = y2 - y1
  const dx = x2 - x1
  if (Math.abs(dy) < 1) {
    const s = trimAlong(x1, y1, x2, y2, FLOW_START_CLEAR, true)
    const e = trimAlong(x1, y1, x2, y2, FLOW_END_CLEAR, false)
    return `M ${s.x} ${s.y} L ${e.x} ${e.y}`
  }

  if (compress || Math.abs(dx) < 48) {
    return staggerElbowPath(x1, y1, x2, y2)
  }

  const s = trimAlong(x1, y1, x1 + dx, y1, FLOW_START_CLEAR, true)
  const midX = x1 + dx * 0.5
  const e = trimAlong(midX, y2, x2, y2, FLOW_END_CLEAR, false)
  const run1 = Math.abs(midX - s.x)
  const run2 = Math.abs(e.x - midX)
  const r = Math.max(6, Math.min(14, run1 * 0.42, run2 * 0.42, Math.abs(dy) * 0.35))
  const sy = dy > 0 ? 1 : -1
  const sx1 = midX >= s.x ? 1 : -1
  const sx2 = e.x >= midX ? 1 : -1
  return (
    `M ${s.x} ${s.y}` +
    ` L ${midX - sx1 * r} ${s.y}` +
    ` Q ${midX} ${s.y} ${midX} ${s.y + sy * r}` +
    ` L ${midX} ${e.y - sy * r}` +
    ` Q ${midX} ${e.y} ${midX + sx2 * r} ${e.y}` +
    ` L ${e.x} ${e.y}`
  )
}

function raisedPath(x1: number, y1: number, x2: number, y2: number, lift = 18) {
  const s = trimAlong(x1, y1, x2, y2, FLOW_START_CLEAR, true)
  const e = trimAlong(x1, y1, x2, y2, FLOW_END_CLEAR, false)
  const top = Math.min(s.y, e.y) - lift
  return `M ${s.x} ${s.y} L ${s.x} ${top} L ${e.x} ${top} L ${e.x} ${e.y}`
}

/** AST-LC-PUR-SPREAD-01：离开节点后走错开高度的横段，避免相邻阶段/多链贴在同一高度 */
function spreadOrthoPath(x1: number, y1: number, x2: number, y2: number, yOff = 0) {
  if (!yOff) return orthoPath(x1, y1, x2, y2)
  const sy = y1 + yOff
  const ey = y2 + yOff
  const dir = x2 >= x1 ? 1 : -1
  const s = { x: x1 + dir * FLOW_START_CLEAR, y: sy }
  const e = { x: x2 - dir * FLOW_END_CLEAR, y: ey }
  if (Math.abs(x2 - x1) < FLOW_START_CLEAR + FLOW_END_CLEAR + 4) {
    return `M ${x1} ${y1} L ${x1} ${sy} L ${x2} ${ey} L ${x2} ${y2}`
  }
  if (Math.abs(ey - sy) < 1) {
    return `M ${x1} ${y1} L ${x1} ${sy} L ${e.x} ${ey} L ${x2} ${y2}`
  }
  const midX = (s.x + e.x) / 2
  return `M ${x1} ${y1} L ${x1} ${sy} L ${midX} ${sy} L ${midX} ${ey} L ${e.x} ${ey} L ${x2} ${ey} L ${x2} ${y2}`
}

function rollbackPath(x1: number, y1: number, x2: number, y2: number) {
  const s = trimAlong(x1, y1, x2, y2, FLOW_START_CLEAR, true)
  const e = trimAlong(x1, y1, x2, y2, FLOW_END_CLEAR, false)
  const midX = (s.x + e.x) / 2
  const dx = Math.abs(e.x - s.x)
  const dy = Math.abs(e.y - s.y)
  const arcH = Math.max(28, Math.min(64, dx * 0.22 + dy * 0.22))
  const topY = Math.min(s.y, e.y) - arcH
  return `M ${s.x} ${s.y} Q ${midX} ${topY} ${e.x} ${e.y}`
}

const enriched = computed(() => {
  const defs = activeSubDefs()
  const byKey = activeSubByKey()
  const list = (props.events || [])
    .filter((n) => !isMetaNoise(n) && Number.isFinite(ts(n.occurred_at)))
    .map((n) => {
      const subKey = resolveSubKey(n)
      const def = byKey[subKey] || defs[0]
      const cat = resolveCat(n)
      const failSide = !!def.pair && isPairFailSide(n, subKey)
      let chain = String(n.chainNo || n.chain_no || '') || '_orphan'
      // 院内流转：入库（采购链号）与出库/调拨/退库/退货统一 flow:{deviceId} 连线
      if (props.domain === 'hospital' && HOSPITAL_FLOW_SUB_KEYS.has(subKey) && props.deviceId) {
        chain = 'flow:' + props.deviceId
      } else if (props.domain === 'hospital') {
        // AST-LC-UX-CHART-01：仅同业务链连线；独立运维事件各自成点，禁止 _orphan 串线
        chain = hospitalConnectChain(n, chain)
      }
      return {
        ...n,
        _subKey: subKey,
        _major: def.major,
        _majorLabel: def.majorLabel,
        _subLabel: pairPartLabel(subKey, n),
        _pairFail: failSide,
        _cat: cat,
        _chain: chain
      } as FreezeEvent
    })
    .filter((e) => {
      if (props.domain !== 'hospital') return true
      const enabled = enabledHospitalEvents.value
      if (!enabled.length) return false
      return enabled.includes(String(e._major || ''))
    })
  return [...list].sort((a, b) => {
    const dt = ts(a.occurred_at) - ts(b.occurred_at)
    if (dt !== 0) return dt
    return String(a._subKey).localeCompare(String(b._subKey))
  })
})

/** 日记矩阵：有事件的日期行 × 出现过的类型列 */
const diaryCols = computed(() => {
  const used = new Set(enriched.value.map((e) => String(e._subKey || '')))
  const enabled = new Set(enabledHospitalEvents.value)
  const defs = HOSPITAL_SUB_DEFS.filter((d) => used.has(d.key) && enabled.has(d.major))
  return defs.length ? defs : HOSPITAL_SUB_DEFS.filter((d) => enabled.has(d.major)).slice(0, 1)
})
const diaryDays = computed(() => {
  const map = new Map<string, FreezeEvent[]>()
  for (const ev of enriched.value) {
    const day = String(ev.occurred_at || '').slice(0, 10)
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) continue
    if (!map.has(day)) map.set(day, [])
    map.get(day)!.push(ev)
  }
  const days = [...map.keys()].sort((a, b) => b.localeCompare(a))
  return days.map((day) => {
    const list = map.get(day) || []
    const byKey: Record<string, FreezeEvent[]> = {}
    for (const ev of list) {
      const k = String(ev._subKey || 'use_other')
      if (!byKey[k]) byKey[k] = []
      byKey[k].push(ev)
    }
    return { day, byKey }
  })
})
function diaryChipLabel(ev: FreezeEvent) {
  const sub = String(ev.subPhase || '')
  const tag = SUB_PHASE_LABEL[sub] || ''
  const no = String(ev.bizNo || '').trim()
  const base = no
    ? no.length > 10
      ? no.slice(0, 8) + '…'
      : no
    : String(ev.title || ev._subLabel || '事件').slice(0, 8)
  if (tag) return `${tag}·${base}`
  return base.length > 12 ? base.slice(0, 10) + '…' : base
}
function onDiaryPick(ev: FreezeEvent) {
  selected.value = ev
  emit('select', ev)
}

const layout = computed(() => {
  const evs = enriched.value
  const oblique = props.layoutMode === 'oblique' && props.domain === 'purchase'
  const chainFirst = new Map<string, number>()
  const originOf = new Map<string, string>()
  for (const e of evs) {
    const ck = String(e.chainNo || e.chain_no || '')
    if (!isPurchaseProcessChain(ck)) continue
    const t = ts(e.occurred_at)
    const prev = chainFirst.get(ck)
    if (prev == null || (Number.isFinite(t) && t < prev)) chainFirst.set(ck, Number.isFinite(t) ? t : 0)
    const origin = String(e.originChainNo || e.origin_chain_no || '')
    if (origin) originOf.set(ck, origin)
  }
  const chainOrder = [...chainFirst.keys()].sort((a, b) => {
    const da = chainDepth(a, originOf)
    const db = chainDepth(b, originOf)
    if (da !== db) return da - db
    return (chainFirst.get(a) || 0) - (chainFirst.get(b) || 0) || a.localeCompare(b)
  })
  const chainIndex = new Map(chainOrder.map((c, i) => [c, i]))
  const purchaseSpread = props.domain !== 'hospital'
  const fanStep =
    purchaseSpread && chainOrder.length > 1 ? (oblique ? 48 : 36) : 0
  const baseRowH = purchaseSpread ? (oblique ? 96 : 80) : rowH
  const layoutRowH = Math.max(
    baseRowH,
    Math.max(0, chainOrder.length - 1) * fanStep + (purchaseSpread ? 56 : 0)
  )
  const purchaseColDay = purchaseSpread ? 136 : colWDay
  const purchaseColTime = purchaseSpread ? 160 : colWTime
  const fanWideExtra = oblique ? 48 : purchaseSpread ? 28 : 0
  const lineChannel = purchaseSpread && chainOrder.length > 1 ? (oblique ? 10 : 8) : 0
  const hopChannel = purchaseSpread ? 6 : 0
  const defs = activeSubDefs()
  // 采购/院内：有节点时默认折叠无事件子泳道；可勾选「显示空泳道」
  let rowsSrc: SubDef[] =
    evs.length > 0
      ? defs
      : props.domain === 'hospital'
        ? [
            {
              key: 'flow_inbound',
              major: 'flow',
              majorLabel: '流转',
              label: '入库',
              bg: '#f8f5fc',
              fg: '#6b5b95',
              border: '#6b5b95'
            }
          ]
        : [
            {
              key: 'apply_confirm',
              major: 'apply',
              majorLabel: '①申请域',
              label: '节点',
              bg: '#f5f8ff',
              fg: '#2f6fed',
              border: '#2f6fed'
            }
          ]
  if (props.domain === 'hospital') {
    const enabled = new Set(enabledHospitalEvents.value)
    rowsSrc = rowsSrc.filter((d) => enabled.has(d.major))
    if (!rowsSrc.length) {
      rowsSrc = defs.filter((d) => enabled.has(d.major)).slice(0, 1)
      if (!rowsSrc.length) rowsSrc = defs.slice(0, 1)
    }
  }
  const hideEmpty =
    evs.length > 0 &&
    ((props.domain === 'hospital' && !showEmptyHospitalLanes.value) ||
      (props.domain !== 'hospital' && !showEmptyPurchaseLanes.value))
  if (hideEmpty) {
    const used = new Set(evs.map((e) => String(e._subKey || '')))
    const filtered = rowsSrc.filter((d) => used.has(d.key))
    rowsSrc = filtered.length ? filtered : rowsSrc.slice(0, 1)
  }

  const rows: {
    key: string
    subLabel: string
    major: string
    majorLabel: string
    majorEnd: boolean
    y: number
    bg: string
    fg: string
    border: string
    pair?: { okLabel: string; failLabel: string }
  }[] = []
  let i = 0
  while (i < rowsSrc.length) {
    const major = rowsSrc[i].major
    let span = 0
    while (i + span < rowsSrc.length && rowsSrc[i + span].major === major) span++
    for (let j = 0; j < span; j++) {
      const s = rowsSrc[i + j]
      rows.push({
        key: s.key,
        subLabel: s.label,
        major: s.major,
        majorLabel: s.majorLabel,
        majorEnd: j === span - 1,
        y: (i + j) * layoutRowH,
        bg: s.bg,
        fg: s.fg,
        border: s.border,
        pair: s.pair ? { okLabel: s.pair.okLabel, failLabel: s.pair.failLabel } : undefined
      })
    }
    i += span
  }

  const majors: { key: string; label: string; y: number; h: number; bg: string; border: string }[] = []
  i = 0
  while (i < rows.length) {
    const major = rows[i].major
    let span = 0
    while (i + span < rows.length && rows[i + span].major === major) span++
    const rawLabel = rows[i].majorLabel
    // 短标签保持一行；较长则在数字圈后换行，避免被压成「①申 / 请」
    const label =
      rawLabel.length > 3 && /^[①②③④⑤⑥⑦⑧⑨⑩⑪⑫′″]/.test(rawLabel)
        ? rawLabel.replace(/^(①′|①″|②′|③′|[①②③④⑤⑥⑦⑧⑨⑩])/, '$1\n')
        : rawLabel
    majors.push({
      key: major,
      label,
      y: rows[i].y + 3,
      h: span * layoutRowH - 6,
      bg: rows[i].bg,
      border: rows[i].border
    })
    i += span
  }

  const rowY = new Map(rows.map((r) => [r.key, r.y + layoutRowH / 2]))
  type Tick = {
    key: string
    label: string
    x: number
    xLeft: number
    showTime: boolean
    day: string
    time: string
    width: number
    /** 分列瞬时对：from=触发列 / to=草稿列，顶轴同文案、底色错落 */
    instantTone: 'from' | 'to' | null
  }
  type Pt = {
    id: string
    x: number
    y: number
    color: string
    hollow: boolean
    icon: string | null
    cat: CatKey
    badge: string
    name: string
    dateLabel: string
    raw: FreezeEvent
    _chain: string
    _t: number
    _majorIdx: number
    _idx: number
    _colIdx: number
    _instantPair: boolean
    _instantRole: 'pair' | 'from' | 'to' | null
  }
  type SpanBar = {
    x: number
    y: number
    w: number
    h: number
    rx: number
    fill: string
    stroke: string
    opacity: number
  }
  if (!evs.length || !rows.length) {
    return {
      rows,
      majors,
      ticks: [] as Tick[],
      points: [] as Pt[],
      lines: [] as TimelineLine[],
      spans: [] as SpanBar[],
      colEdges: [] as number[],
      canvasW: 480,
      canvasH: Math.max(layoutRowH, rows.length * layoutRowH),
      colW: purchaseColDay,
      rowH: layoutRowH
    }
  }

  // 列分组：默认同列合并；分列时仍标记瞬时对并加宽列，肘形虚线连接
  type ColGroup = {
    evs: FreezeEvent[]
    instant: boolean
    role: 'pair' | 'from' | 'to' | null
    wide: boolean
    /** 分列时顶轴统一显示的时刻（取触发态） */
    tickAt: string | null
  }
  const colGroups: ColGroup[] = []
  const mergeInstant = !instantFallbackSplit.value
  const INSTANT_COL_W = 196
  for (let i = 0; i < evs.length; ) {
    const cur = evs[i]
    const nxt = evs[i + 1]
    const isPair =
      !!nxt &&
      isInstantFallbackTrigger(cur) &&
      isInstantFallbackDraft(nxt) &&
      docKeyOf(cur) === docKeyOf(nxt)
    if (isPair && mergeInstant) {
      colGroups.push({
        evs: [cur, nxt],
        instant: true,
        role: 'pair',
        wide: true,
        tickAt: String(cur.occurred_at || '')
      })
      i += 2
    } else if (isPair && !mergeInstant) {
      const tickAt = String(cur.occurred_at || '')
      colGroups.push({ evs: [cur], instant: true, role: 'from', wide: true, tickAt })
      colGroups.push({ evs: [nxt], instant: true, role: 'to', wide: true, tickAt })
      i += 2
    } else {
      colGroups.push({ evs: [cur], instant: false, role: null, wide: false, tickAt: null })
      i += 1
    }
  }

  const dayCount = new Map<string, number>()
  for (const g of colGroups) {
    const d = dayOf(g.evs[0].occurred_at)
    dayCount.set(d, (dayCount.get(d) || 0) + 1)
  }
  const anyMulti = [...dayCount.values()].some((c) => c > 1) || colGroups.some((g) => g.instant)
  const baseColW = anyMulti ? purchaseColTime : purchaseColDay

  const points: Pt[] = []
  const ticks: Tick[] = []
  const colEdges: number[] = [padL]
  let cursorX = padL
  colGroups.forEach((g, colIdx) => {
    const head = g.evs[0]
    // 分列瞬时对：两列顶轴时刻统一为触发态时间（不可各显各的）
    const tickSrc = g.tickAt || head.occurred_at
    const day = dayOf(tickSrc)
    const showTime = (dayCount.get(dayOf(head.occurred_at)) || 0) > 1 || g.instant || g.evs.length > 1
    const fanWide =
      purchaseSpread &&
      (new Set(g.evs.map((e) => String(e.chainNo || e.chain_no || e._chain || ''))).size > 1 ||
        (props.edges || []).some((edge) =>
          g.evs.some((e) => String(e.nodeKey || '') === String(edge.fromKey || ''))
        ))
    const w = (g.wide ? INSTANT_COL_W : baseColW) + (fanWide ? fanWideExtra : 0)
    const xLeft = cursorX
    const xCenter = xLeft + w / 2
    ticks.push({
      key: `col-${colIdx}-${String(head.refId || head.bizNo || colIdx)}`,
      label: showTime ? dateTimeOf(tickSrc) : day,
      x: xCenter,
      xLeft,
      showTime,
      day,
      time: timeOf(tickSrc),
      width: w,
      instantTone: g.role === 'from' || g.role === 'to' ? g.role : null
    })
    // 同列错开；分列则节点居中（不再套左右格偏置）
    const instantStagger = g.role === 'pair' ? w * 0.24 : 0
    const splitCenter = g.role === 'from' || g.role === 'to'
    g.evs.forEach((e, j) => {
      const sub = String(e._subKey)
      const def = activeSubByKey()[sub]
      const failSide = e._pairFail === true
      let slotDx = 0
      if (splitCenter) {
        slotDx = 0
      } else if (instantStagger > 0) {
        if (isInstantFallbackTrigger(e)) slotDx = -instantStagger
        else if (isInstantFallbackDraft(e)) slotDx = instantStagger
        else slotDx = def?.pair ? (failSide ? -w * 0.2 : w * 0.2) : 0
      } else {
        slotDx = def?.pair ? (failSide ? -w * 0.2 : w * 0.2) : 0
      }
      const cat = (e._cat as CatKey) || 'ok'
      const cfg = CAT_CONFIG[cat]
      const id = String(
        e.nodeKey ||
          `${e.refId || e.bizNo || 'n'}-${e.laneKey || sub}-${e.phase || 'p'}-${colIdx}-${j}`
      )
      const att = e.attemptNo != null ? `A${e.attemptNo}` : ''
      const chainKey = String(e.chainNo || e.chain_no || e._chain || '')
      const cIdx = chainIndex.get(chainKey) ?? 0
      const fanY =
        purchaseSpread && chainOrder.length > 1
          ? ((chainOrder.length - 1) / 2 - cIdx) * fanStep
          : 0
      points.push({
        id,
        x: xCenter + slotDx,
        y: (rowY.get(sub) ?? layoutRowH / 2) + fanY,
        color: cfg.color,
        hollow: cfg.hollow,
        icon: cfg.icon,
        cat,
        badge: att,
        name: shortName(e),
        dateLabel: '',
        raw: e,
        _chain: String(e._chain),
        _t: ts(e.occurred_at),
        _majorIdx: majorIndexOf(sub),
        _idx: points.length,
        _colIdx: colIdx,
        _instantPair: g.instant,
        _instantRole: g.role
      })
    })
    cursorX += w
    colEdges.push(cursorX)
  })

  const canvasW = Math.ceil(cursorX + padR)
  const canvasH = rows.length * layoutRowH
  const colW = baseColW

  // AST-LC-UX-GRAN-01：按时间插值画持续条（duration / segment）
  const SPAN_FILL: Record<string, { fill: string; stroke: string }> = {
    duration_repair: { fill: '#fdba74', stroke: '#c2410c' },
    duration_loan: { fill: '#86efac', stroke: '#15803d' },
    segment_internal: { fill: '#fb923c', stroke: '#ea580c' },
    segment_external: { fill: '#c4b5fd', stroke: '#7c3aed' },
    segment_waiting_parts: { fill: '#fde047', stroke: '#ca8a04' }
  }
  const timeXs: { t: number; x: number }[] = []
  {
    let cx = padL
    colGroups.forEach((g) => {
      const fanWide =
        purchaseSpread &&
        (new Set(g.evs.map((e) => String(e.chainNo || e.chain_no || e._chain || ''))).size > 1 ||
          (props.edges || []).some((edge) =>
            g.evs.some((e) => String(e.nodeKey || '') === String(edge.fromKey || ''))
          ))
      const w = (g.wide ? INSTANT_COL_W : baseColW) + (fanWide ? fanWideExtra : 0)
      const at = g.tickAt || String(g.evs[0]?.occurred_at || '')
      const t = ts(at)
      if (Number.isFinite(t)) timeXs.push({ t, x: cx + w / 2 })
      cx += w
    })
  }
  function xAtTime(t: number, openEnd: boolean): number {
    if (!timeXs.length) return padL
    if (t <= timeXs[0].t) return timeXs[0].x
    const last = timeXs[timeXs.length - 1]
    if (t >= last.t) return openEnd ? Math.max(last.x + 24, canvasW - padR) : last.x
    for (let i = 0; i < timeXs.length - 1; i++) {
      const a = timeXs[i]
      const b = timeXs[i + 1]
      if (t >= a.t && t <= b.t) {
        const r = b.t === a.t ? 0 : (t - a.t) / (b.t - a.t)
        return a.x + (b.x - a.x) * r
      }
    }
    return last.x
  }
  const spans: SpanBar[] = []
  if (props.domain === 'hospital') {
    for (const p of points) {
      const phase = String(p.raw.phase || '')
      if (phase !== 'duration' && phase !== 'segment') continue
      const startT = p._t
      if (!Number.isFinite(startT)) continue
      const endRaw = p.raw.ended_at
      const open = p.raw.openEnded === true || p.raw.openEnded === 'true'
      const endT = endRaw != null && String(endRaw) !== '' ? ts(endRaw) : NaN
      const x0 = p.x
      const x1 = Number.isFinite(endT)
        ? Math.max(x0 + 8, xAtTime(endT, false))
        : open
          ? Math.max(x0 + 36, canvasW - padR)
          : x0 + 8
      if (x1 <= x0 + 4) continue
      const sub = String(p.raw.subPhase || '')
      const stage = String(p.raw.stage || '')
      const key =
        phase === 'segment'
          ? `segment_${sub}`
          : stage === 'loan'
            ? 'duration_loan'
            : 'duration_repair'
      const style = SPAN_FILL[key] || SPAN_FILL.duration_repair
      const h = phase === 'segment' ? 10 : 14
      const y = p.y - h / 2
      spans.push({
        x: x0,
        y,
        w: x1 - x0,
        h,
        rx: 4,
        fill: style.fill,
        stroke: style.stroke,
        opacity: phase === 'segment' ? 0.55 : 0.35
      })
    }
  }

  const lines: TimelineLine[] = []
  const titleOf = (p: Pt) => String(p.raw.title || p.raw.stageLabel || p.name || '节点')
  const chainOf = (p: Pt) => String(p.raw.chainNo || p.raw.chain_no || p._chain || '')
  const pushLine = ( partial: Omit<TimelineLine, 'id'> ) => {
    lines.push({ ...partial, id: 'ln-' + lines.length })
  }
  const useFanHop = purchaseSpread && !oblique
  const fanRoutes: (PurchasePolyRoute & {
    dash: string | null
    color: string
    marker: string
    rollback: boolean
    wide: boolean
    fromTitle: string
    toTitle: string
    chainNo: string
    edgeType: string
    label: string
  })[] = []

  // 瞬时回落：圆滑肘形虚线（同列压缩横臂 / 分列加宽列间肘形）
  {
    const fromPts = points.filter((p) => p._instantRole === 'from')
    const toPts = points.filter((p) => p._instantRole === 'to')
    const pairCols = new Map<number, Pt[]>()
    for (const p of points) {
      if (p._instantRole === 'pair') {
        if (!pairCols.has(p._colIdx)) pairCols.set(p._colIdx, [])
        pairCols.get(p._colIdx)!.push(p)
      }
    }
    for (const pair of pairCols.values()) {
      const sorted = [...pair].sort((u, v) => u._t - v._t || u.y - v.y)
      for (let k = 0; k < sorted.length - 1; k++) {
        const u = sorted[k]
        const v = sorted[k + 1]
        pushLine({
          d: staggerElbowPath(u.x, u.y, v.x, v.y),
          dash: '4 3',
          color: CAT_CONFIG.fail.color,
          marker: 'fail',
          rollback: false,
          wide: true,
          fromId: u.id,
          toId: v.id,
          fromTitle: titleOf(u),
          toTitle: titleOf(v),
          chainNo: chainOf(u) || chainOf(v),
          edgeType: 'instant',
          label: '瞬时回落'
        })
      }
    }
    const usedTo = new Set<string>()
    for (const u of [...fromPts].sort((a, b) => a._t - b._t)) {
      const v = toPts
        .filter((t) => !usedTo.has(t.id) && docKeyOf(t.raw) === docKeyOf(u.raw) && t._t >= u._t)
        .sort((a, b) => a._t - b._t || a._colIdx - b._colIdx)[0]
      if (!v) continue
      usedTo.add(v.id)
      pushLine({
        d: staggerElbowPath(u.x, u.y, v.x, v.y),
        dash: '4 3',
        color: CAT_CONFIG.fail.color,
        marker: 'fail',
        rollback: false,
        wide: true,
        fromId: u.id,
        toId: v.id,
        fromTitle: titleOf(u),
        toTitle: titleOf(v),
        chainNo: chainOf(u) || chainOf(v),
        edgeType: 'instant',
        label: '瞬时回落'
      })
    }
  }

  const byChain = new Map<string, Pt[]>()
  for (const p of points) {
    const k = p._chain
    if (!byChain.has(k)) byChain.set(k, [])
    byChain.get(k)!.push(p)
  }
  const chainDrawOrder = [...byChain.keys()].sort((a, b) => {
    const ia = chainIndex.get(a) ?? 99
    const ib = chainIndex.get(b) ?? 99
    return ia - ib || a.localeCompare(b)
  })
  const earlierRollbackXs: { x1: number; x2: number }[] = []
  for (const chainKey of chainDrawOrder) {
    const group = byChain.get(chainKey) || []
    if (props.domain === 'hospital' && !hospitalChainAllowsLink(chainKey)) continue
    const sorted = [...group].sort((a, b) => a._t - b._t || a._idx - b._idx)
    if (sorted.length < 2) continue
    const cIdx = chainIndex.get(chainKey) ?? 0
    for (let k = 0; k < sorted.length - 1; k++) {
      const a = sorted[k]
      const b = sorted[k + 1]
      // 瞬时回落对已画左肘，禁止主链再画（含 stageBack 弧线）造成右绕叠线
      if (a._instantPair && b._instantPair && docKeyOf(a.raw) === docKeyOf(b.raw)) {
        if (a._instantRole === 'pair' && b._instantRole === 'pair') continue
        if (a._instantRole === 'from' && b._instantRole === 'to') continue
      }
      if (b.x + 4 < a.x) continue
      const stageBack = b._majorIdx < a._majorIdx
      const rollback = stageBack || a.cat === 'rollback' || b.cat === 'rollback'
      const lineCat: CatKey = rollback
        ? 'rollback'
        : a.cat === 'ok' || a.cat === 'default' || a.cat === 'resume'
          ? b.cat === 'fail' || b.cat === 'abort' || b.cat === 'suspend' || b.cat === 'rollback'
            ? b.cat
            : a.cat
          : a.cat
      const cfg = CAT_CONFIG[lineCat]
      const color = cfg.color
      const marker = lineCat
      const dash = cfg.lineDash
      const wide = !!cfg.lineWide
      const x1 = Math.min(a.x, b.x)
      const x2 = Math.max(a.x, b.x)
      const overlapEarlier = earlierRollbackXs.some((seg) => x1 <= seg.x2 && x2 >= seg.x1)
      const raise = oblique && cIdx > 0 && (rollback || overlapEarlier)
      const chainOff =
        purchaseSpread && chainOrder.length > 1
          ? ((chainOrder.length - 1) / 2 - cIdx) * lineChannel
          : 0
      const hopOff = purchaseSpread && oblique ? (k % 2 === 0 ? hopChannel : -hopChannel) : 0
      const yOff = chainOff + hopOff
      if (useFanHop && !rollback) {
        fanRoutes.push({
          pts: fanThenParallel(a.x, a.y, b.x, b.y),
          fromId: a.id,
          toId: b.id,
          chainIndex: cIdx,
          laterKey: k,
          x1: a.x,
          y1: a.y,
          x2: b.x,
          y2: b.y,
          dash,
          color,
          marker,
          rollback: false,
          wide,
          fromTitle: titleOf(a),
          toTitle: titleOf(b),
          chainNo: chainOf(a) || chainOf(b),
          edgeType: 'seq',
          label: '同链正常接续'
        })
      } else {
        const d = raise
          ? raisedPath(a.x, a.y, b.x, b.y, 16 + cIdx * 8)
          : rollback
            ? rollbackPath(a.x, a.y, b.x, b.y)
            : spreadOrthoPath(a.x, a.y, b.x, b.y, yOff)
        pushLine({
          d,
          dash,
          color,
          marker,
          rollback,
          wide,
          fromId: a.id,
          toId: b.id,
          fromTitle: titleOf(a),
          toTitle: titleOf(b),
          chainNo: chainOf(a) || chainOf(b),
          edgeType: rollback ? 'rollback' : 'seq',
          label: rollback ? '回跳/重做' : '同链正常接续'
        })
      }
      if (rollback) earlierRollbackXs.push({ x1, x2 })
    }
  }

  // 引用关联边：ref_apply（申请确认→各链首组包）；restart_*（前序节点→重开起点）
  // 采购轴默认关跨段虚线；新开链用实线接上一节点。院内轴保持原虚线。
  const byNodeKey = new Map<string, Pt>()
  for (const p of points) {
    const k = String(p.raw.nodeKey || '')
    if (k) byNodeKey.set(k, p)
  }
  const showCrossDash = props.domain === 'hospital' || showPurchaseCrossDash.value
  for (const edge of props.edges || []) {
    const a = byNodeKey.get(String(edge.fromKey || ''))
    const b = byNodeKey.get(String(edge.toKey || ''))
    if (!a || !b) continue
    const et = String(edge.edgeType || 'ref_apply')
    const stroke = purchaseOverlayStroke(et, {
      domain: props.domain,
      showCrossDash
    })
    if (stroke === 'skip') continue
    if (stroke === 'solid-new-chain') {
      const later = (chainIndex.get(String(b.raw.chainNo || b.raw.chain_no || b._chain || '')) ?? 0) > 0
      const laterIdx = chainIndex.get(String(b.raw.chainNo || b.raw.chain_no || b._chain || '')) ?? 0
      const laterOff =
        purchaseSpread && chainOrder.length > 1
          ? ((chainOrder.length - 1) / 2 - laterIdx) * lineChannel
          : 0
      if (useFanHop) {
        fanRoutes.push({
          pts: fanThenParallel(a.x, a.y, b.x, b.y),
          fromId: a.id,
          toId: b.id,
          chainIndex: laterIdx,
          laterKey: -1,
          x1: a.x,
          y1: a.y,
          x2: b.x,
          y2: b.y,
          dash: null,
          color: CAT_CONFIG.ok.color,
          marker: 'ok',
          rollback: false,
          wide: true,
          fromTitle: titleOf(a),
          toTitle: titleOf(b),
          chainNo: chainOf(b) || chainOf(a),
          edgeType: et,
          label: String(edge.label || '新链实线接续')
        })
      } else {
        pushLine({
          d:
            oblique && later
              ? raisedPath(a.x, a.y, b.x, b.y, 20)
              : spreadOrthoPath(a.x, a.y, b.x, b.y, laterOff),
          dash: null,
          color: CAT_CONFIG.ok.color,
          marker: 'ok',
          rollback: false,
          wide: true,
          fromId: a.id,
          toId: b.id,
          fromTitle: titleOf(a),
          toTitle: titleOf(b),
          chainNo: chainOf(b) || chainOf(a),
          edgeType: et,
          label: String(edge.label || '新链实线接续')
        })
      }
      continue
    }
    const isRestart = stroke === 'dash-restart'
    const d = isRestart ? rollbackPath(a.x, a.y, b.x, b.y) : orthoPath(a.x, a.y, b.x, b.y)
    pushLine({
      d,
      dash: isRestart ? '8 3 2 3' : '2 4',
      color: isRestart ? CAT_CONFIG.rollback.color : '#64748b',
      marker: isRestart ? 'rollback' : 'default',
      rollback: isRestart,
      wide: true,
      fromId: a.id,
      toId: b.id,
      fromTitle: titleOf(a),
      toTitle: titleOf(b),
      chainNo: chainOf(b) || chainOf(a),
      edgeType: et,
      label: String(edge.label || (isRestart ? '前序节点重开' : '引用关联'))
    })
  }

  if (useFanHop && fanRoutes.length) {
    const occupied = points.map((p) => ({ id: p.id, x: p.x, y: p.y }))
    for (const r of detourLaterCrossings(corridorLongSpanRoutes(separateParallelTracks(fanRoutes), occupied))) {
      pushLine({
        d: polylinePath(r.pts),
        dash: r.dash,
        color: r.color,
        marker: r.marker,
        rollback: r.rollback,
        wide: r.wide,
        fromId: r.fromId,
        toId: r.toId,
        fromTitle: r.fromTitle,
        toTitle: r.toTitle,
        chainNo: r.chainNo,
        edgeType: r.edgeType,
        label: r.label
      })
    }
  }

  // 细分域按泳道事件状态着色（中断>失败>挂起>回跳>进行中>恢复>通过；无事件=闲置灰）
  // 同层左右格：点亮由瞄准节点所属侧决定（pairSideLit），此处不双亮历史两侧
  const laneWorst = new Map<string, CatKey | 'idle'>()
  for (const p of points) {
    const key = String(p.raw._subKey || '')
    if (!key) continue
    const prev = laneWorst.get(key) || 'idle'
    if (LANE_STATUS_RANK[p.cat] > LANE_STATUS_RANK[prev]) laneWorst.set(key, p.cat)
  }
  for (const row of rows) {
    if (row.pair) {
      row.fg = '#334155'
      row.bg = '#f8fafc'
      row.border = '#94a3b8'
      continue
    }
    const cat = laneWorst.get(row.key) || 'idle'
    const st = laneStatusStyle(cat)
    row.fg = st.fg
    row.bg = st.bg
    row.border = st.border
  }

  return { rows, majors, ticks, points, lines, spans, colEdges, canvasW, canvasH, colW, rowH: layoutRowH }
})

watch(
  () => layout.value.points.length,
  () => nextTick(bindTrackRo)
)

const topInnerStyle = computed(() => ({
  width: layout.value.canvasW + 'px',
  transform: `translateX(${-scrollLeft.value}px)`
}))
const leftInnerStyle = computed(() => ({
  height: layout.value.canvasH + 'px',
  transform: `translateY(${-scrollTop.value}px)`
}))
/** 纵滚原生；横移 transform 与底栏横条同步 */
const scrollStyle = computed(() => ({
  width: layout.value.canvasW + 'px',
  height: layout.value.canvasH + 'px',
  transform: `translateX(${-scrollLeft.value}px)`
}))

watch(
  () => props.highlightId,
  (id) => {
    if (!id) return
    const hit = layout.value.points.find((p) => p.id === id)
    if (!hit) return
    selected.value = hit.raw
    selectedId.value = hit.id
    selectedEdgeId.value = ''
    selectedChain.value = String(hit.raw.chainNo || hit.raw.chain_no || '')
    selectedDocKey.value = docKeyOfEvent(hit.raw)
    const vp = viewportRef.value
    const vw = vp?.clientWidth || 400
    const vh = vp?.clientHeight || 240
    setScrollLeft(Math.max(0, hit.x - vw / 2))
    const top = Math.max(0, hit.y - vh / 2)
    scrollTop.value = top
    if (vp) vp.scrollTop = top
  }
)

watch(
  enriched,
  () => {
    selected.value = null
    selectedId.value = ''
    selectedEdgeId.value = ''
    selectedChain.value = ''
    selectedDocKey.value = ''
    detailOpen.value = false
    aim.value = null
    edgeAim.value = null
    aimExpanded.value = false
    aimCardHover.value = false
  },
  { deep: true }
)
</script>

<style scoped>
.ft.is-fs {
  position: fixed;
  inset: 0;
  z-index: 5200;
  background: #fff;
  padding: 12px 16px 16px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.ft.is-fs .ft-viewport {
  flex: 1 1 auto;
  height: auto;
  max-height: none;
  min-height: min(46vh, 360px);
}
.ft.is-fs .ft-diary {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.ft.is-fs .ft-diary-scroll {
  flex: 1 1 auto;
  max-height: none;
}
.ft-fs-btn {
  margin-left: 4px;
  padding: 2px 10px;
  border-radius: 4px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #334155;
  font-size: 12px;
  cursor: pointer;
  line-height: 1.5;
}
.ft-fs-btn:hover {
  border-color: #2f6fed;
  color: #2f6fed;
}
.ft-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}
.ft-legend .hint {
  margin-left: auto;
  color: var(--el-text-color-placeholder);
}
.ft-split-tog {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 4px;
  padding: 2px 8px;
  border-radius: 4px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #334155;
  font-size: 12px;
  cursor: pointer;
  user-select: none;
}
.ft-split-tog input {
  margin: 0;
  cursor: pointer;
}
.ft-hosp-mode {
  margin-left: 6px;
  vertical-align: middle;
}
.ft-event-pick {
  margin-left: 6px;
  vertical-align: middle;
}
.ft-event-pick-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ft-event-pick-title {
  font-size: 12px;
  font-weight: 600;
  color: #334155;
}
.ft-event-pick-body :deep(.el-checkbox-group) {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.ft-event-pick-actions {
  display: flex;
  gap: 8px;
  border-top: 1px solid #e2e8f0;
  padding-top: 6px;
}
.ft-out.blank {
  color: transparent;
  background: transparent;
  border-color: transparent;
  box-shadow: none;
  pointer-events: none;
}
.ft-diary {
  margin-top: 8px;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  background: #fff;
  overflow: hidden;
}
.ft-diary-scroll {
  overflow: auto;
  max-height: min(70vh, 720px);
}
.ft-diary-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
  table-layout: auto;
}
.ft-diary-table th,
.ft-diary-table td {
  border: 1px solid #e2e8f0;
  padding: 8px 10px;
  vertical-align: top;
  text-align: left;
}
.ft-diary-table thead th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: #f8fafc;
  font-weight: 600;
  white-space: nowrap;
}
.ft-diary-day {
  position: sticky;
  left: 0;
  z-index: 2;
  background: #f1f5f9;
  font-weight: 600;
  white-space: nowrap;
  min-width: 96px;
}
.ft-diary-table thead .ft-diary-day {
  z-index: 3;
}
.ft-diary-chip {
  display: inline-block;
  margin: 0 4px 4px 0;
  padding: 2px 8px;
  border: 1px solid;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.4;
  cursor: pointer;
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ft-diary-chip:hover {
  filter: brightness(0.97);
  box-shadow: 0 0 0 1px rgba(15, 23, 42, 0.08);
}
.ft-diary-blank {
  color: #cbd5e1;
}
.ln.dash.instant {
  width: 18px;
  height: 0;
  border-top: 1.5px dashed #c0392b;
  margin-right: 4px;
  vertical-align: middle;
}
.dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 4px;
  vertical-align: -1px;
}
.dot.ok {
  background: #1a7f4b;
}
.dot.fail {
  background: #c0392b;
}
.dot.abort {
  background: #7f1d1d;
  border-radius: 2px;
}
.dot.run {
  background: #2f6fed;
}
.hollow {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 4px;
  vertical-align: -1px;
  background: #fff;
  border: 2px solid #b86e00;
  box-sizing: border-box;
}
.hollow.resume {
  border-color: #0f766e;
}
.hollow.rollback {
  border-color: #6b5b95;
}
.ln {
  display: inline-block;
  width: 18px;
  height: 0;
  margin-right: 4px;
  vertical-align: 3px;
}
.ln.solid.ok {
  border-top: 2px solid #1a7f4b;
}
.ln.dash.fail {
  border-top: 2px dashed #c0392b;
}
.ln.dash.abort {
  border-top: 2px dashed #7f1d1d;
  border-top-style: dotted;
}
.ln.dot.suspend {
  border-top: 2px dotted #b86e00;
}
.ln.dash.rollback {
  border-top: 2px dashed #6b5b95;
}
.ln.dot.ref {
  border-top: 2px dotted #64748b;
}
.ft-viewport {
  --ft-label-w: 428px;
  --ft-major-w: 72px;
  --ft-sub-w: 104px;
  --ft-res-w: 84px;
  --ft-suspend-w: 42px;
  --ft-cont-w: 42px;
  --ft-end-w: 42px;
  --ft-void-w: 42px;
  --ft-top-h: 64px;
  --ft-hbar-h: 22px;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 620px;
  max-height: min(620px, 78vh);
  min-height: 400px;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: #fff;
  user-select: none;
}
/* AST-LC-UX-HOSP-LANE-01：院内隐藏结束/作废列，细分域略加宽以容纳维修阶段名 */
.ft-viewport.is-hosp {
  --ft-end-w: 0px;
  --ft-void-w: 0px;
  --ft-sub-w: 108px;
  --ft-label-w: 348px;
}
.ft-viewport.is-hosp .ft-freeze-corner,
.ft-viewport.is-hosp .ft-row {
  grid-template-columns:
    var(--ft-major-w) var(--ft-sub-w) var(--ft-res-w) var(--ft-suspend-w) var(--ft-cont-w);
}
.ft-main {
  position: relative;
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}
.ft-freeze-corner {
  position: absolute;
  left: 0;
  top: 0;
  width: var(--ft-label-w);
  height: var(--ft-top-h);
  z-index: 6;
  display: grid;
  grid-template-columns:
    var(--ft-major-w) var(--ft-sub-w) var(--ft-res-w) var(--ft-suspend-w) var(--ft-cont-w)
    var(--ft-end-w) var(--ft-void-w);
  grid-template-rows: auto auto;
  gap: 0;
  align-content: center;
  background: #eef2f7;
  border-right: 2px solid #cbd5e1;
  border-bottom: 2px solid #cbd5e1;
  padding: 0;
  font-size: 10px;
  font-weight: 600;
  box-sizing: border-box;
  box-shadow: 2px 2px 4px rgba(0, 0, 0, 0.06);
}
.ft-corner-major,
.ft-corner-sub,
.ft-corner-res,
.ft-corner-suspend,
.ft-corner-cont,
.ft-corner-end,
.ft-corner-void {
  line-height: 1.15;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
}
.ft-corner-major {
  text-align: left;
}
.ft-corner-suspend {
  color: #b86e00;
}
.ft-corner-cont {
  color: #0f766e;
}
.ft-corner-end {
  color: #9a3412;
}
.ft-corner-void {
  color: #9f1239;
}
.ft-freeze-corner small {
  grid-column: 1 / -1;
  font-weight: 400;
  color: var(--el-text-color-secondary);
  padding: 2px 4px 0;
}
.ft-freeze-top {
  position: absolute;
  left: var(--ft-label-w);
  top: 0;
  right: 0;
  height: var(--ft-top-h);
  z-index: 5;
  overflow: hidden;
  background: #fcfdff;
  border-bottom: 2px solid #cbd5e1;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.05);
}
.ft-freeze-top-inner {
  position: relative;
  height: 100%;
  will-change: transform;
}
.ft-tick {
  position: absolute;
  top: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  color: #475569;
  white-space: nowrap;
  line-height: 1.15;
  text-align: center;
  box-sizing: border-box;
  padding: 0 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  /* 边框在日期两侧（列边），不穿过文字中心；相邻列共用竖线 */
  border-left: 1px solid #cbd5e1;
  background: #fcfdff;
}
.ft-tick:last-child {
  border-right: 1px solid #cbd5e1;
}
.ft-tick.is-dt {
  font-size: 10px;
  white-space: normal;
}
.ft-tick.is-aim {
  background: #dbeafe;
  color: #1d4ed8;
  box-shadow: inset 0 0 0 2px #2f6fed;
  z-index: 2;
}
.ft-tick.is-aim .ft-tick-t {
  color: #1e40af;
}
/* 分列瞬时对：同文案时刻，底色错落便于辨认两列一体 */
.ft-tick.is-instant-from {
  background: #fff1f2;
  color: #9f1239;
}
.ft-tick.is-instant-from .ft-tick-t {
  color: #be123c;
}
.ft-tick.is-instant-to {
  background: #eff6ff;
  color: #1e40af;
}
.ft-tick.is-instant-to .ft-tick-t {
  color: #2563eb;
}
.ft-tick.is-aim.is-instant-from,
.ft-tick.is-aim.is-instant-to {
  box-shadow: inset 0 0 0 2px #2f6fed;
}
.ft-tick-d,
.ft-tick-t {
  display: block;
  line-height: 1.2;
}
.ft-tick-t {
  font-weight: 600;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}
.ft-freeze-left {
  position: absolute;
  left: 0;
  top: var(--ft-top-h);
  bottom: 0;
  width: var(--ft-label-w);
  z-index: 5;
  overflow: hidden;
  background: #fcfdff;
  border-right: 2px solid #cbd5e1;
  box-shadow: 2px 0 5px rgba(0, 0, 0, 0.05);
}
.ft-freeze-left-inner {
  position: relative;
  will-change: transform;
}
.ft-major-band {
  position: absolute;
  left: 4px;
  width: calc(var(--ft-major-w) - 8px);
  z-index: 2;
  border: 1.5px solid;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  pointer-events: none;
}
.ft-major-text {
  font-size: 11px;
  font-weight: 700;
  text-align: center;
  line-height: 1.35;
  padding: 4px;
  max-width: calc(var(--ft-major-w) - 8px);
  white-space: pre-line;
  word-break: keep-all;
  overflow: hidden;
}
.ft-row {
  display: grid;
  grid-template-columns:
    var(--ft-major-w) var(--ft-sub-w) var(--ft-res-w) var(--ft-suspend-w) var(--ft-cont-w)
    var(--ft-end-w) var(--ft-void-w);
  box-sizing: border-box;
  border-bottom: 1px solid #e2e8f0;
  position: relative;
}
.ft-row.is-aim .ft-sub {
  box-shadow: inset 0 0 0 2px #2f6fed;
  font-weight: 700;
}
.ft-major-slot {
  width: var(--ft-major-w);
  border-right: 1px solid #e2e8f0;
  box-sizing: border-box;
}
.ft-sub {
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 4px 3px;
  padding: 0 4px;
  font-size: 11px;
  font-weight: 700;
  border-radius: 4px;
  border: 1px solid currentColor;
  border-color: color-mix(in srgb, currentColor 35%, #e2e8f0);
  box-sizing: border-box;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.ft-out {
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 4px 2px;
  font-size: 10px;
  font-weight: 700;
  color: #94a3b8;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 3px;
  box-sizing: border-box;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
}
.ft-out-res {
  padding: 2px;
}
.ft-out-res-empty {
  color: #cbd5e1;
  font-weight: 600;
  letter-spacing: 0.04em;
}
.ft-out-res-pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 2px;
  padding: 2px;
  margin: 4px 2px;
  background: #f8fafc;
}
.ft-out-chip {
  display: block;
  width: 100%;
  text-align: center;
  line-height: 1.2;
  padding: 1px 0;
  border-radius: 2px;
  color: #94a3b8;
  background: #f1f5f9;
}
.ft-out-chip.pass.on {
  color: #1a7f4b;
  background: #eef8f2;
}
.ft-out-suspend.on {
  color: #b86e00;
  background: #fff7ed;
  border-color: #fdba74;
}
.ft-out-cont.on {
  color: #0f766e;
  background: #ecfeff;
  border-color: #67e8f9;
}
.ft-out-end.on {
  color: #9a3412;
  background: #ffedd5;
  border-color: #fdba74;
}
.ft-out-void.on {
  color: #9f1239;
  background: #fff1f2;
  border-color: #fda4af;
}
.ft-sub-pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 3px;
  padding: 3px;
  margin: 4px 4px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #334155;
}
.ft-pair-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 22px;
  border-radius: 3px;
  font-size: 10px;
  font-weight: 700;
  border: 1px solid transparent;
  line-height: 1.2;
  padding: 0 1px;
  white-space: nowrap;
  overflow: hidden;
  min-width: 0;
}
.ft-pair-cell.ok {
  color: #94a3b8;
  background: #f1f5f9;
  border-color: #e2e8f0;
}
.ft-pair-cell.fail {
  color: #94a3b8;
  background: #f1f5f9;
  border-color: #e2e8f0;
}
.ft-pair-cell.ok.on {
  color: #1a7f4b;
  background: #eef8f2;
  border-color: #9dceb2;
  box-shadow: 0 0 0 1px #9dceb2;
}
.ft-pair-cell.fail.on {
  color: #c0392b;
  background: #fdf0ee;
  border-color: #e5a8a1;
  box-shadow: 0 0 0 1px #e5a8a1;
}
.ft-pair-cell.dim {
  opacity: 0.42;
  filter: grayscale(0.45);
}
.ft-row.is-aim .ft-out-res-pair {
  box-shadow: inset 0 0 0 2px #2f6fed;
}
.ft-scroll-viewport {
  position: absolute;
  left: var(--ft-label-w);
  top: var(--ft-top-h);
  right: 0;
  bottom: 0;
  overflow-x: hidden;
  overflow-y: auto;
  background: #fff;
  z-index: 1;
  scrollbar-width: thin;
  cursor: grab;
}
.ft-scroll-viewport.dragging {
  cursor: grabbing;
}
.ft-scroll-viewport.dragging .ft-node {
  pointer-events: none;
}
.ft-scroll {
  position: relative;
  will-change: transform;
}
/* 图表视口底常显横条（flex 文档流，始终贴图表底边） */
.ft-hbar-row {
  flex: 0 0 var(--ft-hbar-h);
  height: var(--ft-hbar-h);
  display: flex;
  align-items: stretch;
  border-top: 1px solid #64748b;
  background: #94a3b8;
  z-index: 8;
}
.ft-hbar-corner {
  flex: 0 0 var(--ft-label-w);
  width: var(--ft-label-w);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  color: #f8fafc;
  background: #64748b;
  border-right: 2px solid #475569;
  box-sizing: border-box;
}
.ft-hbar-track {
  flex: 1 1 auto;
  position: relative;
  min-width: 0;
  margin: 4px 8px;
  border-radius: 6px;
  background: #e2e8f0;
  box-shadow: inset 0 0 0 1px #64748b;
  cursor: pointer;
}
.ft-hbar-thumb {
  position: absolute;
  top: 2px;
  bottom: 2px;
  left: 0;
  min-width: 40px;
  border-radius: 5px;
  background: #1e293b;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.3);
  cursor: grab;
}
.ft-hbar-thumb:active {
  cursor: grabbing;
  background: #0f172a;
}
.ft-svg {
  display: block;
}
.ft-node {
  cursor: pointer;
}
.ft-node.dim {
  opacity: 0.28;
}
.ft-node:hover circle {
  filter: brightness(1.06);
}
.ft-line-hit {
  cursor: pointer;
  pointer-events: stroke;
}
.ft-name {
  font-size: 9.5px;
  font-weight: 600;
  pointer-events: none;
}
.ft-date {
  font-size: 9.5px;
  font-weight: 500;
  pointer-events: none;
}
.ft-aim-card {
  position: absolute;
  z-index: 24;
  width: 268px;
  padding: 10px 12px 10px;
  box-sizing: border-box;
  border-radius: 8px;
  /* 底色/描边改由一体 SVG 气泡承担；高度须盖住「查看更多」 */
  background: transparent;
  color: #f8fafc;
  font-size: 12px;
  line-height: 1.45;
  pointer-events: auto;
  cursor: default;
  border: none;
  box-shadow: none;
  overflow: visible;
  filter: drop-shadow(0 8px 18px rgba(15, 23, 42, 0.32));
}
.ft-aim-card__bubble {
  position: absolute;
  z-index: 0;
  pointer-events: none;
  overflow: visible;
}
.ft-aim-card__time,
.ft-aim-card__stage,
.ft-aim-card__title,
.ft-aim-card__grid,
.ft-aim-card__actions {
  position: relative;
  z-index: 1;
}
.ft-aim-card__time {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-weight: 700;
  font-size: 13px;
  color: #93c5fd;
  margin-bottom: 4px;
}
.ft-aim-card__stage {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px;
  margin-bottom: 6px;
  font-weight: 600;
}
.ft-aim-card__major {
  color: #e2e8f0;
}
.ft-aim-card__sep {
  color: #64748b;
}
.ft-aim-card__sub {
  color: #bfdbfe; /* 运行时由 aim.subFg 覆盖，与左侧细分域统一 */
  font-weight: 700;
}
.ft-aim-card__title {
  font-weight: 600;
  margin-bottom: 8px;
  color: #fff;
}
.ft-aim-card__grid {
  display: grid;
  grid-template-columns: 52px 1fr;
  gap: 3px 8px;
  margin-bottom: 6px;
}
.ft-aim-card__grid .k {
  color: #94a3b8;
}
.ft-aim-card__grid .v {
  color: #e2e8f0;
  word-break: break-all;
}
.ft-aim-card__grid .mono,
.ft-pop__row .mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  color: #93c5fd;
}
.ft-aim-card__extra {
  margin-top: 4px;
  padding-top: 6px;
  border-top: 1px dashed rgba(148, 163, 184, 0.28);
}
.ft-aim-card__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px solid rgba(148, 163, 184, 0.25);
}
.ft-aim-card__more {
  border: 1px solid #60a5fa;
  background: rgba(47, 111, 237, 0.22);
  color: #bfdbfe;
  font-size: 12px;
  font-weight: 600;
  border-radius: 4px;
  padding: 3px 10px;
  cursor: pointer;
  line-height: 1.4;
}
.ft-aim-card__more:hover {
  background: rgba(47, 111, 237, 0.4);
  color: #fff;
}
.ft-aim-card__hint {
  font-size: 11px;
  color: #94a3b8;
  text-align: right;
}
.ft-pop {
  position: absolute;
  right: 12px;
  top: 64px;
  z-index: 30;
  width: min(360px, calc(100% - 24px));
  max-height: calc(100% - 80px);
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.18);
  overflow: hidden;
}
.ft-pop__head {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 12px 12px 8px;
  border-bottom: 1px solid #e2e8f0;
  background: #f8fafc;
}
.ft-pop__title {
  flex: 1;
  font-size: 14px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.35;
}
.ft-pop__close {
  border: none;
  background: transparent;
  color: #64748b;
  font-size: 20px;
  line-height: 1;
  cursor: pointer;
  padding: 0 2px;
}
.ft-pop__close:hover {
  color: #0f172a;
}
.ft-pop__body {
  padding: 10px 12px;
  overflow: auto;
  flex: 1 1 auto;
}
.ft-pop__row {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 4px 10px;
  padding: 4px 0;
  font-size: 12px;
  border-bottom: 1px dashed #f1f5f9;
}
.ft-pop__row .k {
  color: #64748b;
}
.ft-pop__row .v {
  color: #1e293b;
  word-break: break-all;
}
.ft-pop__foot {
  padding: 8px 12px;
  font-size: 11px;
  color: #64748b;
  background: #f8fafc;
  border-top: 1px solid #e2e8f0;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.ft-aim-link {
  border: 0;
  padding: 0;
  background: transparent;
  color: #93c5fd;
  cursor: pointer;
  text-align: left;
}
.ft-edge-card {
  position: absolute;
  z-index: 6;
  min-width: 180px;
  max-width: 280px;
  padding: 8px 10px;
  border-radius: 8px;
  background: rgba(15, 23, 42, 0.96);
  color: #e2e8f0;
  font-size: 12px;
  line-height: 1.45;
  pointer-events: none;
}
.ft-edge-card__title {
  font-weight: 700;
  margin-bottom: 4px;
}
.ft-dock {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 12px;
  margin-top: 10px;
  max-height: 240px;
}
.ft.is-fs .ft-dock {
  flex: 0 0 auto;
  max-height: min(220px, 32vh);
}
.ft-dock__block {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 8px 10px;
  overflow: auto;
  background: #fff;
}
.ft-dock__head {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 6px;
}
.ft-dock__types {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}
.ft-dock__type,
.ft-dock__chip,
.ft-dock__open {
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 12px;
  cursor: pointer;
}
.ft-dock__type.is-on,
.ft-dock__doc.is-on {
  border-color: #2f6fed;
  color: #1d4ed8;
  background: #eff6ff;
}
.ft-dock__doc {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  width: 100%;
  border: 0;
  border-bottom: 1px solid #f1f5f9;
  background: transparent;
  padding: 6px 2px;
  cursor: pointer;
  text-align: left;
}
.ft-dock__nodes,
.ft-dock__item,
.ft-dock__edge {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-top: 6px;
  font-size: 12px;
}
.ft-dock__empty {
  color: #64748b;
  font-size: 12px;
}
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}
</style>
